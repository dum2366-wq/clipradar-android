package com.clipradar.app

import com.clipradar.app.data.PositionPreset
import com.clipradar.app.data.SubtitleLayoutMode
import com.clipradar.app.data.SubtitleStyle
import com.clipradar.app.data.TextCase
import com.clipradar.app.data.WordTiming
import com.clipradar.app.subtitle.AssSubtitleGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssSubtitleGeneratorTest {

    @Test
    fun `argbToAssColor converts ARGB to AABBGGRR with inverted ASS alpha`() {
        // Solid red: ARGB = 0xFFFF0000 -> ASS alpha 00, BB=00, GG=00, RR=FF -> &H000000FF&
        assertEquals("&H000000FF&", AssSubtitleGenerator.argbToAssColor(0xFFFF0000.toInt()))

        // Fully transparent blue: ARGB = 0x000000FF -> ASS alpha FF, BB=FF, GG=00, RR=00 -> &HFFFF0000&
        assertEquals("&HFFFF0000&", AssSubtitleGenerator.argbToAssColor(0x000000FF))

        // Alpha override 0 (transparent) on yellow 0xFFFFD600 -> &HFF00D6FF&
        assertEquals("&HFF00D6FF&", AssSubtitleGenerator.argbToAssColor(0xFFFFD600.toInt(), alphaOverride = 0))

        // Alpha override 255 (solid) on green 0x0000FF00 -> &H0000FF00&
        assertEquals("&H0000FF00&", AssSubtitleGenerator.argbToAssColor(0x0000FF00, alphaOverride = 255))
    }

    @Test
    fun `textCase applies UPPERCASE, LOWERCASE, and Indonesian TITLE_CASE correctly`() {
        val sample = "momen viral di jakarta barat"

        val upper = SubtitleStyle(textCase = TextCase.UPPERCASE).applyTextCase(sample)
        assertEquals("MOMEN VIRAL DI JAKARTA BARAT", upper)

        val lower = SubtitleStyle(textCase = TextCase.LOWERCASE).applyTextCase("HALO DUNIA")
        assertEquals("halo dunia", lower)

        val title = SubtitleStyle(textCase = TextCase.TITLE_CASE).applyTextCase("mOMEN vIRAL dI jakarta")
        assertEquals("Momen Viral Di Jakarta", title)

        val normal = SubtitleStyle(textCase = TextCase.NORMAL).applyTextCase("Asli Banget")
        assertEquals("Asli Banget", normal)
    }

    @Test
    fun `generateFromWords emits PlayRes 1080x1920, WrapStyle 2, BorderStyle 3 box, and pos tag`() {
        val words = listOf(
            WordTiming("Halo", 0, 400),
            WordTiming("Dunia", 400, 800)
        )
        val style = SubtitleStyle(
            fontSize = 72,
            textCase = TextCase.UPPERCASE,
            backgroundBoxEnabled = true,
            boxOpacity = 100,
            posXPercent = 0.25f,
            posYPercent = 0.74f,
            layoutMode = SubtitleLayoutMode.HORIZONTAL,
            popInEnabled = true
        )
        val ass = AssSubtitleGenerator.generateFromWords(words, style)

        assertTrue(ass.contains("PlayResX: 1080"))
        assertTrue(ass.contains("PlayResY: 1920"))
        assertTrue(ass.contains("WrapStyle: 2"))
        // BorderStyle = 3 for background box
        assertTrue(ass.contains(",3,"))
        // x = round(0.25 * 1080) = 270, y = round(0.74 * 1920) = 1421
        assertTrue(ass.contains("""\an5\pos(270,1421)"""))
        assertTrue(ass.contains("""\fscx85\fscy85\t(0,80,\fscx100\fscy100)"""))
    }

    @Test
    fun `STACKED_PER_WORD stacks words vertically with backslash N`() {
        val words = listOf(
            WordTiming("Satu", 0, 300),
            WordTiming("Dua", 300, 600),
            WordTiming("Tiga", 600, 900)
        )
        val style = SubtitleStyle(
            textCase = TextCase.UPPERCASE,
            layoutMode = SubtitleLayoutMode.STACKED_PER_WORD,
            maxLines = 3
        ).withPreset(PositionPreset.TOP)

        val ass = AssSubtitleGenerator.generateFromWords(words, style)
        assertTrue(ass.contains("""\an5\pos(540,307)"""))
        assertTrue(ass.contains("SATU"))
        assertTrue(ass.contains("\\NDUA\\NTIGA"))
    }

    @Test
    fun `VERTICAL_CHARS stacks characters one per line`() {
        val words = listOf(WordTiming("HALO", 0, 500))
        val style = SubtitleStyle(
            textCase = TextCase.UPPERCASE,
            layoutMode = SubtitleLayoutMode.VERTICAL_CHARS,
            posXPercent = 0.50f,
            posYPercent = 0.50f
        )
        val ass = AssSubtitleGenerator.generateFromWords(words, style)
        assertTrue(ass.contains("""\an5\pos(540,960)"""))
        assertTrue(ass.contains("H\\NA\\NL\\NO"))
    }
}
