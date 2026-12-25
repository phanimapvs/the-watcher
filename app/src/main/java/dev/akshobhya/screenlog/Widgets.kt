package dev.akshobhya.screenlog

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import dev.akshobhya.screenlog.data.*
import dev.akshobhya.screenlog.ui.Palette
import dev.akshobhya.screenlog.ui.paletteFor
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

// Two home screen widgets. They're drawn when your library, your theme or the day changes, and never on a timer of their own.

/** Both widgets work the same way: a button sends an action, everything else is a redraw. */
abstract class Watching : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App; val done = goAsync()
        app.scope.launch {
            try {
                val l = app.repo.lib.filterNotNull().first()
                when (intent.action) {
                    // The episode is part of the button, so a second tap can't mark the one after it.
                    MARK -> { val key = intent.getStringExtra("show"); l.episodes[key].orEmpty().firstOrNull { it.season == intent.getIntExtra("s", -1) && it.number == intent.getIntExtra("e", -1) }?.let { app.repo.watchEpisodes(listOf(it)) } }
                    ANOTHER -> app.settings.setDice(app.settings.dice.value + 1)
                    TIME -> app.settings.setEvening(TIMES.firstOrNull { it > app.settings.evening.value } ?: TIMES[0])
                }
                // What changed reaches the library a moment after it is saved.
                if (intent.action == MARK) kotlinx.coroutines.delay(400)
                draw(app, app.repo.lib.value ?: l)
            } finally { done.finish() }
        }
    }

    companion object {
        const val MARK = "mark"; const val ANOTHER = "another"; const val TIME = "time"
        private val TIMES = listOf(60, 90, 120, 180)

        suspend fun draw(app: App, l: Lib) {
            val all = AppWidgetManager.getInstance(app); val p = paletteFor(app.settings.theme.value); val today = LocalDate.now()
            fun ids(c: Class<*>) = all.getAppWidgetIds(ComponentName(app, c))
            ids(NextWidget::class.java).let { if (it.isNotEmpty()) all.updateAppWidget(it, next(app, l.upNext(today), p)) }
            ids(TonightWidget::class.java).let { if (it.isNotEmpty()) { val m = app.settings.evening.value; all.updateAppWidget(it, tonight(app, m, l.listedFor(m, today, app.settings.dice.value), p)) } }
        }

        private fun send(app: App, c: Class<*>, action: String, id: Int, more: Intent.() -> Unit = {}) =
            PendingIntent.getBroadcast(app, id, Intent(app, c).setAction(action).apply(more), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun RemoteViews.colour(p: Palette) {
            fun tint(id: Int, c: Color) = setInt(id, "setColorFilter", c.toArgb())
            tint(R.id.back, p.surf); setTextColor(R.id.small, p.accent.toArgb()); setTextColor(R.id.sub, p.dim.toArgb())
        }

        private suspend fun next(app: App, up: UpNext?, p: Palette) = RemoteViews(app.packageName, R.layout.widget_next).apply {
            colour(p); setInt(R.id.mark_back, "setColorFilter", p.accent.toArgb()); setInt(R.id.mark, "setColorFilter", p.ink.toArgb())
            val on = if (up != null) View.VISIBLE else View.GONE; listOf(R.id.picture, R.id.bar, R.id.count, R.id.button).forEach { setViewVisibility(it, on) }
            if (up == null) { setTextViewText(R.id.small, "The Watcher"); setTextViewText(R.id.name, "You're all caught up"); setTextViewText(R.id.sub, "Start a series and its next episode shows here."); setOnClickPendingIntent(R.id.root, app.opens("home", 1)); return@apply }
            val (t, e, seen, of) = up
            setTextViewText(R.id.small, "Up next"); setTextViewText(R.id.name, t.name); setTextViewText(R.id.sub, "S${e.season} E${e.number}, ${e.name}"); setTextViewText(R.id.count, "$seen of $of"); setTextColor(R.id.count, p.text.toArgb())
            setImageViewBitmap(R.id.bar, bar(seen / of.toFloat(), p)); picture(app, t)
            setContentDescription(R.id.button, "Mark ${t.name} season ${e.season} episode ${e.number} watched")
            setOnClickPendingIntent(R.id.button, send(app, NextWidget::class.java, MARK, 2) { putExtra("show", t.key); putExtra("s", e.season); putExtra("e", e.number) }); setOnClickPendingIntent(R.id.root, app.opens("title/none/${t.key}", 3))
        }

        private suspend fun tonight(app: App, minutes: Int, pick: Pair<Title, Int>?, p: Palette) = RemoteViews(app.packageName, R.layout.widget_tonight).apply {
            colour(p); listOf(R.id.time_back, R.id.night_back).forEach { setInt(it, "setColorFilter", p.soft.toArgb()) }; listOf(R.id.time, R.id.night).forEach { setTextColor(it, p.accent.toArgb()) }; setInt(R.id.another, "setColorFilter", p.accent.toArgb())
            setTextViewText(R.id.time, clock(minutes)); setContentDescription(R.id.time_button, "You have ${clock(minutes)}. Tap to change")
            setOnClickPendingIntent(R.id.time_button, send(app, TonightWidget::class.java, TIME, 4)); setOnClickPendingIntent(R.id.another_button, send(app, TonightWidget::class.java, ANOTHER, 5)); setOnClickPendingIntent(R.id.night_button, app.opens("night", 6))
            setTextViewText(R.id.small, "From your list"); setViewVisibility(R.id.picture, if (pick != null) View.VISIBLE else View.GONE)
            if (pick == null) { setTextViewText(R.id.name, "Nothing fits ${clock(minutes)}"); setTextViewText(R.id.sub, "Try a longer evening."); setOnClickPendingIntent(R.id.root, app.opens("night", 6)); return@apply }
            setTextViewText(R.id.name, pick.first.name); setTextViewText(R.id.sub, clock(pick.second) + if (pick.first.isFilm) "" else ", next episode"); picture(app, pick.first); setOnClickPendingIntent(R.id.root, app.opens("title/none/${pick.first.key}", 7))
        }

        /** The poster with round corners. Without a connection it comes from the phone, or is left out. */
        private suspend fun RemoteViews.picture(app: App, t: Title) {
            // Android stops an app whose widget takes 10 seconds, and a blocked connection can.
            val got = t.poster?.let { withTimeoutOrNull(4_000) { SingletonImageLoader.get(app).execute(ImageRequest.Builder(app).data(BuildConfig.IMG + "w185" + it).allowHardware(false).build()) } } as? SuccessResult
            if (got == null) return setViewVisibility(R.id.picture, View.GONE)
            val from = got.image.toBitmap(); val w = 185; val h = 278; val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val scale = maxOf(w / from.width.toFloat(), h / from.height.toFloat())
            val fill = BitmapShader(from, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setScale(scale, scale); postTranslate((w - from.width * scale) / 2, (h - from.height * scale) / 2) }) }
            Canvas(out).drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 30f, 30f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = fill }); setImageViewBitmap(R.id.picture, out)
        }

        private fun bar(part: Float, p: Palette): Bitmap = Bitmap.createBitmap(480, 14, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b); val paint = Paint(Paint.ANTI_ALIAS_FLAG); paint.color = p.track.toArgb(); c.drawRoundRect(0f, 0f, 480f, 14f, 7f, 7f, paint)
            if (part > 0) { paint.color = p.accent.toArgb(); c.drawRoundRect(0f, 0f, (480 * part).coerceAtLeast(14f), 14f, 7f, 7f, paint) }
        }
    }
}

class NextWidget : Watching()
class TonightWidget : Watching()
