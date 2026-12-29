package top.anilibris.app.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.MimeTypes
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.hls.offline.HlsDownloader
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import top.anilibris.app.MainActivity
import top.anilibris.app.R
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt

data class DownloadInfo(val state: Int, val percent: Float, val error: String? = null) {
    val done: Boolean get() = state == Download.STATE_COMPLETED
}

/** Загрузки серий: одна очередь, серии качаются по одной, один общий прогресс в уведомлении. */
object Downloads {
    const val CHANNEL_ID = "downloads"
    const val FOREGROUND_ID = 4242
    const val SUMMARY_ID = 4243
    private val USER_AGENT = "AniLibrisNative/${top.anilibris.app.BuildConfig.VERSION_NAME} (Android)"

    private lateinit var appContext: Context
    private lateinit var cache: SimpleCache
    // Предзагрузка живёт в отдельном кэше с LRU-вытеснением, загрузки в «cache» не вытесняются.
    private lateinit var prefetchCache: SimpleCache
    private const val PREFETCH_MAX_BYTES = 300L * 1024 * 1024
    private lateinit var upstream: DataSource.Factory
    private lateinit var downloadManager: DownloadManager
    private val batchIds = linkedSetOf<String>()
    // Серии, которые отправили в сервис, но он ещё не показал их.
    private val pendingAdds = linkedMapOf<String, Long>()
    private var batchOpen = false
    private val errors = mutableMapOf<String, String>()
    // Состояние каждой серии по событиям загрузчика. Снимок списка загрузок может отставать и «терять» серию.
    private val known = linkedMapOf<String, Int>()
    private val percents = mutableMapOf<String, Float>()
    private val _state = MutableStateFlow<Map<String, DownloadInfo>>(emptyMap())
    val state: StateFlow<Map<String, DownloadInfo>> = _state.asStateFlow()

    fun key(releaseId: Int, ordinal: Double) = "$releaseId:$ordinal"

