package com.clipradar.app.subtitle

import com.clipradar.app.data.TranscriptCue
import com.clipradar.app.data.WordTiming
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.max

/**
 * Pure Kotlin parser for .srt, .vtt, .json3 (YouTube), and .ass / .ssa subtitle files.
 */
object TranscriptParser {

    private val OVERRIDE_TAG_REGEX = Regex("""\{[^}]*\}""")
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val SRT_VTT_TIME_REGEX =
        Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")
    private val VTT_SHORT_TIME_REGEX =
        Regex("""(\d{2}):(\d{2})\.(\d{1,3})\s*-->\s*(\d{2}):(\d{2})\.(\d{1,3})""")

    fun parseAuto(content: String, extensionHint: String = ""): List<TranscriptCue> {
        val ext = extensionHint.lowercase().trimStart('.')
        val trimmed = content.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return when {
            ext in setOf("ass", "ssa") || trimmed.contains("[Events]", ignoreCase = true) ||
                trimmed.lineSequence().any { it.trimStart().startsWith("Dialogue:", ignoreCase = true) } ->
                parseAss(trimmed)

            ext == "json3" || trimmed.startsWith("{") ->
                parseJson3(trimmed)

            ext == "vtt" || trimmed.startsWith("WEBVTT", ignoreCase = true) ->
                parseVtt(trimmed)

            else ->
                parseSrt(trimmed)
        }
    }

    fun parseSrt(content: String): List<TranscriptCue> = parseCueBlocks(content)

    fun parseVtt(content: String): List<TranscriptCue> {
        val cleaned = content.replace(Regex("""(?s)^WEBVTT.*?\n\n"""), "")
        return parseCueBlocks(cleaned)
    }

