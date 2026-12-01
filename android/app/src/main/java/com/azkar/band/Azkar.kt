package com.azkar.band

import android.content.Context
import org.json.JSONObject

/** Morning / evening azkar from assets/azkar.json (the same file the Telegram bot uses). */
object Azkar {
    fun timesAr(count: Int) = when {
        count == 1 -> "مرة واحدة"
        count == 2 -> "مرتان"
        count in 3..10 -> "$count مرات"
        else -> "$count مرة"
    }

    /** Each dhikr as one block of text, for "sabah" or "masa". */
    fun blocks(context: Context, session: String): List<String> {
        val json = context.assets.open("azkar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val items = JSONObject(json).getJSONArray("items")
        val out = mutableListOf<String>()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val only = it.optString("only", "")
            if (only.isNotEmpty() && only != session) continue
            val text = it.optString("text", "").ifEmpty { it.optString(session, "") }
            if (text.isEmpty()) continue
            val title = it.optString("title", "")
            val head = if (title.isNotEmpty()) "﴿ $title ﴾\n" else ""
            out += "${out.size + 1}. $head$text\n🔁 ${timesAr(it.optInt("count", 1))}"
        }
        return out
    }

    /** Joins blocks into messages of at most about [maxChars] characters each. */
    fun chunk(blocks: List<String>, maxChars: Int): List<String> {
        val sep = "\n\n"
        val out = mutableListOf<String>()
        var cur = ""
        for (b in blocks) {
            if (cur.isNotEmpty() && cur.length + sep.length + b.length > maxChars) {
                out += cur; cur = b
            } else {
                cur = if (cur.isEmpty()) b else cur + sep + b
            }
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }
}
