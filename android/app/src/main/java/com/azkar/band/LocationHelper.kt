package com.azkar.band

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import java.util.Locale

object LocationHelper {
    fun hasPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Newest location any provider already knows, without turning on GPS. */
    fun lastKnown(context: Context): Location? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return try {
            lm.getProviders(true).mapNotNull {
                try { lm.getLastKnownLocation(it) } catch (e: Exception) { null }
            }.maxByOrNull { it.time }
        } catch (e: Exception) { null }
    }

    /** Asks for a fresh fix (network first, then GPS); calls back on the main thread. */
    fun requestFresh(context: Context, timeoutMs: Long = 30_000, done: (Location?) -> Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        if (lm == null || !hasPermission(context)) { done(null); return }
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) { finish(location) }
            override fun onProviderDisabled(provider: String) {}
            override fun onProviderEnabled(provider: String) {}
            @Deprecated("old API") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
            fun finish(l: Location?) {
                if (finished) return
                finished = true
                try { lm.removeUpdates(this) } catch (e: Exception) {}
                done(l ?: lastKnown(context))
            }
        }
        try {
            val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
                .filter { lm.isProviderEnabled(it) }
            if (providers.isEmpty()) { done(lastKnown(context)); return }
            for (p in providers) lm.requestLocationUpdates(p, 0L, 0f, listener, Looper.getMainLooper())
        } catch (e: SecurityException) { done(null); return }
        handler.postDelayed({ listener.finish(null) }, timeoutMs)
    }

    /** City name and country code; needs internet, so call it off the main thread. */
    @Suppress("DEPRECATION")
    fun placeName(context: Context, lat: Double, lng: Double): Pair<String, String>? = try {
        if (!Geocoder.isPresent()) null
        else Geocoder(context, Locale("ar")).getFromLocation(lat, lng, 1)?.firstOrNull()?.let { a ->
            val name = a.locality ?: a.subAdminArea ?: a.adminArea ?: a.countryName ?: ""
            name to (a.countryCode ?: "")
        }
    } catch (e: Exception) { null }

    /**
     * Saves [loc] if it moved more than 3 km from the saved place. Looks up the
     * city name too (slow, so only off the main thread). Returns true if it changed.
     */
    fun save(context: Context, prefs: Prefs, loc: Location, lookupName: Boolean): Boolean {
        if (prefs.hasLocation) {
            val d = FloatArray(1)
            Location.distanceBetween(prefs.lat, prefs.lng, loc.latitude, loc.longitude, d)
            if (d[0] < 3000 && prefs.city.isNotEmpty()) return false
        }
        prefs.setLocation(loc.latitude, loc.longitude)
        if (lookupName) {
            placeName(context, loc.latitude, loc.longitude)?.let { (city, cc) ->
                prefs.city = city
                if (cc.isNotEmpty()) prefs.countryCode = cc
            } ?: run { prefs.city = "" }
        } else prefs.city = ""
        return true
    }
}
