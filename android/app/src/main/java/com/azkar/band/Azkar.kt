package com.azkar.band

import android.content.Context
import org.json.JSONObject

/**
 * Morning / evening azkar from assets/azkar.json, as short band-sized messages
 * sent one by one in reading order (same logic as the iPhone script).
 */
object Azkar {
    data class Part(val text: String, val repeats: Int, val joinable: Boolean)
    data class Message(val title: String, val body: String, val offsetSec: Int)

    private var cache: org.json.JSONArray? = null

    fun timesAr(count: Int) = when {
        count == 1 -> "مرة واحدة"
        count == 2 -> "مرتان"
        count in 3..10 -> "$count مرات"
        else -> "$count مرة"
    }

    private fun items(context: Context): org.json.JSONArray = cache ?: run {
        val json = context.assets.open("azkar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        JSONObject(json).getJSONArray("items").also { cache = it }
    }

    /** Splits text into about-equal pieces of at most [maxChars], at word boundaries. */
    fun splitText(text: String, maxChars: Int): List<String> {
        val words = Regex("(?<=\\s)").split(text).filter { it.isNotEmpty() }
        val count = Math.ceil(text.length / maxOf(40, maxChars - 20).toDouble()).toInt().coerceAtLeast(1)
        val target = Math.ceil(text.length / count.toDouble()).toInt()
        val pieces = mutableListOf<String>()
        val cur = StringBuilder()
        for (w in words) {
            if (cur.isNotEmpty() && (cur.length + w.length > maxChars ||
                    (cur.length + w.length > target && pieces.size < count - 1))) {
                pieces += cur.toString().trim(); cur.clear()
            }
            cur.append(w)
        }
        if (cur.isNotBlank()) pieces += cur.toString().trim()
        return pieces
    }

    fun parts(context: Context, session: String, maxChars: Int): List<Part> {
        val arr = items(context)
        val blocks = mutableListOf<Part>()
        var num = 0
        for (i in 0 until arr.length()) {
            val it = arr.getJSONObject(i)
            val only = it.optString("only", "")
            if (only.isNotEmpty() && only != session) continue
            val text = it.optString("text", "").ifEmpty { it.optString(session, "") }
            if (text.isEmpty()) continue
            num++
            val count = it.optInt("count", 1)
            val title = it.optString("title", "")
            val head = "$num. " + if (title.isNotEmpty()) "$title\n" else ""
            val tail = "\n🔁 ${timesAr(count)}"
            val whole = head + text + tail
            if (whole.length <= maxChars) { blocks += Part(whole, count, true); continue }
            val pieces = splitText(text, maxChars - head.length - tail.length - 8)
            pieces.forEachIndexed { k, pc ->
                val last = k == pieces.size - 1
                blocks += Part("$head(${k + 1}/${pieces.size}) $pc" + if (last) tail else " …", if (last) count else 1, false)
            }
        }
        val out = mutableListOf<Part>()
        for (b in blocks) {
            val last = out.lastOrNull()
            if (last != null && last.joinable && b.joinable && last.text.length + 2 + b.text.length <= maxChars) {
                out[out.size - 1] = Part(last.text + "\n\n" + b.text, last.repeats + b.repeats, true)
            } else out += b
        }
        return out
    }

    /** Seconds to read a part before the next one (longer text, more repeats = more time). */
    private fun readSeconds(p: Part, pace: Double): Int =
        ((p.text.length * 0.3 + (p.repeats - 1) * 2) * pace).coerceIn(20.0, 300.0).toInt()

    fun messages(context: Context, session: String, maxChars: Int, pace: Double): List<Message> {
        val label = if (session == "sabah") "☀️ أذكار الصباح" else "🌇 أذكار المساء"
        val ps = parts(context, session, maxChars)
        var offset = 0
        return ps.mapIndexed { k, p ->
            val m = Message("$label ${k + 1}/${ps.size}",
                p.text + if (k == ps.size - 1) "\n✅ تقبل الله منا ومنكم 🤲" else "", offset)
            offset += readSeconds(p, pace)
            m
        }
    }
}
