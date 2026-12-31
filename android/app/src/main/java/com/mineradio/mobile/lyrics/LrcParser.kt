package com.mineradio.mobile.lyrics

import com.mineradio.mobile.model.LyricLine

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")

    fun parse(lrc: String, tlyric: String = ""): List<LyricLine> {
        val mainMap = parseSingle(lrc)
        val transMap = parseSingle(tlyric)
        return mainMap.entries
            .sortedBy { it.key }
            .map { (timeMs, text) ->
                val trans = transMap[timeMs]
                    ?: transMap.entries.firstOrNull { kotlin.math.abs(it.key - timeMs) <= 450 }?.value
                    ?: ""
                LyricLine(timeMs = timeMs, text = text, translation = trans)
            }
    }

    private fun parseSingle(raw: String): Map<Long, String> {
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<Long, String>()
        for (line in raw.lineSequence()) {
            val matches = lineRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val text = matches.last().groupValues[4].trim()
            if (text.isEmpty()) continue
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                result[min * 60_000L + sec * 1000L + ms] = text
            }
        }
        return result
    }

    fun activeLineAndProgress(lines: List<LyricLine>, positionMs: Long): Pair<Int, Float> {
        if (lines.isEmpty()) return -1 to 0f
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) idx = i else break
        }
        if (idx < 0) return -1 to 0f
        val start = lines[idx].timeMs
        val end = if (idx + 1 < lines.size) lines[idx + 1].timeMs else start + 5000L
        val span = (end - start).coerceAtLeast(300L)
        val progress = ((positionMs - start).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return idx to progress
    }
}
