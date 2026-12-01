package com.azkar.band

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Fires at each prayer / reminder / azkar time, posts the notification, and
 * sets the alarm for the next one. Also re-arms after reboot, time-zone change
 * (travel) and app update.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                handle(context.applicationContext, intent)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun handle(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        // Moved? Use the phone's latest known location (works best with "Allow all the time").
        LocationHelper.lastKnown(context)?.let { LocationHelper.save(context, prefs, it, lookupName = true) }

        if (intent.action == ACTION_FIRE) {
            val type = intent.getStringExtra(EXTRA_TYPE)?.let { runCatching { EventType.valueOf(it) }.getOrNull() }
            val prayer = intent.getIntExtra(EXTRA_PRAYER, 0)
            val at = ZonedDateTime.ofInstant(Instant.ofEpochMilli(intent.getLongExtra(EXTRA_AT, 0)), ZoneId.systemDefault())
            val lateMin = Duration.between(at, ZonedDateTime.now()).toMinutes()
            Notifier.createChannels(context)
            when (type) {
                EventType.PRAYER -> if (lateMin <= 20) Notifier.prayer(context, prefs, prayer, at)
                EventType.REMIND -> if (lateMin <= 5) Schedule.nextPrayer(prefs)?.let { (i, t) ->
                    Notifier.remind(context, prefs, i, t)
                }
                EventType.SABAH -> if (lateMin <= 120) Notifier.azkar(context, prefs, "sabah")
                EventType.MASA -> if (lateMin <= 120) Notifier.azkar(context, prefs, "masa")
                null -> {}
            }
        }
        scheduleNext(context)
    }

    companion object {
        const val ACTION_FIRE = "com.azkar.band.FIRE"
        private const val EXTRA_TYPE = "type"
        private const val EXTRA_PRAYER = "prayer"
        private const val EXTRA_AT = "at"

        /** Sets one exact alarm for the next upcoming event. */
        fun scheduleNext(context: Context): Event? {
            val prefs = Prefs(context)
            val am = context.getSystemService(AlarmManager::class.java)
            val next = Schedule.nextEvent(prefs)
            val intent = Intent(context, AlarmReceiver::class.java).setAction(ACTION_FIRE)
            if (next != null) {
                intent.putExtra(EXTRA_TYPE, next.type.name)
                    .putExtra(EXTRA_PRAYER, next.prayer)
                    .putExtra(EXTRA_AT, next.at.toInstant().toEpochMilli())
            }
            val pi = PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            am.cancel(pi)
            if (next == null) return null
            val ms = next.at.toInstant().toEpochMilli()
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            }
            return next
        }
    }
}
