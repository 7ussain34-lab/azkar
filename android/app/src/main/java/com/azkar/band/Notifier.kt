package com.azkar.band

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.ZonedDateTime

/**
 * Posts phone notifications. Huawei Health copies them to the band,
 * so every message here is what you see on your wrist.
 */
object Notifier {
    private const val CH_PRAYER = "prayer"
    private const val CH_REMIND = "remind"
    private const val CH_AZKAR = "azkar"

    private const val ID_PRAYER = 100
    private const val ID_REMIND = 110
    private const val ID_TODAY = 120
    private const val ID_SABAH = 200
    private const val ID_MASA = 400

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER, "Prayer time (أذان)", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_REMIND, "Before prayer", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_AZKAR, "Azkar", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun builder(context: Context, channel: String, title: String, text: String): Notification.Builder {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
    }

    private fun post(context: Context, id: Int, n: Notification) {
        try {
            context.getSystemService(NotificationManager::class.java).notify(id, n)
        } catch (e: SecurityException) { /* notifications not allowed */ }
    }

    private fun place(prefs: Prefs) = prefs.city.ifEmpty { "%.3f, %.3f".format(prefs.lat, prefs.lng) }

    private fun nextLine(context: Context, prefs: Prefs, now: ZonedDateTime): String {
        val (i, t) = Schedule.nextPrayer(prefs, now) ?: return ""
        return "الصلاة القادمة: ${PRAYER_NAMES[i]} ${Schedule.fmt(context, t)} (بعد ${Schedule.countdown(now, t)})"
    }

    /** At the prayer time. */
    fun prayer(context: Context, prefs: Prefs, index: Int, at: ZonedDateTime) {
        val now = ZonedDateTime.now()
        val text = "${PRAYER_NAMES[index]} ${Schedule.fmt(context, at)} · ${place(prefs)}\n" +
            nextLine(context, prefs, now.plusMinutes(1))
        post(context, ID_PRAYER, builder(context, CH_PRAYER, "🕌 حان الآن وقت صلاة ${PRAYER_NAMES[index]}", text).build())
    }

    /** A few minutes before the prayer. */
    fun remind(context: Context, prefs: Prefs, index: Int, at: ZonedDateTime) {
        val now = ZonedDateTime.now()
        val title = "⏳ ${PRAYER_NAMES[index]} بعد ${Schedule.countdown(now, at)}"
        val text = "صلاة ${PRAYER_NAMES[index]} الساعة ${Schedule.fmt(context, at)} · ${place(prefs)}"
        post(context, ID_REMIND, builder(context, CH_REMIND, title, text).build())
    }

    /** All of today's times plus the next prayer, sent on demand from the app. */
    fun today(context: Context, prefs: Prefs) {
        val now = ZonedDateTime.now()
        post(context, ID_TODAY, builder(context, CH_PRAYER, "🕌 مواقيت اليوم · ${place(prefs)}",
            todayText(context, prefs, now)).build())
    }

    fun todayText(context: Context, prefs: Prefs, now: ZonedDateTime): String {
        val day = PrayerDay.of(prefs, now.toLocalDate(), now.zone)
        val sb = StringBuilder(PrayerDay.hijri(now.toLocalDate())).append('\n')
        day.prayers.forEachIndexed { i, t ->
            sb.append("${PRAYER_NAMES[i]} ${Schedule.fmt(context, t)}\n")
            if (i == 0) sb.append("$SUNRISE_NAME ${Schedule.fmt(context, day.sunrise)}\n")
        }
        sb.append(nextLine(context, prefs, now))
        return sb.toString()
    }

    /** One azkar message ([index] from 0), in reading order; part 1 clears the last session's. */
    fun azkarPart(context: Context, prefs: Prefs, session: String, index: Int) {
        val msgs = Azkar.messages(context, session, prefs.chunkChars, prefs.pace)
        val m = msgs.getOrNull(index) ?: return
        val baseId = if (session == "sabah") ID_SABAH else ID_MASA
        if (index == 0) {
            val nm = context.getSystemService(NotificationManager::class.java)
            for (k in 0 until 99) nm.cancel(baseId + k)
        }
        post(context, baseId + index, builder(context, CH_AZKAR, m.title, m.body).setWhen(System.currentTimeMillis()).build())
    }
}
