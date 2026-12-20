package com.clipradar.app

import com.clipradar.app.subtitle.TranscriptParser
import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptParserTest {

    @Test
    fun `parseAss strips override tags and converts backslash N to space`() {
        val ass = """
            [Script Info]
            Title: Sample

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.20,0:00:04.50,Default,,0,0,0,,{\fad(100,100)\pos(540,1200)}Halo dunia!\NIni baris kedua.
            Dialogue: 0,0:00:05.00,0:00:07.25,Default,,0,0,0,,{\c&H00D6FF&}Keren\nbanget, bro!
        """.trimIndent()

        val cues = TranscriptParser.parseAuto(ass, "ass")
        assertEquals(2, cues.size)
        assertEquals(1200L, cues[0].startMs)
        assertEquals(4500L, cues[0].endMs)
        assertEquals("Halo dunia! Ini baris kedua.", cues[0].text)

        assertEquals(5000L, cues[1].startMs)
        assertEquals(7250L, cues[1].endMs)
        assertEquals("Keren banget, bro!", cues[1].text)
    }

    @Test
    fun `parseSrt parses standard SRT blocks cleanly`() {
        val srt = """
            1
            00:00:02,000 --> 00:00:05,500
            Selamat datang di ClipRadar

            2
            00:00:06,100 --> 00:00:08,000
            Ini tes subtitle lokal
        """.trimIndent()

        val cues = TranscriptParser.parseAuto(srt, "srt")
        assertEquals(2, cues.size)
        assertEquals(2000L, cues[0].startMs)
        assertEquals("Selamat datang di ClipRadar", cues[0].text)
    }

    @Test
    fun `parseVtt parses WEBVTT content cleanly`() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:03.500
            <i>Teks miring</i> VTT
        """.trimIndent()

        val cues = TranscriptParser.parseAuto(vtt, "vtt")
        assertEquals(1, cues.size)
        assertEquals("Teks miring VTT", cues[0].text)
    }
}
