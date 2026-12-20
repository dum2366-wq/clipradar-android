package com.clipradar.app

import com.clipradar.app.data.AvatarCornerPreset
import com.clipradar.app.data.FramingMode
import com.clipradar.app.data.TranscriptCue
import com.clipradar.app.data.VtuberAvatarConfig
import com.clipradar.app.media.ExportRenderer
import com.clipradar.app.scoring.ViralScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViralScorerTest {

    @Test
    fun `VOD longer than 2 hours with heatmap skips full audio scan`() {
        assertTrue(ViralScorer.shouldSkipFullAudioScan(durationSec = 7201L, hasHeatmap = true))
        assertTrue(ViralScorer.shouldSkipFullAudioScan(durationSec = 10800L, hasHeatmap = true))
        assertFalse(ViralScorer.shouldSkipFullAudioScan(durationSec = 7200L, hasHeatmap = true))
        assertFalse(ViralScorer.shouldSkipFullAudioScan(durationSec = 10800L, hasHeatmap = false))
    }

    @Test
    fun `selectHeatmapCandidateWindows picks peaks from long VOD heatmap`() {
        val heatmap = MutableList(300) { 0.05f }
        for (i in 120..150) heatmap[i] = 0.95f
        for (i in 240..260) heatmap[i] = 0.80f

        val windows = ViralScorer.selectHeatmapCandidateWindows(heatmap, windowSec = 30, maxWindows = 2)
        assertEquals(2, windows.size)
        assertTrue(windows.any { (start, end) -> start <= 130_000L && end >= 140_000L })
    }

    @Test
    fun `buildDownloadSectionArgs adds safe plus-minus 5s buffer`() {
        val arg = ViralScorer.buildDownloadSectionArgs(
            startMs = 60_000L,
            endMs = 90_000L,
            totalDurationMs = 7_500_000L
        )
        assertEquals("--download-sections \"*55-95\"", arg)

        val clampedStart = ViralScorer.buildDownloadSectionArgs(
            startMs = 2_000L,
            endMs = 20_000L,
            totalDurationMs = 22_000L
        )
        assertEquals("--download-sections \"*0-22\"", clampedStart)
    }

    @Test
    fun `recognizes VTuber reaction keywords in ID, EN, JP romaji, kana, and tags`() {
        val neutralCues = listOf(
            TranscriptCue(0L, 10_000L, "hari ini kita jalan santai menuju desa berikutnya")
        )
        val vtuberCues = listOf(
            TranscriptCue(0L, 10_000L, "wkwk anjir tolong panik scuff yabai clip this what?! no way 草 やばい 待って [laughter] [music]")
        )
        val neutralScore = ViralScorer.computeHookDensityScore(neutralCues, 0L, 10_000L)
        val vtuberScore = ViralScorer.computeHookDensityScore(vtuberCues, 0L, 10_000L)
        assertTrue(
            "Expected VTuber reaction cue score ($vtuberScore) > neutral score ($neutralScore)",
            vtuberScore > neutralScore
        )
    }

    @Test
    fun `ExportRenderer builds VTUBER_GAMING split-screen command with avatar zoom`() {
        val cfg = VtuberAvatarConfig().withPreset(AvatarCornerPreset.BOTTOM_LEFT)
        val cmd = ExportRenderer.buildRenderCommand(
            inputArg = "/tmp/vod.mkv",
            outputPath = "/tmp/out.mp4",
            startMs = 10_000L,
            endMs = 40_000L,
            audioTrackIndex = 1,
            framingMode = FramingMode.VTUBER_GAMING,
            assSubtitlePath = null,
            fontsDirPath = null,
            isDraft = false,
            avatarConfig = cfg
        )
        assertTrue(cmd.contains("vstack=inputs=2"))
        assertTrue(cmd.contains("split[gp][av]"))
        assertTrue(cmd.contains("-map 0:a:1?"))
    }
}
