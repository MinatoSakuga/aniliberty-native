package top.anilibris.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import top.anilibris.app.AniLibrisApplication
import top.anilibris.app.MainActivity
import top.anilibris.app.R
import top.anilibris.app.data.Rules
import top.anilibris.app.data.ScheduleItem
import top.anilibris.app.data.imageUrl
import top.anilibris.app.ui.accents

/** Виджет «Расписание»: день недели, ряд карточек тайтлов (по 3), листание стрелками. */
class ScheduleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        ScheduleWidget.refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        intent.action?.let { ScheduleWidget.handle(context, it) }
    }
}

object ScheduleWidget {
    const val ACTION_PREV = "top.anilibris.app.widget.SCHEDULE_PREV"
    const val ACTION_NEXT = "top.anilibris.app.widget.SCHEDULE_NEXT"
    const val ACTION_DAY = "top.anilibris.app.widget.SCHEDULE_DAY_"
    const val PAGE = 3
    private const val PREFS = "schedule_widget"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap.newKeySet<Int>()
    private val dayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    private val chipIds = intArrayOf(R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5, R.id.c6)
    private val slotIds = intArrayOf(R.id.s0, R.id.s1, R.id.s2)
    private val posterIds = intArrayOf(R.id.s0p, R.id.s1p, R.id.s2p)
    private val titleIds = intArrayOf(R.id.s0t, R.id.s1t, R.id.s2t)
    private val subIds = intArrayOf(R.id.s0s, R.id.s1s, R.id.s2s)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun repo(c: Context) = (c.applicationContext as AniLibrisApplication).container.repository

    /** Выбранный день (0 = понедельник). По умолчанию — сегодня. */
    fun currentDay(c: Context): Int =
        prefs(c).getInt("day", -1).takeIf { it in 0..6 } ?: (LocalDate.now().dayOfWeek.value - 1)

    private fun dayItems(c: Context, day: Int): List<ScheduleItem> {
        val repo = repo(c)
        val releases = repo.releases.value
        val hideAdult = repo.settings.value.hideAdult
        return repo.home.value.schedule.filter {
            it.release.publishDay?.value == day + 1 && Rules.visible(releases[it.release.id] ?: it.release, hideAdult)
        }
    }

    private fun offset(c: Context, count: Int): Int =
        prefs(c).getInt("offset", 0).coerceIn(0, maxOf(0, count - PAGE))

    /** Обрабатывает нажатия: смена дня, листание назад и вперёд. */
    fun handle(c: Context, action: String) {
        val p = prefs(c)
        when {
            action == ACTION_PREV -> {
                val count = dayItems(c, currentDay(c)).size
                p.edit().putInt("offset", maxOf(0, offset(c, count) - PAGE)).apply()
            }
            action == ACTION_NEXT -> {
                val count = dayItems(c, currentDay(c)).size
                p.edit().putInt("offset", minOf(maxOf(0, count - PAGE), offset(c, count) + PAGE)).apply()
            }
            action.startsWith(ACTION_DAY) -> {
                val day = action.removePrefix(ACTION_DAY).toIntOrNull() ?: return
                p.edit().putInt("day", day).putInt("offset", 0).apply()
            }
            else -> return
        }
        refresh(c)
    }

