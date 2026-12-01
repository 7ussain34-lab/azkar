package com.azkar.band

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Prayer-time calculation, fully offline. A Kotlin port of the PrayTimes.org
 * algorithm (v2.3), the same one most prayer apps and the Aladhan API use.
 * Pure Kotlin, no Android classes, so it can be unit-tested on any JVM.
 */
object PrayerCalc {

    /** Fajr angle, and Isha as an angle or as fixed minutes after Maghrib. */
    data class Method(
        val id: String,
        val name: String,
        val fajrAngle: Double,
        val ishaAngle: Double? = null,
        val ishaMinutes: Int? = null,
        val maghribMinutes: Int = 0,
    )

    val METHODS = listOf(
        Method("umm_al_qura", "Umm al-Qura, Makkah", 18.5, ishaMinutes = 90),
        Method("mwl", "Muslim World League", 18.0, 17.0),
        Method("egypt", "Egyptian General Authority", 19.5, 17.5),
        Method("karachi", "University of Islamic Sciences, Karachi", 18.0, 18.0),
        Method("isna", "ISNA (North America)", 15.0, 15.0),
        Method("dubai", "Dubai (UAE)", 18.2, 18.2),
        Method("kuwait", "Kuwait", 18.0, 17.5),
        Method("qatar", "Qatar", 18.0, ishaMinutes = 90),
        Method("gulf", "Gulf Region", 19.5, ishaMinutes = 90),
        Method("turkey", "Diyanet, Turkey", 18.0, 17.0),
        Method("jakim", "JAKIM, Malaysia", 20.0, 18.0),
        Method("kemenag", "Kemenag, Indonesia", 20.0, 18.0),
        Method("france", "UOIF, France", 12.0, 12.0),
    )

    fun method(id: String): Method = METHODS.firstOrNull { it.id == id } ?: METHODS[1]

    /** Default method for an ISO country code, as the Aladhan API picks it. */
    fun methodForCountry(countryCode: String?): String = when (countryCode?.uppercase()) {
        "SA", "YE" -> "umm_al_qura"
        "AE" -> "dubai"
        "KW" -> "kuwait"
        "QA" -> "qatar"
        "BH", "OM" -> "gulf"
        "EG", "SD", "LY", "SY", "LB", "IQ", "JO", "PS" -> "egypt"
        "PK", "IN", "BD", "AF" -> "karachi"
        "US", "CA" -> "isna"
        "TR" -> "turkey"
        "MY", "SG", "BN" -> "jakim"
        "ID" -> "kemenag"
        "FR" -> "france"
        else -> "mwl"
    }

    /** Times as minutes after local midnight (may be < 0 or >= 1440 near the poles). */
    data class Times(
        val fajr: Int, val sunrise: Int, val dhuhr: Int,
        val asr: Int, val maghrib: Int, val isha: Int,
    ) {
        /** The five prayers, in order (sunrise is not a prayer). */
        val prayers get() = listOf(fajr, dhuhr, asr, maghrib, isha)
    }

    /**
     * @param utcOffsetHours the local UTC offset on that date (e.g. 3.0 for Riyadh)
     * @param hanafiAsr true for Hanafi Asr (shadow factor 2), false for the majority (1)
     * @param ramadan Umm al-Qura uses 120 minutes for Isha in Ramadan instead of 90
     */
    fun compute(
        year: Int, month: Int, day: Int,
        lat: Double, lng: Double, utcOffsetHours: Double,
        method: Method, hanafiAsr: Boolean = false, ramadan: Boolean = false,
    ): Times {
        val jDate = julian(year, month, day) - lng / (15.0 * 24.0)

        fun sunPosition(jd: Double): Pair<Double, Double> {  // declination, equation of time
            val d = jd - 2451545.0
            val g = fixAngle(357.529 + 0.98560028 * d)
            val q = fixAngle(280.459 + 0.98564736 * d)
            val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
            val e = 23.439 - 0.00000036 * d
            val ra = darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0
            val eqt = q / 15.0 - fixHour(ra)
            val decl = darcsin(dsin(e) * dsin(l))
            return decl to eqt
        }

        fun midDay(t: Double) = fixHour(12 - sunPosition(jDate + t).second)

        fun sunAngleTime(angle: Double, t: Double, ccw: Boolean = false): Double {
            val decl = sunPosition(jDate + t).first
            val noon = midDay(t)
            val x = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
            val h = darccos(x) / 15.0   // NaN when the sun never reaches that angle
            return noon + if (ccw) -h else h
        }

        fun asrTime(factor: Double, t: Double): Double {
            val decl = sunPosition(jDate + t).first
            val angle = -darccot(factor + dtan(abs(lat - decl)))
            return sunAngleTime(angle, t)
        }

        // One iteration from rough guesses, as in PrayTimes.
        val riseSet = 0.833
        val fajr = sunAngleTime(method.fajrAngle, 5 / 24.0, ccw = true)
        val sunrise = sunAngleTime(riseSet, 6 / 24.0, ccw = true)
        val dhuhr = midDay(12 / 24.0)
        val asr = asrTime(if (hanafiAsr) 2.0 else 1.0, 13 / 24.0)
        val sunset = sunAngleTime(riseSet, 18 / 24.0)
        var isha = method.ishaAngle?.let { sunAngleTime(it, 18 / 24.0) } ?: Double.NaN

        val shift = utcOffsetHours - lng / 15.0
        var f = fajr + shift
        val sr = sunrise + shift
        val dh = dhuhr + shift
        val a = asr + shift
        val ss = sunset + shift
        isha += shift

        // High latitudes: angle-based rule (Aladhan's default) when Fajr/Isha are missing or too far.
        val night = fixHour(sr - ss)  // sunset → next sunrise
        if (!night.isNaN()) {
            val fajrPortion = method.fajrAngle / 60.0 * night
            if (f.isNaN() || fixHour(sr - f) > fajrPortion) f = sr - fajrPortion
            method.ishaAngle?.let { angle ->
                val ishaPortion = angle / 60.0 * night
                if (isha.isNaN() || fixHour(isha - ss) > ishaPortion) isha = ss + ishaPortion
            }
        }

        val maghrib = ss + method.maghribMinutes / 60.0
        method.ishaMinutes?.let { isha = maghrib + (if (ramadan && method.id == "umm_al_qura") 120 else it) / 60.0 }

        return Times(toMin(f), toMin(sr), toMin(dh), toMin(a), toMin(maghrib), toMin(isha))
    }

    private fun toMin(hours: Double): Int =
        if (hours.isNaN()) -1 else floor(hours * 60.0 + 0.5).toInt()

    private fun julian(year0: Int, month0: Int, day: Int): Double {
        var year = year0
        var month = month0
        if (month <= 2) { year -= 1; month += 12 }
        val a = floor(year / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (year + 4716)) + floor(30.6001 * (month + 1)) + day + b - 1524.5
    }

    private fun rad(d: Double) = d * Math.PI / 180.0
    private fun deg(r: Double) = r * 180.0 / Math.PI
    private fun dsin(d: Double) = sin(rad(d))
    private fun dcos(d: Double) = cos(rad(d))
    private fun dtan(d: Double) = tan(rad(d))
    private fun darcsin(x: Double) = deg(asin(x))
    private fun darccos(x: Double) = deg(acos(x))
    private fun darctan2(y: Double, x: Double) = deg(atan2(y, x))
    private fun darccot(x: Double) = deg(atan(1.0 / x))
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, 24.0)

}
