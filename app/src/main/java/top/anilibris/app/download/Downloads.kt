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
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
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
    private const val USER_AGENT = "AniLibrisNative/2.4.21 (Android)"

    private lateinit var appContext: Context
    private lateinit var cache: SimpleCache
    private lateinit var upstream: DataSource.Factory
    private lateinit var downloadManager: DownloadManager
    private val batchIds = linkedSetOf<String>()
    // Серии, которые отправили в сервис, но он ещё не показал их в списке загрузок.
    private val pendingAdds = linkedMapOf<String, Long>()
    private var batchOpen = false
    private val errors = mutableMapOf<String, String>()
    private val _state = MutableStateFlow<Map<String, DownloadInfo>>(emptyMap())
    val state: StateFlow<Map<String, DownloadInfo>> = _state.asStateFlow()

    fun key(releaseId: Int, ordinal: Double) = "$releaseId:$ordinal"

    fun init(context: Context) {
        if (::downloadManager.isInitialized) return
        appContext = context.applicationContext
        ensureChannel(appContext)
        val database: DatabaseProvider = StandaloneDatabaseProvider(appContext)
        cache = SimpleCache(File(appContext.filesDir, "downloads"), NoOpCacheEvictor(), database)
        upstream = DefaultHttpDataSource.Factory().setUserAgent(USER_AGENT).setConnectTimeoutMs(20_000).setReadTimeoutMs(30_000).setAllowCrossProtocolRedirects(true)
        downloadManager = DownloadManager(appContext, database, cache, upstream, Executors.newFixedThreadPool(2))
        downloadManager.setMaxParallelDownloads(1)
        downloadManager.setRequirements(Requirements(Requirements.NETWORK))
        downloadManager.addListener(object : DownloadManager.Listener {
            override fun onInitialized(downloadManager: DownloadManager) = publish()
            override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) {
                if (finalException != null) errors[download.request.id] = finalException.message ?: finalException.javaClass.simpleName
                publish()
                finishBatchIfDone()
            }
            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) = publish()
        })
        publish()
        MainScope().launch {
            while (true) {
                if (isBatchActive() || pendingAdds.isNotEmpty()) { publish(); finishBatchIfDone() }
                delay(500)
            }
        }
    }

    fun manager(): DownloadManager = downloadManager

    /** Источник для плеера: читает уже скачанные куски и ничего нового не пишет. */
    fun playbackDataSource(): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(upstream)
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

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
        val existing = downloadManager.currentDownloads.firstOrNull { it.request.id == id }?.state
        if (existing == Download.STATE_COMPLETED || existing == Download.STATE_QUEUED || existing == Download.STATE_DOWNLOADING) return
        if (existing == Download.STATE_FAILED) {
            errors.remove(id)
            DownloadService.sendRemoveDownload(appContext, AniDownloadService::class.java, id, false)
        }
        batchIds.add(id)
        pendingAdds[id] = System.currentTimeMillis()
        val request = DownloadRequest.Builder(id, Uri.parse(url)).setMimeType(MimeTypes.APPLICATION_M3U8).build()
        DownloadService.sendAddDownload(appContext, AniDownloadService::class.java, request, /* foreground = */ true)
    }

    fun remove(releaseId: Int, ordinal: Double) {
        DownloadService.sendRemoveDownload(appContext, AniDownloadService::class.java, key(releaseId, ordinal), false)
    }

    private fun publish() {
        val known = downloadManager.currentDownloads.map { it.request.id }.toSet()
        pendingAdds.keys.removeAll { it in known }
        // Сервис не показал серию за 15 секунд: считаем ошибкой, чтобы пакет не завис.
        val stale = pendingAdds.filter { System.currentTimeMillis() - it.value > 15_000 }.keys
        stale.forEach { errors[it] = "Сервис загрузок не ответил"; pendingAdds.remove(it) }
        _state.value = downloadManager.currentDownloads.associate {
            it.request.id to DownloadInfo(it.state, it.percentDownloaded.coerceAtLeast(0f), if (it.state == Download.STATE_FAILED) errors[it.request.id] else null)
        }
    }

    private fun isBatchActive(): Boolean = downloadManager.currentDownloads.any {
        it.state == Download.STATE_QUEUED || it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_STOPPED || it.state == Download.STATE_RESTARTING
    }

    private fun finishBatchIfDone() {
        if (batchOpen || batchIds.isEmpty() || pendingAdds.isNotEmpty() || isBatchActive()) return
        val byId = downloadManager.currentDownloads.associateBy { it.request.id }
        val done = batchIds.count { byId[it]?.state == Download.STATE_COMPLETED }
        val failed = batchIds.count { byId[it]?.state == Download.STATE_FAILED }
        // Серии, которые не стали ни завершёнными, ни ошибочными: показываем их состояние, а не молчаливый «0 из N».
        val lost = batchIds.filter { byId[it]?.state != Download.STATE_COMPLETED && byId[it]?.state != Download.STATE_FAILED }
        val total = batchIds.size
        val lostStates = lost.map { stateName(byId[it]?.state) }.distinct().joinToString()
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
        val done = batchIds.count { id -> downloads.any { it.request.id == id && it.state == Download.STATE_COMPLETED } }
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