    /** Перерисовывает все экземпляры виджета по расписанию и настройкам. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val ids = manager.getAppWidgetIds(ComponentName(app, ScheduleWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val repo = repo(app)
        val settings = repo.store.settings.value
        val dark = settings.themeMode != "light"
        val accent = (accents.firstOrNull { it.key == settings.accent } ?: accents.first()).color.toArgb()
        val primary = if (dark) AColor.WHITE else AColor.rgb(23, 24, 28)
        val secondary = if (dark) AColor.argb(170, 255, 255, 255) else AColor.argb(170, 23, 24, 28)
        val idle = if (dark) AColor.argb(40, 255, 255, 255) else AColor.argb(30, 0, 0, 0)

        val day = currentDay(app)
        val items = dayItems(app, day)
        val start = offset(app, items.size)
        val page = items.drop(start).take(PAGE)

        val views = RemoteViews(app.packageName, R.layout.widget_schedule)
        views.setInt(R.id.root, "setBackgroundResource", if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
        views.setTextViewText(R.id.header, "Расписание")
        views.setTextColor(R.id.header, accent)
        views.setTextViewText(R.id.count, if (items.isEmpty()) "" else "${start + 1}–${start + page.size} из ${items.size}")
        views.setTextColor(R.id.count, secondary)
        views.setTextColor(R.id.prev, primary)
        views.setTextColor(R.id.next, primary)
        views.setOnClickPendingIntent(R.id.prev, broadcast(app, ACTION_PREV, 1))
        views.setOnClickPendingIntent(R.id.next, broadcast(app, ACTION_NEXT, 2))
        views.setViewVisibility(R.id.prev, if (start > 0) View.VISIBLE else View.INVISIBLE)
        views.setViewVisibility(R.id.next, if (start + PAGE < items.size) View.VISIBLE else View.INVISIBLE)

        for (i in 0 until 7) {
            val active = i == day
            views.setTextViewText(chipIds[i], dayNames[i])
            views.setInt(chipIds[i], "setBackgroundColor", if (active) accent else idle)
            views.setTextColor(chipIds[i], if (active) AColor.WHITE else primary)
            views.setOnClickPendingIntent(chipIds[i], broadcast(app, ACTION_DAY + i, 10 + i))
        }

        for (i in 0 until PAGE) {
            val item = page.getOrNull(i)
            if (item == null) {
                views.setViewVisibility(slotIds[i], View.GONE)
                continue
            }
            val r = item.release
            views.setViewVisibility(slotIds[i], View.VISIBLE)
            views.setTextViewText(titleIds[i], r.name.main)
            views.setTextColor(titleIds[i], primary)
            views.setTextViewText(subIds[i], item.next?.let { "Серия $it" } ?: if (item.complete) "Сезон вышел" else "Скоро")
            views.setTextColor(subIds[i], secondary)
            val poster = posterFile(app, r.id)
            if (poster.exists()) {
                views.setImageViewBitmap(posterIds[i], BitmapFactory.decodeFile(poster.path))
            } else {
                views.setImageViewBitmap(posterIds[i], null)
                fetchPoster(app, r.id, imageUrl(r.poster))
            }
            views.setOnClickPendingIntent(slotIds[i], openApp(app, 20 + i, r.id))
        }

        views.setViewVisibility(R.id.empty, if (items.isEmpty()) View.VISIBLE else View.GONE)
        views.setTextColor(R.id.empty, secondary)
        views.setTextViewText(
            R.id.empty,
            if (repo.home.value.schedule.isEmpty()) "Откройте приложение, чтобы загрузить расписание" else "На этот день серий нет",
        )
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    private fun broadcast(context: Context, action: String, code: Int): PendingIntent {
        val intent = Intent(context, ScheduleWidgetProvider::class.java).setAction(action)
        return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun openApp(context: Context, requestCode: Int, releaseId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("release_id", releaseId)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun posterFile(context: Context, releaseId: Int) = File(context.filesDir, "widget_sched_poster_$releaseId.png")

    /** Скачивает постер, скругляет углы и сохраняет в файл. Затем перерисовывает виджет. */
    private fun fetchPoster(context: Context, releaseId: Int, url: String?) {
        if (url == null || !inFlight.add(releaseId)) return
        scope.launch {
            try {
                val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
                val result = ImageLoader(context).execute(request) as? SuccessResult
                val source = (result?.drawable as? BitmapDrawable)?.bitmap
                if (source != null) {
                    val rounded = roundedPoster(source)
                    FileOutputStream(posterFile(context, releaseId)).use { rounded.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    refresh(context)
                }
            } catch (e: Exception) {
                // Без постера карточка остаётся пустой, остальное работает.
            } finally {
                inFlight.remove(releaseId)
            }
        }
    }

    private fun roundedPoster(src: Bitmap): Bitmap {
        val w = 210
        val h = 288
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 24f, 24f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = src.width * scale
        val dh = src.height * scale
        canvas.drawBitmap(src, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), paint)
        return out
    }
}
