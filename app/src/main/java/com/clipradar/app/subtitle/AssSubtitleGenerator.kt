package com.clipradar.app.subtitle

import com.clipradar.app.data.SubtitleAlignment
import com.clipradar.app.data.SubtitleLayoutMode
import com.clipradar.app.data.SubtitleStyle
import com.clipradar.app.data.TranscriptCue
import com.clipradar.app.data.WordTiming
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Generates Advanced SubStation Alpha (.ass) subtitle scripts using PlayResX=1080, PlayResY=1920
 * and WrapStyle: 2 so Compose WYSIWYG preview and FFmpeg libass output align consistently.
 */
object AssSubtitleGenerator {

    const val PLAY_RES_X = SubtitleStyle.PLAY_RES_X
    const val PLAY_RES_Y = SubtitleStyle.PLAY_RES_Y

    /**
     * Converts Android ARGB color (`0xAARRGGBB`) into ASS color format **`&HAABBGGRR&`**.
     * Remember: in ASS, alpha `00` = fully opaque (solid), `FF` = fully transparent.
     *
     * @param argb Android ARGB integer.
     * @param alphaOverride Optional Android-style alpha (0 = transparent, 255 = opaque).
     */
    fun argbToAssColor(argb: Int, alphaOverride: Int? = null): String {
        val androidAlpha = (alphaOverride ?: ((argb ushr 24) and 0xFF)).coerceIn(0, 255)
        val assAlpha = 255 - androidAlpha // Invert: Android 255 (opaque) -> ASS 00 (opaque)
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return String.format(Locale.US, "&H%02X%02X%02X%02X&", assAlpha, b, g, r)
    }

    /**
     * Converts box opacity percentage (0% = invisible, 100% = solid) to Android alpha (0..255).
     */
    fun opacityPercentToAndroidAlpha(opacityPercent: Int): Int {
        return ((opacityPercent.coerceIn(0, 100) / 100f) * 255f).roundToInt().coerceIn(0, 255)
    }

    fun generateFromCues(
        cues: List<TranscriptCue>,
        style: SubtitleStyle,
        clipStartMs: Long = 0L,
        clipEndMs: Long = Long.MAX_VALUE
    ): String {
        val clippedCues = cues
            .filter { it.endMs > clipStartMs && it.startMs < clipEndMs }
            .map { cue ->
                TranscriptCue(
                    startMs = (cue.startMs - clipStartMs).coerceAtLeast(0L),
                    endMs = (cue.endMs - clipStartMs).coerceAtMost((clipEndMs - clipStartMs).coerceAtLeast(1L)),
                    text = cue.text
                )
            }
        val words = TranscriptParser.cuesToWordTimings(clippedCues)
        return generateFromWords(words, style)
    }

    fun generateFromWords(
        words: List<WordTiming>,
        rawStyle: SubtitleStyle
    ): String {
        val style = rawStyle.clamped()
        val boldFlag = if (style.isBold) -1 else 0
        val primaryAss = argbToAssColor(style.primaryColor, alphaOverride = 255)
        val highlightAss = argbToAssColor(style.highlightColor, alphaOverride = 255)

        val borderStyle = if (style.backgroundBoxEnabled) 3 else 1
        val outlineOrBoxColor = if (style.backgroundBoxEnabled) {
            val boxAndroidAlpha = opacityPercentToAndroidAlpha(style.boxOpacity)
            argbToAssColor(style.outlineColor, alphaOverride = boxAndroidAlpha)
        } else {
            argbToAssColor(style.outlineColor, alphaOverride = 255)
        }
        val backAss = argbToAssColor(0xFF000000.toInt(), alphaOverride = 160)
        val assAlignment = when (style.alignment) {
            SubtitleAlignment.LEFT -> 4
            SubtitleAlignment.CENTER -> 5
            SubtitleAlignment.RIGHT -> 6
        }
        val posX = style.assPosX()
        val posY = style.assPosY()
        val popInTag = if (style.popInEnabled) """\fscx85\fscy85\t(0,80,\fscx100\fscy100)""" else ""
        val spacingTag = if (style.letterSpacing > 0) """\fsp${style.letterSpacing}""" else ""
        val effectiveOutline = if (style.backgroundBoxEnabled) style.outlineWidth.coerceAtLeast(6) else style.outlineWidth
        val shadow = if (style.backgroundBoxEnabled) 0 else style.shadowDepth

        val sb = StringBuilder()
        sb.appendLine("[Script Info]")
        sb.appendLine("Title: ClipRadar Subtitle")
        sb.appendLine("ScriptType: v4.00+")
        sb.appendLine("WrapStyle: 2")
        sb.appendLine("ScaledBorderAndShadow: yes")
        sb.appendLine("PlayResX: $PLAY_RES_X")
        sb.appendLine("PlayResY: $PLAY_RES_Y")
        sb.appendLine()
        sb.appendLine("[V4+ Styles]")
        sb.appendLine("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding")
        sb.appendLine(
            "Style: Default,${style.fontFamily.assFontName},${style.fontSize},$primaryAss,$highlightAss,$outlineOrBoxColor,$backAss," +
                "$boldFlag,0,0,0,100,100,${style.letterSpacing},0,$borderStyle,$effectiveOutline,$shadow," +
                "$assAlignment,${style.marginHorizontal},${style.marginHorizontal},40,1"
        )
        sb.appendLine()
        sb.appendLine("[Events]")
        sb.appendLine("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text")

        if (words.isEmpty()) return sb.toString()

        val chunks = chunkWordsForLayout(words, style)
        for (chunk in chunks) {
            if (chunk.isEmpty()) continue
            val posPrefix = """{\an5\pos($posX,$posY)$spacingTag$popInTag}"""
            chunk.forEachIndexed { activeIdx, activeWord ->
                val startStr = formatAssTime(activeWord.startMs)
                val endMs = if (activeIdx == chunk.lastIndex) {
                    activeWord.endMs
                } else {
                    maxOf(activeWord.endMs, chunk[activeIdx + 1].startMs)
                }
                val endStr = formatAssTime(endMs)
                val formattedBody = formatChunkText(
                    chunk = chunk,
                    activeIndex = activeIdx,
                    style = style,
                    primaryAss = primaryAss,
                    highlightAss = highlightAss
                )
                sb.appendLine("Dialogue: 0,$startStr,$endStr,Default,,0,0,0,,$posPrefix$formattedBody")
            }
        }
        return sb.toString()
    }