    fun init(context: Context) {
        if (::downloadManager.isInitialized) return
        appContext = context.applicationContext
        ensureChannel(appContext)
        val database: DatabaseProvider = StandaloneDatabaseProvider(appContext)
        cache = SimpleCache(File(appContext.filesDir, "downloads"), NoOpCacheEvictor(), database)
        prefetchCache = SimpleCache(File(appContext.filesDir, "prefetch"), LeastRecentlyUsedCacheEvictor(PREFETCH_MAX_BYTES), database)
        upstream = DefaultHttpDataSource.Factory().setUserAgent(USER_AGENT).setConnectTimeoutMs(20_000).setReadTimeoutMs(30_000).setAllowCrossProtocolRedirects(true)
        downloadManager = DownloadManager(appContext, database, cache, upstream, Executors.newFixedThreadPool(2))
        downloadManager.setMaxParallelDownloads(1)
        downloadManager.setRequirements(currentRequirements())
        downloadManager.addListener(object : DownloadManager.Listener {
            override fun onInitialized(downloadManager: DownloadManager) = publish()
            override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) {
                if (finalException != null) errors[download.request.id] = finalException.message ?: finalException.javaClass.simpleName
                if (download.state == Download.STATE_FAILED) scheduleRetry(download.request)
                if (download.state == Download.STATE_COMPLETED) retries.remove(download.request.id)
                remember(download)
                publish()
                finishBatchIfDone()
            }
            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                known.remove(download.request.id)
                percents.remove(download.request.id)
                publish()
            }
        })
        // Серии, скачанные в прошлых сессиях, помним по офлайн-записям: снимок загрузчика после перезапуска может быть неполным.
        OfflineStore.all(appContext).forEach { title ->
            title.episodes.filter { it.completed }.forEach { known[key(title.releaseId, it.episode.ordinal)] = Download.STATE_COMPLETED }
        }
        publish()
        MainScope().launch {
            while (true) {
                if (batchOpen || pendingAdds.isNotEmpty() || known.values.any { isActiveState(it) }) { publish(); finishBatchIfDone() }
                delay(500)
            }
        }
    }

    fun manager(): DownloadManager = downloadManager

    // Правило сети для загрузок. По умолчанию — любая сеть.
    private var wifiOnly = false
    private val retries = mutableMapOf<String, Int>()

    /** Переключает правило сети: только Wi-Fi или любая сеть. Текущая загрузка продолжится, когда сеть подойдёт. */
    fun setWifiOnly(value: Boolean) {
        wifiOnly = value
        if (::downloadManager.isInitialized) downloadManager.setRequirements(currentRequirements())
    }

    private fun currentRequirements() = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)

    // Смена сети (Wi-Fi <-> мобильный) обрывает соединение, и загрузка уходит в «ошибку». Перезапускаем её сами,
    // уже скачанные куски остаются в кэше. До 5 попыток на серию.
    private fun scheduleRetry(request: DownloadRequest) {
        val id = request.id
        val n = retries.getOrDefault(id, 0)
        if (n >= 5) return
        retries[id] = n + 1
        MainScope().launch {
            delay(4_000L * (n + 1))
            if (!::downloadManager.isInitialized) return@launch
            // Повтор только если серия всё ещё в очереди со статусом «ошибка»: удалённую или уже перезапущенную не трогаем.
            if (downloadManager.downloadIndex.getDownload(id)?.state == Download.STATE_FAILED) downloadManager.addDownload(request)
        }
    }

    /** Предзагрузка: докачивает начало серии в общий кэш, не больше maxBytes. Плеер потом читает эти куски из кэша. */
    fun prefetch(url: String, maxBytes: Long = 60L * 1024 * 1024) {
        if (!::downloadManager.isInitialized) return
        if (!currentRequirements().checkRequirements(appContext)) return
        MainScope().launch(Dispatchers.IO) {
            try {
                val factory = CacheDataSource.Factory().setCache(prefetchCache).setUpstreamDataSourceFactory(upstream)
                val downloader = HlsDownloader(MediaItem.fromUri(url), factory)
                downloader.download { _, bytes, _ -> if (bytes > maxBytes) downloader.cancel() }
            } catch (e: Exception) {
                // Предзагрузка — необязательная: ошибки не показываем.
            }
        }
    }

    /** Источник для плеера: читает уже скачанные куски и ничего нового не пишет. */
    fun playbackDataSource(): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(prefetchCache)
        .setUpstreamDataSourceFactory(upstream)
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Для скачанных серий: только читает кэш, в сеть не ходит (перемотка не догружает). */
    fun offlineDataSource(): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(null)
        .setCacheWriteDataSinkFactory(null)

    /** Открыть пакет: до вызова endBatch() он не считается завершённым, даже если серии ещё не добавлены. */
    fun beginBatch() {
        batchIds.clear()
        pendingAdds.clear()
        batchOpen = true
    }

    fun endBatch() {
        batchOpen = false
        finishBatchIfDone()
    }

    fun enqueue(releaseId: Int, ordinal: Double, url: String) {
        val id = key(releaseId, ordinal)
        retries.remove(id) // ручной запуск — новый отсчёт попыток
        val existing = known[id] ?: downloadManager.currentDownloads.firstOrNull { it.request.id == id }?.state
        if (existing == Download.STATE_COMPLETED || existing == Download.STATE_QUEUED || existing == Download.STATE_DOWNLOADING) return
        if (existing == Download.STATE_FAILED) {
            errors.remove(id)
            known.remove(id)
            DownloadService.sendRemoveDownload(appContext, AniDownloadService::class.java, id, false)
        }
        batchIds.add(id)
        pendingAdds[id] = System.currentTimeMillis()
        val request = DownloadRequest.Builder(id, Uri.parse(url)).setMimeType(MimeTypes.APPLICATION_M3U8).build()
        DownloadService.sendAddDownload(appContext, AniDownloadService::class.java, request, /* foreground = */ true)
    }

    fun remove(releaseId: Int, ordinal: Double) {
        OfflineStore.setCompleted(appContext, releaseId, ordinal, false)
        known.remove(key(releaseId, ordinal)); retries.remove(key(releaseId, ordinal))
        DownloadService.sendRemoveDownload(appContext, AniDownloadService::class.java, key(releaseId, ordinal), false)
        publish()
    }

    /** Удаляет все скачанные серии тайтла: файлы загрузчика и запись офлайн-режима. */
    fun removeTitle(releaseId: Int) {
        val prefix = "$releaseId:"
        val ids = (known.keys.toList() + downloadManager.currentDownloads.map { it.request.id })
            .filter { it.startsWith(prefix) }.distinct()
        ids.forEach { id ->
            DownloadService.sendRemoveDownload(appContext, AniDownloadService::class.java, id, false)
            known.remove(id)
            percents.remove(id)
        }
        OfflineStore.delete(appContext, releaseId)
        publish()
    }

    /** Запоминает состояние из события загрузчика. Завершённость сохраняем на диск. */
    private fun remember(download: Download) {
        val id = download.request.id
        known[id] = download.state
        percents[id] = download.percentDownloaded
        if (download.state == Download.STATE_COMPLETED) {
            val releaseId = id.substringBefore(':').toIntOrNull() ?: return
            val ordinal = id.substringAfter(':').toDoubleOrNull() ?: return
            OfflineStore.setCompleted(appContext, releaseId, ordinal, true)
        }
    }

    private fun publish() {
        // Снимок используем только для серий, которых ещё нет в known. Завершённую серию снимок не откатывает.
        downloadManager.currentDownloads.forEach { d ->
            val id = d.request.id
            if (known[id] == null || known[id] != Download.STATE_COMPLETED) {
                known[id] = d.state
                percents[id] = d.percentDownloaded
            }
        }
        pendingAdds.keys.removeAll { it in known }
        // Сервис не показал серию за 15 секунд: считаем ошибкой, чтобы пакет не завис.
        val stale = pendingAdds.filter { System.currentTimeMillis() - it.value > 15_000 }.keys
        stale.forEach { errors[it] = "Сервис загрузок не ответил"; pendingAdds.remove(it) }
        _state.value = known.mapValues { (id, st) ->
            DownloadInfo(st, percents[id]?.coerceAtLeast(0f) ?: 0f, if (st == Download.STATE_FAILED) errors[id] else null)
        }
    }

    private fun isActiveState(state: Int?) =
        state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING || state == Download.STATE_STOPPED || state == Download.STATE_RESTARTING

    private fun finishBatchIfDone() {
        if (batchOpen || batchIds.isEmpty() || pendingAdds.isNotEmpty() || batchIds.any { isActiveState(known[it]) }) return
        val done = batchIds.count { known[it] == Download.STATE_COMPLETED }
        val failed = batchIds.count { known[it] == Download.STATE_FAILED }
        val lost = batchIds.filter { known[it] != Download.STATE_COMPLETED && known[it] != Download.STATE_FAILED }
        val total = batchIds.size
        val lostStates = lost.map { stateName(known[it]) }.distinct().joinToString()
        batchIds.clear()
        val reason = errors.values.firstOrNull()
        val ok = failed == 0 && lost.isEmpty()
        val title = if (ok) "Загрузка завершена" else "Загрузка с ошибкой"
        val text = when {
            ok -> "Скачано серий: $done из $total"
            lost.isNotEmpty() -> "Не завершено: ${lost.size} из $total · состояние: $lostStates"
            else -> "Не удалось скачать: $failed из $total" + (reason?.let { " · $it" } ?: "")
        }
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(appContext).notify(SUMMARY_ID, notification) } catch (_: SecurityException) { }
    }

    /** Одно уведомление на всю очередь: «Серия 2 · 2 из 3» и общая полоска. */
    fun foregroundNotification(downloads: List<Download>): Notification {
        val current = downloads.firstOrNull { it.state == Download.STATE_DOWNLOADING } ?: downloads.firstOrNull { it.state == Download.STATE_QUEUED }
        val total = batchIds.size.coerceAtLeast(1)
        val done = batchIds.count { known[it] == Download.STATE_COMPLETED }
        val index = (done + 1).coerceAtMost(total)
        val currentFraction = (current?.percentDownloaded ?: 0f).coerceIn(0f, 100f) / 100f
        val overall = ((done + currentFraction) / total * 100f).roundToInt().coerceIn(0, 100)
        val text = if (current == null) "Ожидание сети · $done из $total" else "Серия ${current.request.id.substringAfter(':')} · $index из $total · $overall%"
        return NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Скачивание серий")
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setProgress(100, overall, current == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    private fun stateName(state: Int?): String = when (state) {
        null -> "нет в списке загрузок"
        Download.STATE_QUEUED -> "в очереди"
        Download.STATE_STOPPED -> "остановлено"
        Download.STATE_DOWNLOADING -> "скачивается"
        Download.STATE_COMPLETED -> "скачано"
        Download.STATE_FAILED -> "ошибка"
        Download.STATE_REMOVING -> "удаляется"
        Download.STATE_RESTARTING -> "перезапуск"
        else -> "состояние $state"
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        appContext, 0, Intent(appContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Загрузки серий", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        }
    }
}
