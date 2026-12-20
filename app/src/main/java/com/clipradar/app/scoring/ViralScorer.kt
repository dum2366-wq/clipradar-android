package com.clipradar.app.scoring

import com.clipradar.app.data.ClipCandidate
import com.clipradar.app.data.TranscriptCue
import com.clipradar.app.data.ViralWeights
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Combines heatmap (YouTube), subtitle hook/density, audio energy (offline), and optional scene boost.
 * Automatically redistributes weights when heatmap and/or subtitles are unavailable.
 */
object ViralScorer {

    const val LONG_VOD_THRESHOLD_SEC = 7200L // 2 hours
    const val DOWNLOAD_SECTION_BUFFER_SEC = 5

    private val HOOK_KEYWORDS = setOf(
        "rahasia", "viral", "gila", "parah", "serius", "fakta", "ternyata", "jangan",
        "tips", "cara", "kenapa", "mengapa", "heboh", "kaget", "shock", "plot", "twist",
        "secret", "why", "never", "stop", "wow", "wait", "tunggu", "lihat", "dengar",
        // VTuber ID / EN / JP romaji
        "wkwk", "wkwkwk", "anjir", "tolong", "panik", "scuff", "yabai"
    )

    private val VTUBER_PHRASES_AND_TAGS = listOf(
        "clip this", "what?!", "no way",
        "草", "やばい", "待って",
        "[laughter]", "[music]"
    )

    /**
     * For long VODs (> 2 hours) where YouTube heatmap data is available,
     * skip full-stream audio energy scanning to save quota, time, and battery.
     */
    fun shouldSkipFullAudioScan(durationSec: Long, hasHeatmap: Boolean): Boolean {
        return durationSec > LONG_VOD_THRESHOLD_SEC && hasHeatmap
    }

    /**
     * Returns buffered `--download-sections` range (`*start-end`) with ±[bufferSec] seconds
     * around the target clip before precise FFmpegKit trimming.
     */
    fun buildDownloadSectionArgs(
        startMs: Long,
        endMs: Long,
        totalDurationMs: Long = Long.MAX_VALUE,
        bufferSec: Int = DOWNLOAD_SECTION_BUFFER_SEC
    ): String {
        val startSec = ((startMs / 1000L) - bufferSec).coerceAtLeast(0L)
        val rawEndSec = (ceil(endMs / 1000.0).toLong()) + bufferSec
        val maxEndSec = if (totalDurationMs == Long.MAX_VALUE) rawEndSec else (totalDurationMs / 1000L)
        val endSec = rawEndSec.coerceAtMost(maxEndSec.coerceAtLeast(startSec + 1L))
        return "--download-sections \"*$startSec-$endSec\""
    }

    /**
     * Picks top non-overlapping candidate windows directly from the heatmap curve
     * so long VODs (> 2h) only run FFmpeg audio scoring on these windows.
     */
    fun selectHeatmapCandidateWindows(
        heatmapCurve: List<Float>,
        windowSec: Int = 35,
        maxWindows: Int = 8
    ): List<Pair<Long, Long>> {
        if (heatmapCurve.isEmpty()) return emptyList()
        val effectiveWindow = min(windowSec.coerceAtLeast(5), heatmapCurve.size)
        val step = max(5, effectiveWindow / 3)
        val scored = mutableListOf<Triple<Long, Long, Float>>()
        var s = 0
        while (s + effectiveWindow <= heatmapCurve.size || s == 0) {
            val e = min(s + effectiveWindow, heatmapCurve.size)
            val peak = sliceMeanPeak(heatmapCurve, s, e)
            scored.add(Triple(s * 1000L, e * 1000L, peak))
            if (e >= heatmapCurve.size) break
            s += step
        }
        val selected = mutableListOf<Pair<Long, Long>>()
        for ((startMs, endMs, _) in scored.sortedByDescending { it.third }) {
            if (selected.size >= maxWindows) break
            val overlaps = selected.any { (exS, exE) ->
                min(exE, endMs) - max(exS, startMs) > 3000L
            }
            if (!overlaps) selected.add(startMs to endMs)
        }
        return selected.sortedBy { it.first }
    }