    internal fun chunkWordsForLayout(words: List<WordTiming>, style: SubtitleStyle): List<List<WordTiming>> {
        val maxWordsPerEvent = when (style.layoutMode) {
            SubtitleLayoutMode.HORIZONTAL -> (style.maxWordsPerLine * style.maxLines).coerceAtLeast(1)
            SubtitleLayoutMode.STACKED_PER_WORD -> style.maxLines.coerceIn(1, 3)
            SubtitleLayoutMode.VERTICAL_CHARS -> 1 // Keep vertical letters safe & readable per event
        }
        val chunks = mutableListOf<List<WordTiming>>()
        var current = mutableListOf<WordTiming>()
        for (w in words) {
            current.add(w)
            val endsSentence = w.word.lastOrNull() in setOf('.', '!', '?')
            if (current.size >= maxWordsPerEvent || (endsSentence && current.size >= 1 && style.layoutMode != SubtitleLayoutMode.VERTICAL_CHARS)) {
                chunks.add(current)
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) chunks.add(current)
        return chunks
    }

    internal fun formatChunkText(
        chunk: List<WordTiming>,
        activeIndex: Int,
        style: SubtitleStyle,
        primaryAss: String,
        highlightAss: String
    ): String {
        val casedWords = chunk.map { escapeAssText(style.applyTextCase(it.word)) }
        return when (style.layoutMode) {
            SubtitleLayoutMode.HORIZONTAL -> {
                val styledTokens = casedWords.mapIndexed { idx, token ->
                    if (idx == activeIndex) """{\c$highlightAss}$token{\c$primaryAss}""" else token
                }
                styledTokens.chunked(style.maxWordsPerLine.coerceAtLeast(1))
                    .take(style.maxLines.coerceAtLeast(1))
                    .joinToString("\\N") { line -> line.joinToString(" ") }
            }

            SubtitleLayoutMode.STACKED_PER_WORD -> {
                casedWords.take(style.maxLines.coerceIn(1, 3))
                    .mapIndexed { idx, token ->
                        if (idx == activeIndex) """{\c$highlightAss}$token{\c$primaryAss}""" else token
                    }
                    .joinToString("\\N")
            }

            SubtitleLayoutMode.VERTICAL_CHARS -> {
                val joined = casedWords.joinToString(" ").take(MAX_VERTICAL_CHARS_PER_EVENT)
                val vertical = joined.map { it.toString() }.joinToString("\\N")
                """{\c$highlightAss}$vertical{\c$primaryAss}"""
            }
        }
    }

    fun formatPreviewText(sampleText: String, style: SubtitleStyle): String {
        val cased = style.applyTextCase(sampleText.trim())
        val words = cased.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return ""
        return when (style.layoutMode) {
            SubtitleLayoutMode.HORIZONTAL -> {
                words.chunked(style.maxWordsPerLine.coerceAtLeast(1))
                    .take(style.maxLines.coerceAtLeast(1))
                    .joinToString("\n") { it.joinToString(" ") }
            }

            SubtitleLayoutMode.STACKED_PER_WORD -> {
                words.take(style.maxLines.coerceIn(1, 3)).joinToString("\n")
            }

            SubtitleLayoutMode.VERTICAL_CHARS -> {
                words.take(1).joinToString("")
                    .take(MAX_VERTICAL_CHARS_PER_EVENT)
                    .map { it.toString() }
                    .joinToString("\n")
            }
        }
    }

    private fun escapeAssText(text: String): String {
        return text.replace("{", "(").replace("}", ")")
    }

    fun formatAssTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val centis = (clamped % 1_000L) / 10L
        return String.format(Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centis)
    }

    private const val MAX_VERTICAL_CHARS_PER_EVENT = 10
}
