package com.azkar.band

import android.content.Context
import android.content.SharedPreferences

/** All settings, stored on the phone. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("azkar_band", Context.MODE_PRIVATE)

    val hasLocation: Boolean get() = sp.contains("lat")
    var lat: Double
        get() = sp.getString("lat", "0")!!.toDouble()
        set(v) = sp.edit().putString("lat", v.toString()).apply()
    var lng: Double
        get() = sp.getString("lng", "0")!!.toDouble()
        set(v) = sp.edit().putString("lng", v.toString()).apply()
    var city: String
        get() = sp.getString("city", "")!!
        set(v) = sp.edit().putString("city", v).apply()
    var countryCode: String
        get() = sp.getString("country", "")!!
        set(v) = sp.edit().putString("country", v).apply()

    /** "auto" picks the official method for the country you are in. */
    var methodChoice: String
        get() = sp.getString("method", "auto")!!
        set(v) = sp.edit().putString("method", v).apply()
    var hanafiAsr: Boolean
        get() = sp.getBoolean("hanafi", false)
        set(v) = sp.edit().putBoolean("hanafi", v).apply()

    var prayerAlerts: Boolean
        get() = sp.getBoolean("prayer_alerts", true)
        set(v) = sp.edit().putBoolean("prayer_alerts", v).apply()
    /** Minutes before each prayer for a heads-up; 0 turns it off. */
    var remindBefore: Int
        get() = sp.getInt("remind_before", 10)
        set(v) = sp.edit().putInt("remind_before", v).apply()
    var azkarAlerts: Boolean
        get() = sp.getBoolean("azkar_alerts", true)
        set(v) = sp.edit().putBoolean("azkar_alerts", v).apply()
    /** Morning azkar: minutes after Fajr. Evening azkar: minutes after Asr. */
    var sabahOffset: Int
        get() = sp.getInt("sabah_offset", 15)
        set(v) = sp.edit().putInt("sabah_offset", v).apply()
    var masaOffset: Int
        get() = sp.getInt("masa_offset", 15)
        set(v) = sp.edit().putInt("masa_offset", v).apply()
    /** Azkar are split into band messages of about this many characters. */
    var chunkChars: Int
        get() = sp.getInt("chunk_chars", 800)
        set(v) = sp.edit().putInt("chunk_chars", v).apply()

    fun setLocation(lat: Double, lng: Double) {
        sp.edit().putString("lat", lat.toString()).putString("lng", lng.toString()).apply()
    }

    val method: PrayerCalc.Method
        get() = PrayerCalc.method(
            if (methodChoice == "auto") PrayerCalc.methodForCountry(countryCode) else methodChoice
        )
}
