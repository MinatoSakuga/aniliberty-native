package top.aniliberty.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.aniliberty.app.AniLibertyApplication
import top.aniliberty.app.MainActivity
import top.aniliberty.app.R
import java.util.concurrent.TimeUnit

object EpisodeNotifications {
    const val CHANNEL = "new_episodes_v2"
    const val WORK = "aniliberty_episode_updates"
    const val IMMEDIATE_WORK = "aniliberty_episode_updates_now"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL, "Новые серии", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Выход новых серий AniLiberty и напоминания по выбранным тайтлам"
            enableLights(true)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }
    fun allowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
    fun schedule(context: Context) {
        ensureChannel(context)
        val request = PeriodicWorkRequestBuilder<EpisodeWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .addTag("episodes")
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
        AlarmScheduler.schedule(context)
    }
    fun checkNow(context: Context) {
        ensureChannel(context)
        val request = OneTimeWorkRequestBuilder<EpisodeWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag("episodes-now")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.REPLACE, request)
    }
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        WorkManager.getInstance(context).cancelUniqueWork(IMMEDIATE_WORK)
        AlarmScheduler.cancel(context)
    }
    // ===== Умные уведомления: все события собираются в одно сводное =====
    private const val TRAY_ID = 100001
    private data class TrayItem(val id: Int, val title: String, val body: String, val releaseId: Int?)
    private fun trayPrefs(context: Context) = context.getSharedPreferences("notif_tray", Context.MODE_PRIVATE)

    private fun loadTray(context: Context): List<TrayItem> {
        val raw = trayPrefs(context).getString("items", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TrayItem(o.optInt("id"), o.optString("title"), o.optString("body"), if (o.has("rid") && !o.isNull("rid")) o.optInt("rid") else null)
            }
        }.getOrDefault(emptyList())
    }

    private fun saveTray(context: Context, items: List<TrayItem>) {
        val arr = org.json.JSONArray()
        items.takeLast(20).forEach { item ->
            arr.put(org.json.JSONObject().put("id", item.id).put("title", item.title).put("body", item.body).put("rid", item.releaseId))
        }
        trayPrefs(context).edit().putString("items", arr.toString()).apply()
    }

    /** Очистить сводку (вызывается при открытии приложения или по тапу). */
    fun clearTray(context: Context) {
        saveTray(context, emptyList())
        runCatching { NotificationManagerCompat.from(context).cancel(TRAY_ID) }
    }

    fun show(context: Context, id: Int, title: String, body: String, releaseId: Int? = null): Boolean {
        ensureChannel(context)
        if (!allowed(context)) return false
        val items = loadTray(context).filterNot { it.id == id } + TrayItem(id, title, body, releaseId)
        saveTray(context, items)
        return postTray(context, items)
    }

    private fun postTray(context: Context, items: List<TrayItem>): Boolean {
        if (items.isEmpty()) return true
        val latest = items.last()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            latest.releaseId?.let { putExtra("release_id", it) }
        }
        val pending = PendingIntent.getActivity(context, TRAY_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (items.size == 1) {
            builder.setContentTitle(latest.title).setContentText(latest.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(latest.body))
        } else {
            builder.setContentTitle("Новые серии · ${items.size}")
                .setContentText("${latest.title} — ${latest.body}")
            val inbox = NotificationCompat.InboxStyle().setSummaryText("AniLiberty")
            items.takeLast(5).forEach { inbox.addLine("${it.title} — ${it.body}") }
            builder.setStyle(inbox)
        }
        return try {
            NotificationManagerCompat.from(context).notify(TRAY_ID, builder.build())
            true
        } catch (_: SecurityException) { false }
    }

    fun test(context: Context): Boolean {
        clearTray(context)
        return show(context, 999999, "AniLiberty", "Уведомления работают. Новые серии появятся здесь.", null)
    }
    fun openSystemSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.recoverCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

class EpisodeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as AniLibertyApplication
        val settings = app.container.store.settings.value
        if (!settings.notifications) return@withContext Result.success()
        val changed = app.container.repository.checkEpisodeUpdates(notify = true)
        if (changed >= 0) Result.success() else Result.retry()
    }
}