    private fun parseCueBlocks(content: String): List<TranscriptCue> {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val lines = normalized.lines()
        val cues = mutableListOf<TranscriptCue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            val times = parseArrowTimeLine(line)
            if (times != null) {
                val (startMs, endMs) = times
                i++
                val textLines = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank()) {
                    textLines.add(lines[i].trim())
                    i++
                }
                val text = cleanText(textLines.joinToString(" "))
                if (text.isNotEmpty() && endMs > startMs) {
                    cues.add(TranscriptCue(startMs, endMs, text))
                }
            } else {
                i++
            }
        }
        return cues.sortedBy { it.startMs }
    }

    /**
     * Parses ASS/SSA `Dialogue:` lines respecting the `Format:` column layout when present.
     * Strips `{...}` override tags (e.g., `{\fad(100,100)}`, `{\pos(x,y)}`) and converts `\N`/`\n` to spaces.
     */
    fun parseAss(content: String): List<TranscriptCue> {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val cues = mutableListOf<TranscriptCue>()

        var startCol = 1
        var endCol = 2
        var textCol = 9
        var inEvents = false
        var sawEventsHeader = false

        for (rawLine in normalized.lines()) {
            val line = rawLine.trim()
            if (line.equals("[Events]", ignoreCase = true)) {
                inEvents = true
                sawEventsHeader = true
                continue
            }
            if (line.startsWith("[") && line.endsWith("]") && sawEventsHeader) {
                inEvents = false
                continue
            }
            if (sawEventsHeader && !inEvents) continue

            if (line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(":").split(",").map { it.trim().lowercase() }
                val sIdx = cols.indexOf("start")
                val eIdx = cols.indexOf("end")
                val tIdx = cols.indexOf("text")
                if (sIdx >= 0) startCol = sIdx
                if (eIdx >= 0) endCol = eIdx
                if (tIdx >= 0) textCol = tIdx
                continue
            }

            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue

            val payload = line.substringAfter(":").trimStart()
            val expectedParts = max(textCol + 1, 10)
            val fields = payload.split(",", limit = expectedParts)
            if (fields.size <= maxOf(startCol, endCol, textCol)) continue

            val startMs = parseAssTimestamp(fields[startCol].trim()) ?: continue
            val endMs = parseAssTimestamp(fields[endCol].trim()) ?: continue
            val rawText = fields[textCol]
            val cleaned = cleanAssText(rawText)

            if (cleaned.isNotEmpty() && endMs > startMs) {
                cues.add(TranscriptCue(startMs, endMs, cleaned))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun cleanAssText(raw: String): String {
        val withoutTags = raw.replace(OVERRIDE_TAG_REGEX, "")
        val withSpaces = withoutTags
            .replace("\\N", " ")
            .replace("\\n", " ")
            .replace("\\h", " ")
        return withSpaces.replace(MULTI_SPACE_REGEX, " ").trim()
    }

    private fun cleanText(raw: String): String {
        return raw
            .replace(OVERRIDE_TAG_REGEX, "")
            .replace(HTML_TAG_REGEX, "")
            .replace("\\N", " ")
            .replace("\\n", " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun parseAssTimestamp(ts: String): Long? {
        // Format: H:MM:SS.cc (centiseconds) or H:MM:SS.mmm
        val match = Regex("""^(\d+):(\d{2}):(\d{2})\.(\d{1,3})$""").matchEntire(ts) ?: return null
        val h = match.groupValues[1].toLongOrNull() ?: return null
        val m = match.groupValues[2].toLongOrNull() ?: return null
        val s = match.groupValues[3].toLongOrNull() ?: return null
        val fracStr = match.groupValues[4]
        val fracMs = when (fracStr.length) {
            1 -> fracStr.toLong() * 100
            2 -> fracStr.toLong() * 10
            else -> fracStr.take(3).toLong()
        }
        return h * 3_600_000L + m * 60_000L + s * 1_000L + fracMs
    }

    private fun parseArrowTimeLine(line: String): Pair<Long, Long>? {
        val longMatch = SRT_VTT_TIME_REGEX.find(line)
        if (longMatch != null) {
            val g = longMatch.groupValues
            val start = toMillis(g[1], g[2], g[3], g[4])
            val end = toMillis(g[5], g[6], g[7], g[8])
            return start to end
        }
        val shortMatch = VTT_SHORT_TIME_REGEX.find(line)
        if (shortMatch != null) {
            val g = shortMatch.groupValues
            val start = toMillis("0", g[1], g[2], g[3])
            val end = toMillis("0", g[4], g[5], g[6])
            return start to end
        }
        return null
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long {
        val msVal = ms.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return (h.toLongOrNull() ?: 0L) * 3_600_000L +
            (m.toLongOrNull() ?: 0L) * 60_000L +
            (s.toLongOrNull() ?: 0L) * 1_000L +
            msVal
    }

    fun parseJson3(content: String): List<TranscriptCue> {
        return runCatching {
            val root = Json.parseToJsonElement(content).jsonObject
            val events = root["events"]?.jsonArray ?: return emptyList()
            val cues = mutableListOf<TranscriptCue>()
            for (el in events) {
                val obj = el.jsonObject
                val startMs = obj["tStartMs"]?.jsonPrimitive?.longOrNull ?: continue
                val durMs = obj["dDurationMs"]?.jsonPrimitive?.longOrNull ?: 0L
                val segs = obj["segs"]?.jsonArray ?: continue
                val text = segs.joinToString("") { seg ->
                    seg.jsonObject["utf8"]?.jsonPrimitive?.content ?: ""
                }
                val cleaned = cleanText(text)
                if (cleaned.isNotEmpty() && durMs > 0L) {
                    cues.add(TranscriptCue(startMs, startMs + durMs, cleaned))
                }
            }
            cues.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    fun cuesToWordTimings(cues: List<TranscriptCue>): List<WordTiming> {
        val words = mutableListOf<WordTiming>()
        for (cue in cues) {
            val tokens = cue.text.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) continue
            val totalChars = tokens.sumOf { it.length }.coerceAtLeast(1)
            val totalDur = (cue.endMs - cue.startMs).coerceAtLeast(tokens.size * 60L)
            var cursor = cue.startMs
            tokens.forEachIndexed { idx, token ->
                val wordDur = if (idx == tokens.lastIndex) {
                    (cue.endMs - cursor).coerceAtLeast(50L)
                } else {
                    (totalDur * token.length / totalChars).coerceAtLeast(50L)
                }
                val wordEnd = (cursor + wordDur).coerceAtLeast(cursor + 50L)
                words.add(WordTiming(token, cursor, wordEnd))
                cursor = wordEnd
            }
        }
        return words
    }
}
