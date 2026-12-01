package com.azkar.band

import android.content.Context
import android.text.format.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

val PRAYER_NAMES = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")
const val SUNRISE_NAME = "الشروق"
private val HIJRI_MONTHS = listOf(
    "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
    "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
)

/** One day's prayer times at the saved location, as real moments in time. */
class PrayerDay(val date: LocalDate, val prayers: List<ZonedDateTime>, val sunrise: ZonedDateTime?) {
    companion object {
        fun of(prefs: Prefs, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): PrayerDay {
            val offsetH = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
            val t = PrayerCalc.compute(
                date.year, date.monthValue, date.dayOfMonth, prefs.lat, prefs.lng, offsetH,
                prefs.method, prefs.hanafiAsr, ramadan = isRamadan(date),
            )
            val midnight = date.atStartOfDay(zone)
            fun at(m: Int) = if (m < 0) null else midnight.plusMinutes(m.toLong())
            return PrayerDay(date, t.prayers.map { at(it) ?: midnight }, at(t.sunrise))
        }

        fun isRamadan(date: LocalDate): Boolean = try {
            HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR) == 9
        } catch (e: Exception) { false }

        fun hijri(date: LocalDate): String = try {
            val h = HijrahDate.from(date)
            "${h.get(ChronoField.DAY_OF_MONTH)} ${HIJRI_MONTHS[h.get(ChronoField.MONTH_OF_YEAR) - 1]} ${h.get(ChronoField.YEAR)}هـ"
        } catch (e: Exception) { "" }
    }
}

enum class EventType { REMIND, PRAYER, SABAH, MASA }

data class Event(val type: EventType, val prayer: Int, val at: ZonedDateTime)

object Schedule {
    /** Every alert from the start of today through tomorrow, in time order. */
    fun events(prefs: Prefs, now: ZonedDateTime = ZonedDateTime.now()): List<Event> {
        if (!prefs.hasLocation) return emptyList()
        val out = mutableListOf<Event>()
        for (d in 0..1L) {
            val day = PrayerDay.of(prefs, now.toLocalDate().plusDays(d), now.zone)
            day.prayers.forEachIndexed { i, t ->
                if (prefs.prayerAlerts) {
                    out += Event(EventType.PRAYER, i, t)
                    if (prefs.remindBefore > 0) out += Event(EventType.REMIND, i, t.minusMinutes(prefs.remindBefore.toLong()))
                }
            }
            if (prefs.azkarAlerts) {
                out += Event(EventType.SABAH, 0, day.prayers[0].plusMinutes(prefs.sabahOffset.toLong()))
                out += Event(EventType.MASA, 2, day.prayers[2].plusMinutes(prefs.masaOffset.toLong()))
            }
        }
        return out.sortedBy { it.at }
    }

    fun nextEvent(prefs: Prefs, now: ZonedDateTime = ZonedDateTime.now()): Event? =
        events(prefs, now).firstOrNull { it.at.isAfter(now) }

    /** The next prayer (index 0-4) and its time, looking into tomorrow after Isha. */
    fun nextPrayer(prefs: Prefs, now: ZonedDateTime = ZonedDateTime.now()): Pair<Int, ZonedDateTime>? {
        if (!prefs.hasLocation) return null
        for (d in 0..1L) {
            val day = PrayerDay.of(prefs, now.toLocalDate().plusDays(d), now.zone)
            day.prayers.forEachIndexed { i, t -> if (t.isAfter(now)) return i to t }
        }
        return null
    }

    fun fmt(context: Context, t: ZonedDateTime?): String {
        if (t == null) return "--:--"
        if (DateFormat.is24HourFormat(context)) return "%02d:%02d".format(t.hour, t.minute)
        val h = if (t.hour % 12 == 0) 12 else t.hour % 12
        return "%d:%02d %s".format(h, t.minute, if (t.hour < 12) "ص" else "م")
    }

    fun countdown(from: ZonedDateTime, to: ZonedDateTime): String {
        val mins = java.time.Duration.between(from, to).toMinutes().coerceAtLeast(0)
        val h = mins / 60
        val m = mins % 60
        return if (h > 0) "${h} س ${m} د" else "${m} د"
    }
}
