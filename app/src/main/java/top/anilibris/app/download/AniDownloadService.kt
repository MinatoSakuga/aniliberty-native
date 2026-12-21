package top.anilibris.app.download

import android.app.Notification
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import top.anilibris.app.R

class AniDownloadService : DownloadService(
    Downloads.FOREGROUND_ID, 1000L, Downloads.CHANNEL_ID, R.string.app_name, R.string.app_name
) {
    override fun getDownloadManager(): DownloadManager = Downloads.manager()
    override fun getScheduler(): Scheduler? = null
    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        Downloads.foregroundNotification(downloads)
}
