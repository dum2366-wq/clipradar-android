package com.clipradar.app.data

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToInt

@Serializable
enum class TextCase(val label: String) {
    NORMAL("Normal"),
    UPPERCASE("HURUF BESAR"),
    LOWERCASE("huruf kecil"),
    TITLE_CASE("Title Case")
}

@Serializable
enum class SubtitleLayoutMode(val label: String) {
    HORIZONTAL("Mendatar"),
    STACKED_PER_WORD("Tumpuk Kata"),
    VERTICAL_CHARS("Vertikal Huruf")
}

@Serializable
enum class SubtitleAlignment(val label: String) {
    LEFT("Kiri"),
    CENTER("Tengah"),
    RIGHT("Kanan")
}

@Serializable
enum class SubtitleFont(
    val label: String,
    val assetFileName: String,
    val assFontName: String
) {
    DEJAVU_SANS_BOLD("DejaVu Sans Bold", "DejaVuSans-Bold.ttf", "DejaVu Sans"),
    LIBERATION_SANS_BOLD("Liberation Sans Bold", "LiberationSans-Bold.ttf", "Liberation Sans"),
    FREE_SANS_BOLD("FreeSans Bold", "FreeSansBold.ttf", "FreeSans")
}

enum class PositionPreset(
    val label: String,
    val xPercent: Float,
    val yPercent: Float
) {
    TOP("Atas", 0.50f, 0.16f),
    CENTER("Tengah", 0.50f, 0.50f),
    BOTTOM_SAFE("Bawah Aman", 0.50f, 0.74f),
    BOTTOM("Bawah", 0.50f, 0.85f)
}

@Serializable
data class SubtitleStyle(
    // 1. Ukuran & Tampilan Huruf (berbasis PlayResX=1080, PlayResY=1920)
    val fontSize: Int = 64,
    val textCase: TextCase = TextCase.UPPERCASE,
    val isBold: Boolean = true,
    val letterSpacing: Int = 0,
    val fontFamily: SubtitleFont = SubtitleFont.DEJAVU_SANS_BOLD,

    // Warna & Kontras (Android ARGB Int)
    val primaryColor: Int = 0xFFFFFFFF.toInt(),
    val highlightColor: Int = 0xFFFFD600.toInt(),
    val outlineColor: Int = 0xFF000000.toInt(),
    val outlineWidth: Int = 4,
    val shadowDepth: Int = 2,
    val backgroundBoxEnabled: Boolean = false,
    val boxOpacity: Int = 60,

    // 2. Posisi Bebas
    val posXPercent: Float = 0.50f,
    val posYPercent: Float = 0.74f,

    // 3. Susunan / Arah Teks
    val layoutMode: SubtitleLayoutMode = SubtitleLayoutMode.HORIZONTAL,
    val maxWordsPerLine: Int = 4,
    val maxLines: Int = 2,
    val marginHorizontal: Int = 80,
    val alignment: SubtitleAlignment = SubtitleAlignment.CENTER,
    val popInEnabled: Boolean = true
) {
    fun clamped(): SubtitleStyle = copy(
        fontSize = fontSize.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
        letterSpacing = letterSpacing.coerceIn(0, 12),
        outlineWidth = outlineWidth.coerceIn(0, 12),
        shadowDepth = shadowDepth.coerceIn(0, 8),
        boxOpacity = boxOpacity.coerceIn(0, 100),
        posXPercent = posXPercent.coerceIn(MIN_POS_X, MAX_POS_X),
        posYPercent = posYPercent.coerceIn(MIN_POS_Y, MAX_POS_Y),
        maxWordsPerLine = maxWordsPerLine.coerceIn(1, 6),
        maxLines = maxLines.coerceIn(1, 3),
        marginHorizontal = marginHorizontal.coerceIn(40, 240)
    )

    fun assPosX(): Int = (posXPercent.coerceIn(MIN_POS_X, MAX_POS_X) * PLAY_RES_X).roundToInt()

    fun assPosY(): Int = (posYPercent.coerceIn(MIN_POS_Y, MAX_POS_Y) * PLAY_RES_Y).roundToInt()

    fun withPreset(preset: PositionPreset): SubtitleStyle =
        copy(posXPercent = preset.xPercent, posYPercent = preset.yPercent)

    fun applyTextCase(raw: String): String {
        val localeId = Locale("id", "ID")
        return when (textCase) {
            TextCase.NORMAL -> raw
            TextCase.UPPERCASE -> raw.uppercase(localeId)
            TextCase.LOWERCASE -> raw.lowercase(localeId)
            TextCase.TITLE_CASE -> Regex("\\S+").replace(raw.lowercase(localeId)) { match ->
                match.value.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(localeId) else ch.toString()
                }
            }
        }
    }

    companion object {
        const val PLAY_RES_X = 1080
        const val PLAY_RES_Y = 1920
        const val MIN_FONT_SIZE = 28
        const val MAX_FONT_SIZE = 130
        const val MIN_POS_X = 0.05f
        const val MAX_POS_X = 0.95f
        const val MIN_POS_Y = 0.08f
        const val MAX_POS_Y = 0.92f
    }
}
