package com.clipradar.app

import com.clipradar.app.scoring.OfflineMomentAnalyzer
import com.clipradar.app.scoring.ViralScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMomentAnalyzerTest {

    @Test
    fun `parseRmsMetadata normalizes dB values and safely handles -inf and silent frames`() {
        val output = """
            frame:0    pts:0       pts_time:0
            lavfi.astats.Overall.RMS_level=-inf
            frame:1    pts:8000    pts_time:1
            lavfi.astats.Overall.RMS_level=-40.0
            frame:2    pts:16000   pts_time:2
            lavfi.astats.Overall.RMS_level=-20.0
            frame:3    pts:24000   pts_time:3
            lavfi.astats.Overall.RMS_level=nan
            frame:4    pts:32000   pts_time:4
            lavfi.astats.Overall.RMS_level=-10.0
        """.trimIndent()

        val curve = OfflineMomentAnalyzer.parseRmsMetadata(output)
        assertEquals(5, curve.size)
        assertTrue(curve.all { it.isFinite() && it in 0f..1f })
        assertEquals(0f, curve[0], 1e-4f) // -inf clamped to floor -> 0
        assertEquals(0f, curve[3], 1e-4f) // nan clamped to floor -> 0
        assertEquals(1f, curve[4], 1e-4f) // loudest (-10 dB) -> 1.0
    }

    @Test
    fun `parseRmsMetadata handles completely silent video without NaN`() {
        val silent = """
            lavfi.astats.Overall.RMS_level=-inf
            lavfi.astats.Overall.RMS_level=-inf
            lavfi.astats.Overall.RMS_level=-inf
        """.trimIndent()
        val curve = OfflineMomentAnalyzer.parseRmsMetadata(silent)
        assertEquals(listOf(0f, 0f, 0f), curve)
    }

    @Test
    fun `ViralScorer redistributes weights and generates candidates when heatmap and subtitles are empty`() {
        val weights = ViralScorer.redistributeWeights(
            hasHeatmap = false,
            hasSubtitles = false,
            hasAudioEnergy = true,
            hasSceneBoost = true
        )
        assertEquals(0f, weights.heatmap, 1e-4f)
        assertEquals(0f, weights.hookDensity, 1e-4f)
        assertEquals(1f, weights.audioEnergy + weights.sceneBoost, 1e-4f)

        // Create a 120-second audio curve with a clear spike around 60..80s
        val audioCurve = List(120) { sec ->
            when (sec) {
                in 60..80 -> 0.95f
                in 20..30 -> 0.65f
                else -> 0.12f
            }
        }
        val candidates = ViralScorer.scoreCandidates(
            durationMs = 120_000L,
            heatmapCurve = emptyList(),
            cues = emptyList(),
            audioEnergyCurve = audioCurve,
            sceneBoostCurve = emptyList(),
            windowSec = 20,
            maxCandidates = 6
        )

        assertTrue(candidates.isNotEmpty())
        val top = candidates.first()
        assertTrue("Top candidate should cover the 60..80s spike", top.startMs in 50_000L..70_000L)
        assertTrue(top.reason.contains("Lonjakan", ignoreCase = true) || top.reason.contains("Energi", ignoreCase = true))
    }
}
