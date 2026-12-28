@file:androidx.annotation.OptIn(UnstableApi::class)

package top.anilibris.app.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Rational
import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import kotlinx.coroutines.flow.MutableStateFlow
import top.anilibris.app.MainActivity

/**
 * Один плеер на всё приложение. Его держит и экран плеера, и сервис фонового воспроизведения,
 * поэтому звук не останавливается при сворачивании и есть управление в шторке.
 */
object PlaybackHolder {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    /** Открыт ли экран плеера (нужно, чтобы включать картинку в картинке только при просмотре). */
    @Volatile var playerOpen = false
    /** Какая серия сейчас загружена в плеер (чтобы не продолжать с позиции чужой серии). */
    @Volatile var episodeId: String? = null
    val inPip = MutableStateFlow(false)

    @Synchronized
    fun ensure(context: Context): ExoPlayer {
        player?.let { return it }
        val app = context.applicationContext
        val p = ExoPlayer.Builder(app).setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            playWhenReady = true
        }
        val open = PendingIntent.getActivity(
            app, 0, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(app, p).setSessionActivity(open).build()
        player = p
        return p
    }

    @Synchronized
    fun session(context: Context): MediaSession { ensure(context); return session!! }

    // Усиление сверх системной громкости (LoudnessEnhancer на аудиосессии плеера), в милибелах.
    private var boost: LoudnessEnhancer? = null
    private var boostSession = 0
    @Volatile var boostMb = 0
        private set

    @Synchronized
    fun attachBoost(sessionId: Int) {
        if (sessionId <= 0 || (sessionId == boostSession && boost != null)) return
        runCatching { boost?.release() }
        boostSession = sessionId
        boost = runCatching { LoudnessEnhancer(sessionId).apply { setTargetGain(boostMb); enabled = boostMb > 0 } }.getOrNull()
    }

    @Synchronized
    fun setBoostMb(mb: Int) {
        boostMb = mb.coerceIn(0, 600)
        runCatching { boost?.apply { setTargetGain(boostMb); enabled = boostMb > 0 } }
    }

    /** Приложение ушло в фон без картинки в картинке — серия на паузу. */
    fun pauseBackground() { player?.pause() }

    /** Экран выключен — ставим на паузу (звук в фоне не играет, пока пользователь не вернётся). */
    fun pauseOnScreenOff() { player?.pause() }

    /** Полностью останавливает воспроизведение и убирает серию из плеера. */
    fun stop() { player?.let { it.stop(); it.clearMediaItems() } }
}

/** Сервис держит воспроизведение в фоне и показывает уведомление с управлением. */
class PlaybackService : androidx.media3.session.MediaSessionService() {
    override fun onCreate() {
        super.onCreate()
        // Своя маленькая иконка для уведомления плеера: стандартная не всегда видна в строке статуса.
        val notification = androidx.media3.session.DefaultMediaNotificationProvider.Builder(this).build()
        notification.setSmallIcon(top.anilibris.app.R.drawable.ic_notification)
        setMediaNotificationProvider(notification)
        addSession(PlaybackHolder.session(this))
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = PlaybackHolder.session(this)
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = PlaybackHolder.ensure(this)
        if (!p.isPlaying) { PlaybackHolder.stop(); stopSelf() }
    }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Переводит окно в режим «картинка в картинке» (16:9). */
fun Activity.enterPip() {
    enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
}
