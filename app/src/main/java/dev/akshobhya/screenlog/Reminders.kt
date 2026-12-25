package dev.akshobhya.screenlog

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import dev.akshobhya.screenlog.data.Reminder
import dev.akshobhya.screenlog.data.reminders
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Opens the app at [route]. */
fun Context.opens(route: String, id: Int): PendingIntent =
    PendingIntent.getActivity(this, id, Intent(this, MainActivity::class.java).putExtra("go", route).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

/** One alarm at a time, for the next reminder. Nothing runs in between. Android calls this for that alarm, and after a restart, an update or a change of clock. */
class Reminders : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as App; val done = goAsync()
        app.scope.launch { try { app.repo.lib.filterNotNull().first(); run(app) } finally { done.finish() } }
    }

    companion object {
        /** Shows what is due and sets the alarm for what comes next. */
        fun run(app: App) {
            val l = app.repo.lib.value ?: return; val now = System.currentTimeMillis(); val zone = ZoneId.systemDefault()
            // After a phone was off for long, only the last six hours still matter.
            val since = maxOf(app.settings.reminded ?: now, now - 6 * 3_600_000L)
            l.reminders(since, zone).filter { it.at <= now }.forEach { show(app, it) }
            app.settings.reminded = now
            val alarms = app.getSystemService(AlarmManager::class.java)
            val call = PendingIntent.getBroadcast(app, 0, Intent(app, Reminders::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val next = l.reminders(now, zone).firstOrNull()
            when {
                next == null -> alarms.cancel(call)
                Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms() -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, call)
                else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, call)
            }
        }

        fun show(app: App, r: Reminder, channel: String = "plans", name: String = "Plans and releases") {
            val to = app.getSystemService(NotificationManager::class.java)
            to.createNotificationChannel(NotificationChannel(channel, name, NotificationManager.IMPORTANCE_DEFAULT))
            to.notify(r.id, Notification.Builder(app, channel).setSmallIcon(R.drawable.ic_note).setColor(app.settings.theme.value.accent.toArgb()).setContentTitle(r.title).setContentText(r.text).setContentIntent(app.opens(r.go, r.id)).setAutoCancel(true).build())
        }
    }
}