    fun redistributeWeights(
        base: ViralWeights = ViralWeights(),
        hasHeatmap: Boolean,
        hasSubtitles: Boolean,
        hasAudioEnergy: Boolean,
        hasSceneBoost: Boolean
    ): ViralWeights {
        val h = if (hasHeatmap) base.heatmap else 0f
        val d = if (hasSubtitles) base.hookDensity else 0f
        val a = if (hasAudioEnergy) base.audioEnergy else 0f
        val s = if (hasSceneBoost) base.sceneBoost else 0f
        val total = h + d + a + s
        if (total <= 0f) {
            return ViralWeights(heatmap = 0f, hookDensity = 0f, audioEnergy = 1f, sceneBoost = 0f)
        }
        return ViralWeights(
            heatmap = h / total,
            hookDensity = d / total,
            audioEnergy = a / total,
            sceneBoost = s / total
        )
    }

    /**
     * Produces up to [maxCandidates] non-overlapping clip candidates scored from available signals.
     */
    fun scoreCandidates(
        durationMs: Long,
        heatmapCurve: List<Float> = emptyList(),
        cues: List<TranscriptCue> = emptyList(),
        audioEnergyCurve: List<Float> = emptyList(),
        sceneBoostCurve: List<Float> = emptyList(),
        windowSec: Int = 30,
        maxCandidates: Int = 8,
        baseWeights: ViralWeights = ViralWeights()
    ): List<ClipCandidate> {
        val inferredSec = maxOf(
            (durationMs / 1000L).toInt(),
            audioEnergyCurve.size,
            sceneBoostCurve.size,
            heatmapCurve.size,
            cues.maxOfOrNull { ceil(it.endMs / 1000.0).toInt() } ?: 0
        )
        if (inferredSec <= 0) return emptyList()

        val effectiveWindow = min(windowSec.coerceAtLeast(5), inferredSec)
        val hasHeatmap = heatmapCurve.any { it > 0f }
        val hasSubtitles = cues.isNotEmpty()
        val hasAudio = audioEnergyCurve.any { it > 0f }
        val hasScene = sceneBoostCurve.any { it > 0f }

        val weights = redistributeWeights(
            base = baseWeights,
            hasHeatmap = hasHeatmap,
            hasSubtitles = hasSubtitles,
            hasAudioEnergy = hasAudio,
            hasSceneBoost = hasScene
        )

        val stepSec = max(5, effectiveWindow / 3)
        val rawCandidates = mutableListOf<ClipCandidate>()
        var startSec = 0
        while (startSec + effectiveWindow <= inferredSec || startSec == 0) {
            val endSec = min(startSec + effectiveWindow, inferredSec)
            val startMs = startSec * 1000L
            val endMs = endSec * 1000L

            val heatmapScore = if (hasHeatmap) sliceMeanPeak(heatmapCurve, startSec, endSec) else 0f
            val audioScore = if (hasAudio) sliceMeanPeak(audioEnergyCurve, startSec, endSec) else 0f
            val sceneScore = if (hasScene) sliceMeanPeak(sceneBoostCurve, startSec, endSec) else 0f
            val hookScore = if (hasSubtitles) computeHookDensityScore(cues, startMs, endMs) else 0f

            val totalScore = (
                heatmapScore * weights.heatmap +
                    hookScore * weights.hookDensity +
                    audioScore * weights.audioEnergy +
                    sceneScore * weights.sceneBoost
                ).coerceIn(0f, 1f)

            val reason = buildReason(
                hasHeatmap = hasHeatmap,
                hasSubtitles = hasSubtitles,
                hasAudio = hasAudio,
                hasScene = hasScene,
                heatmapScore = heatmapScore,
                audioScore = audioScore,
                sceneScore = sceneScore,
                hookScore = hookScore
            )

            val title = buildTitle(cues, startMs, endMs, rawCandidates.size + 1)
            rawCandidates.add(
                ClipCandidate(
                    startMs = startMs,
                    endMs = endMs,
                    score = totalScore,
                    title = title,
                    reason = reason,
                    audioPeak = audioScore,
                    sceneCutDensity = sceneScore,
                    heatmapPeak = heatmapScore,
                    hookHeadline = title.take(40)
                )
            )
            if (endSec >= inferredSec) break
            startSec += stepSec
        }

        // Greedy non-overlapping selection keeping top 5-10 highest scoring segments
        val selected = mutableListOf<ClipCandidate>()
        for (cand in rawCandidates.sortedByDescending { it.score }) {
            if (selected.size >= maxCandidates) break
            val overlaps = selected.any { existing ->
                min(existing.endMs, cand.endMs) - max(existing.startMs, cand.startMs) > 3000L
            }
            if (!overlaps) selected.add(cand)
        }
        return selected.sortedByDescending { it.score }
    }

