package com.unshoo.pixelmusic.data.repository

import org.json.JSONObject
import java.util.Locale

internal object ZarzLyrics {
    const val NAME = "Mornye (Zarz-LRC)"

    private fun time(ms: Long) = String.format(Locale.ROOT, "%02d:%02d.%03d",
        ms / 60000, ms / 1000 % 60, ms % 1000)

    fun parse(payload: JSONObject): String? {
        if (payload.has("error") && !payload.isNull("error")) return null
        val type = payload.optString("type").lowercase()
        if (type !in setOf("syllable", "line", "unsynced")) return null
        if (type == "unsynced" && !payload.isNull("plain")) {
            payload.optString("plain").trim().takeIf { it.isNotBlank() }?.let { return it }
        }
        val lines = payload.optJSONArray("content") ?: return null
        return buildList {
            for (i in 0 until lines.length()) {
                val line = lines.optJSONObject(i) ?: continue
                val parts = line.optJSONArray("text") ?: continue
                val start = line.optLong("timestamp", -1)
                if (type != "unsynced" && start < 0) continue
                val content = buildString {
                    for (j in 0 until parts.length()) {
                        val part = parts.optJSONObject(j) ?: continue
                        if (part.isNull("text")) continue
                        val text = part.optString("text")
                        if (text.isBlank()) continue
                        val at = part.optLong("timestamp", -1)
                        if (type == "syllable" && at >= 0) append("<" + time(at) + ">")
                        append(text)
                        if (!part.optBoolean("part")) append(' ')
                    }
                }.trim()
                if (content.isNotEmpty()) add(if (type == "unsynced") content else "[" + time(start) + "]" + content)
            }
        }.joinToString("\n").ifBlank { null }
    }
}
