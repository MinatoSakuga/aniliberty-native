package top.anilibris.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.RemoteViews
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import top.anilibris.app.AniLibrisApplication
import top.anilibris.app.MainActivity
import top.anilibris.app.R
import top.anilibris.app.data.WatchEntry
import top.anilibris.app.data.imageUrl
import top.anilibris.app.data.Release
import top.anilibris.app.ui.accents
import androidx.compose.ui.graphics.toArgb

/** Виджет «Продолжить просмотр»: один размер, на всю ширину. Показывает последний просмотренный тайтл. */
class ContinueWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ContinueWidget.refresh(context)
    }
}

object ContinueWidget {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Перерисовывает все экземпляры виджета по текущей истории и настройкам. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, ContinueWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val repo = (app as AniLibrisApplication).container.repository
        val releases: Map<Int, Release> = repo.releases.value
        val settings = repo.store.settings.value
        val entry = repo.library.value.history.values
            .filter { (it.opened || it.time > 0) && !it.watched && releases[it.releaseId] != null }
            .maxByOrNull { it.updatedAt }
        val release = entry?.let { releases[it.releaseId] }
        val dark = settings.themeMode != "light"
        val accent = (accents.firstOrNull { it.key == settings.accent } ?: accents.first()).color.toArgb()

        val views = RemoteViews(app.packageName, R.layout.widget_continue)
        views.setInt(R.id.root, "setBackgroundResource", if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
        val primary = if (dark) AColor.WHITE else AColor.rgb(23, 24, 28)
        val secondary = if (dark) AColor.argb(170, 255, 255, 255) else AColor.argb(170, 23, 24, 28)
        views.setTextColor(R.id.title, primary)
        views.setTextColor(R.id.episode, secondary)
        views.setTextColor(R.id.label, accent)

        if (entry == null || release == null) {
            views.setTextViewText(R.id.label, "AniLibris")
            views.setTextViewText(R.id.title, "Пока ничего не смотрели")
            views.setTextViewText(R.id.episode, "Откройте приложение и выберите серию")
            views.setViewVisibility(R.id.play, View.GONE)
            views.setImageViewBitmap(R.id.poster, null)
            views.setOnClickPendingIntent(R.id.root, openApp(app, requestCode = 1, extra = null))
        } else {
            views.setTextViewText(R.id.label, "Продолжить просмотр")
            views.setTextViewText(R.id.title, release.name.main)
            views.setTextViewText(R.id.episode, "${episodeNumber(entry)} серия")
            views.setViewVisibility(R.id.play, View.VISIBLE)
            views.setImageViewBitmap(R.id.play, playBitmap(app, accent))
            val poster = posterFile(app, release.id)
            if (poster.exists()) {
                views.setImageViewBitmap(R.id.poster, android.graphics.BitmapFactory.decodeFile(poster.path))
            } else {
                views.setImageViewBitmap(R.id.poster, null)
                fetchPoster(app, release.id, imageUrl(release.poster))
            }
            // Тап по карточке открывает тайтл, «play» сразу запускает последнюю серию.
            views.setOnClickPendingIntent(R.id.root, openApp(app, requestCode = 2, extra = "release_id" to release.id))
            views.setOnClickPendingIntent(R.id.play, openApp(app, requestCode = 3, extra = "continue_release" to release.id))
        }
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    private fun episodeNumber(entry: WatchEntry): String =
        if (entry.ordinal % 1.0 == 0.0) entry.ordinal.toInt().toString() else entry.ordinal.toString()

    private fun openApp(context: Context, requestCode: Int, extra: Pair<String, Int>?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        extra?.let { intent.putExtra(it.first, it.second) }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun posterFile(context: Context, releaseId: Int) = File(context.filesDir, "widget_poster_$releaseId.png")

    /** Скачивает постер, скругляет углы и сохраняет в файл. После этого перерисовывает виджет. */
    private fun fetchPoster(context: Context, releaseId: Int, url: String?) {
        if (url == null) return
        scope.launch {
            try {
                val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
                val result = ImageLoader(context).execute(request) as? SuccessResult ?: return@launch
                val source = (result.drawable as? BitmapDrawable)?.bitmap ?: return@launch
                val rounded = roundedPoster(source)
                FileOutputStream(posterFile(context, releaseId)).use { rounded.compress(Bitmap.CompressFormat.PNG, 100, it) }
                refresh(context)
            } catch (e: Exception) {
                // Без постера виджет всё равно работает.
            }
        }
    }

    private fun roundedPoster(src: Bitmap): Bitmap {
        val w = 216
        val h = 296
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 56f, 56f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = src.width * scale
        val dh = src.height * scale
        canvas.drawBitmap(src, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), paint)
        return out
    }

    /** Круглая кнопка «play» в цвете акцента. */
    private fun playBitmap(context: Context, accent: Int): Bitmap {
        val size = (44 * context.resources.displayMetrics.density).toInt()
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = AColor.WHITE
        val s = size.toFloat()
        val triangle = Path().apply {
            moveTo(s * 0.40f, s * 0.30f)
            lineTo(s * 0.72f, s * 0.50f)
            lineTo(s * 0.40f, s * 0.70f)
            close()
        }
        canvas.drawPath(triangle, paint)
        return out
    }
}