    private fun sliceMeanPeak(curve: List<Float>, startSec: Int, endSec: Int): Float {
        if (curve.isEmpty()) return 0f
        val from = startSec.coerceIn(0, curve.lastIndex)
        val to = endSec.coerceIn(from + 1, curve.size)
        val slice = curve.subList(from, to)
        val mean = slice.average().toFloat()
        val peak = slice.maxOrNull() ?: 0f
        return (mean * 0.55f + peak * 0.45f).coerceIn(0f, 1f)
    }

    internal fun computeHookDensityScore(cues: List<TranscriptCue>, startMs: Long, endMs: Long): Float {
        val inWindow = cues.filter { it.endMs > startMs && it.startMs < endMs }
        if (inWindow.isEmpty()) return 0f
        val text = inWindow.joinToString(" ") { it.text }.lowercase()
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        val durationSec = ((endMs - startMs) / 1000f).coerceAtLeast(1f)
        val wps = words.size / durationSec
        val densityScore = (wps / 3.2f).coerceIn(0f, 1f)
        val tokenHits = words.count { it.trim(',', '.', '!', '?', '(', ')') in HOOK_KEYWORDS }
        val phraseHits = VTUBER_PHRASES_AND_TAGS.count { phrase -> text.contains(phrase) }
        val hookHits = tokenHits + phraseHits
        val questionOrExclaim = if (text.contains("?") || text.contains("!")) 0.2f else 0f
        val hookScore = (hookHits * 0.25f + questionOrExclaim).coerceIn(0f, 1f)
        return (densityScore * 0.55f + hookScore * 0.45f).coerceIn(0f, 1f)
    }

    private fun buildReason(
        hasHeatmap: Boolean,
        hasSubtitles: Boolean,
        hasAudio: Boolean,
        hasScene: Boolean,
        heatmapScore: Float,
        audioScore: Float,
        sceneScore: Float,
        hookScore: Float
    ): String {
        val reasons = mutableListOf<String>()
        if (hasHeatmap && heatmapScore >= 0.55f) reasons.add("Puncak heatmap YouTube")
        if (hasAudio && audioScore >= 0.55f) reasons.add("Lonjakan suara/reaksi tinggi")
        if (hasScene && sceneScore >= 0.45f) reasons.add("transisi cepat")
        if (hasSubtitles && hookScore >= 0.45f) reasons.add("reaksi VTuber / hook kuat")
        if (reasons.isEmpty()) {
            return if (!hasHeatmap && !hasSubtitles) {
                "Energi audio lokal terbaik"
            } else {
                "Momen potensial terdeteksi"
            }
        }
        return reasons.joinToString(" + ").replaceFirstChar { it.uppercase() }
    }

    private fun buildTitle(cues: List<TranscriptCue>, startMs: Long, endMs: Long, index: Int): String {
        val firstCue = cues.firstOrNull { it.endMs > startMs && it.startMs < endMs }
        return if (firstCue != null) {
            firstCue.text.split(Regex("\\s+")).take(6).joinToString(" ")
        } else {
            "Momen Viral #$index"
        }
    }
}
