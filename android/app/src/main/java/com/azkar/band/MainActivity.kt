package com.azkar.band

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.ZonedDateTime

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 30_000) }
    }
    private val methodIds = listOf("auto") + PrayerCalc.METHODS.map { it.id }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        Notifier.createChannels(this)

        val method = findViewById<Spinner>(R.id.method)
        method.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Automatic (by country)") + PrayerCalc.METHODS.map { it.name })
        method.setSelection(methodIds.indexOf(prefs.methodChoice).coerceAtLeast(0))
        method.onItemSelectedListener = onSelect { prefs.methodChoice = methodIds[it]; changed() }

        val asr = findViewById<Spinner>(R.id.asr)
        asr.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Asr: Standard (Shafi'i, Maliki, Hanbali)", "Asr: Hanafi"))
        asr.setSelection(if (prefs.hanafiAsr) 1 else 0)
        asr.onItemSelectedListener = onSelect { prefs.hanafiAsr = it == 1; changed() }

        bindSwitch(R.id.sw_prayer, prefs.prayerAlerts) { prefs.prayerAlerts = it }
        bindSwitch(R.id.sw_azkar, prefs.azkarAlerts) { prefs.azkarAlerts = it }
        findViewById<EditText>(R.id.remind_before).setText(prefs.remindBefore.toString())
        findViewById<EditText>(R.id.sabah_offset).setText(prefs.sabahOffset.toString())
        findViewById<EditText>(R.id.masa_offset).setText(prefs.masaOffset.toString())
        findViewById<EditText>(R.id.chunk_chars).setText(prefs.chunkChars.toString())
        findViewById<EditText>(R.id.pace).setText(prefs.pace.toString())

        findViewById<Button>(R.id.btn_save).setOnClickListener {
            prefs.remindBefore = num(R.id.remind_before, prefs.remindBefore, 0, 120)
            prefs.sabahOffset = num(R.id.sabah_offset, prefs.sabahOffset, 0, 180)
            prefs.masaOffset = num(R.id.masa_offset, prefs.masaOffset, 0, 180)
            prefs.chunkChars = num(R.id.chunk_chars, prefs.chunkChars, 80, 2000)
            prefs.pace = (findViewById<EditText>(R.id.pace).text.toString().trim().toDoubleOrNull() ?: prefs.pace).coerceIn(0.3, 5.0)
            changed()
            toast("Saved")
        }
        findViewById<Button>(R.id.btn_location).setOnClickListener { updateLocation() }
        findViewById<Button>(R.id.btn_send_today).setOnClickListener {
            if (needLocation()) return@setOnClickListener
            Notifier.today(this, prefs); toast("Sent. Check your band.")
        }
        findViewById<Button>(R.id.btn_sabah).setOnClickListener { sendAzkar("sabah") }
        findViewById<Button>(R.id.btn_masa).setOnClickListener { sendAzkar("masa") }
        findViewById<Button>(R.id.btn_bg_location).setOnClickListener { askBackgroundLocation() }
        findViewById<Button>(R.id.btn_battery).setOnClickListener { askBattery() }
        findViewById<Button>(R.id.btn_huawei).setOnClickListener {
            val i = packageManager.getLaunchIntentForPackage("com.huawei.health")
            if (i != null) startActivity(i) else toast("Huawei Health is not installed")
        }

        askPermissions()
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun askPermissions() {
        val want = mutableListOf<String>()
        if (!LocationHelper.hasPermission(this)) {
            want += Manifest.permission.ACCESS_COARSE_LOCATION
            want += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) want += Manifest.permission.POST_NOTIFICATIONS
        if (want.isNotEmpty()) requestPermissions(want.toTypedArray(), 1)
        else updateLocation()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (code == 1) {
            if (LocationHelper.hasPermission(this)) updateLocation()
            else toast("Location is needed to work out prayer times where you are.")
        }
    }

    private fun updateLocation() {
        if (!LocationHelper.hasPermission(this)) { askPermissions(); return }
        findViewById<TextView>(R.id.place).text = "Finding your location…"
        LocationHelper.requestFresh(this) { loc ->
            if (loc == null) {
                toast("Could not get a location. Turn on Location and try again.")
                refresh(); return@requestFresh
            }
            Thread {
                prefs.city = ""  // force a fresh city-name lookup
                LocationHelper.save(this, prefs, loc, lookupName = true)
                runOnUiThread { changed() }
            }.start()
        }
    }

    private fun changed() {
        AlarmReceiver.scheduleNext(this)
        refresh()
    }

    private fun refresh() {
        val place = findViewById<TextView>(R.id.place)
        val times = findViewById<TextView>(R.id.times)
        val next = findViewById<TextView>(R.id.next)
        val status = findViewById<TextView>(R.id.status)
        if (!prefs.hasLocation) {
            place.text = "No location yet. Tap \"Update my location\"."
            times.text = ""; next.text = ""; status.text = ""
            return
        }
        val now = ZonedDateTime.now()
        place.text = "📍 ${prefs.city.ifEmpty { "Unknown place" }}  (%.4f, %.4f)\n%s · %s".format(
            prefs.lat, prefs.lng, prefs.method.name, now.zone.id)
        times.text = Notifier.todayText(this, prefs, now)
        val np = Schedule.nextPrayer(prefs, now)
        next.text = np?.let { (i, t) ->
            "التالية: ${PRAYER_NAMES[i]} ${Schedule.fmt(this, t)} · بعد ${Schedule.countdown(now, t)}"
        } ?: ""
        val ev = Schedule.nextEvent(this, prefs, now)
        status.text = ev?.let {
            val what = when (it.type) {
                EventType.PRAYER -> "prayer alert: ${PRAYER_NAMES[it.index]}"
                EventType.REMIND -> "reminder before ${PRAYER_NAMES[it.index]}"
                EventType.AZKAR -> (if (it.session == "sabah") "morning" else "evening") + " azkar, message ${it.index + 1}"
            }
            "Next message to your band: $what at ${Schedule.fmt(this, it.at)}"
        } ?: "All band alerts are off."
    }

    private fun sendAzkar(session: String) {
        if (needLocation()) return
        prefs.nowSession = session
        prefs.nowStart = System.currentTimeMillis() + 3000
        changed()
        toast("Message 1 comes in a few seconds, then the rest one by one.")
    }

    private fun needLocation(): Boolean {
        if (prefs.hasLocation) return false
        toast("Set your location first."); return true
    }

    private fun askBackgroundLocation() {
        if (!LocationHelper.hasPermission(this)) { askPermissions(); return }
        if (Build.VERSION.SDK_INT >= 29 &&
            checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            toast("Choose \"Allow all the time\"")
            requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
        } else toast("Already allowed")
    }

    private fun askBattery() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) { toast("Already unrestricted"); return }
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun num(id: Int, fallback: Int, min: Int, max: Int) =
        (findViewById<EditText>(id).text.toString().trim().toIntOrNull() ?: fallback).coerceIn(min, max)

    private fun bindSwitch(id: Int, value: Boolean, set: (Boolean) -> Unit) {
        val sw = findViewById<Switch>(id)
        sw.isChecked = value
        sw.setOnCheckedChangeListener { _, on -> set(on); changed() }
    }

    private fun onSelect(f: (Int) -> Unit) = object : AdapterView.OnItemSelectedListener {
        var first = true
        override fun onItemSelected(p: AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
            if (first) { first = false; return }  // ignore the initial callback
            f(pos)
        }
        override fun onNothingSelected(p: AdapterView<*>?) {}
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
