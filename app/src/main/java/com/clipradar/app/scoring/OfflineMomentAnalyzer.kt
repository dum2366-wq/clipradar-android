package com.clipradar.app.scoring

import com.clipradar.app.data.ClipCandidate
import com.clipradar.app.data.TranscriptCue
import kotlin.math.ceil
import kotlin.math.max

/**
 * 100% local offline moment analyzer.
 * Parses FFmpeg `astats` / `ametadata=print` RMS_level output into a normalized 0..1 curve,
 * optionally parses `showinfo` scene-cut timestamps, and builds viral candidates via [ViralScorer].
 */
object OfflineMomentAnalyzer {

    private val RMS_REGEX = Regex("""lavfi\.astats\.Overall\.RMS_level=([^\s]+)""")
    private val PTS_TIME_REGEX = Regex("""pts_time:([0-9]+(?:\.[0-9]+)?)""")

    const val MIN_DB_FLOOR = -60.0f
    const val MAX_DB_CEIL = 0.0f

    /**
     * Parses raw text emitted by FFmpeg:
     * `-af "asetnsamples=8000,astats=metadata=1:reset=1,ametadata=print:key=lavfi.astats.Overall.RMS_level:file=<out>"`
     * Safely handles `-inf`, `inf`, `NaN`, and completely silent tracks.
     */
    fun parseRmsMetadata(output: String): List<Float> {
        val rawDbs = mutableListOf<Float>()
        for (line in output.lineSequence()) {
            val match = RMS_REGEX.find(line) ?: continue
            val token = match.groupValues[1].trim().lowercase()
            val db = when {
                token == "-inf" || token == "-infinity" -> MIN_DB_FLOOR
                token == "inf" || token == "infinity" -> MAX_DB_CEIL
                token == "nan" -> MIN_DB_FLOOR
                else -> token.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(MIN_DB_FLOOR, MAX_DB_CEIL)
                    ?: MIN_DB_FLOOR
            }
            rawDbs.add(db)
        }
        return normalizeDbCurve(rawDbs)
    }

    /**
     * Normalizes a list of dB values into `0.0..1.0`.
     * If all frames are silent (identical values), returns all zeros cleanly without NaN.
     */
    fun normalizeDbCurve(dbs: List<Float>): List<Float> {
        if (dbs.isEmpty()) return emptyList()
        val finite = dbs.map { if (it.isFinite()) it.coerceIn(MIN_DB_FLOOR, MAX_DB_CEIL) else MIN_DB_FLOOR }
        val minVal = finite.minOrNull() ?: MIN_DB_FLOOR
        val maxVal = finite.maxOrNull() ?: MAX_DB_CEIL
        val span = maxVal - minVal
        if (span <= 1e-4f) {
            return List(finite.size) { 0f }
        }
        return finite.map { ((it - minVal) / span).coerceIn(0f, 1f) }
    }

    /**
     * Parses FFmpeg `showinfo` log lines produced by:
     * `-an -vf "scale=160:-2,select='gt(scene,0.35)',showinfo"`
     * and returns a normalized per-second scene-cut density curve.
     */
    fun parseSceneShowInfo(logOutput: String, durationSec: Float): List<Float> {
        val timestamps = PTS_TIME_REGEX.findAll(logOutput)
            .mapNotNull { it.groupValues[1].toFloatOrNull() }
            .filter { it.isFinite() && it >= 0f }
            .toList()
        val totalSecs = max(ceil(durationSec).toInt(), (timestamps.maxOrNull()?.toInt() ?: 0) + 1)
        if (totalSecs <= 0) return emptyList()

        val counts = FloatArray(totalSecs)
        for (ts in timestamps) {
            val sec = ts.toInt().coerceIn(0, totalSecs - 1)
            counts[sec] += 1f
        }
        val maxCount = counts.maxOrNull() ?: 0f
        if (maxCount <= 0f) return List(totalSecs) { 0f }
        return counts.map { (it / maxCount).coerceIn(0f, 1f) }
    }

    /**
     * Builds the fast single-pass audio energy analysis FFmpeg arguments.
     */
    fun buildAudioEnergyCommand(inputArg: String, outputMetaFilePath: String, audioTrackIndex: Int = 0): String {
        val escapedOut = outputMetaFilePath.replace("'", "\\'")
        return "-y -i \"$inputArg\" -map 0:a:$audioTrackIndex? -vn -ac 1 -ar 8000 " +
            "-af \"asetnsamples=8000,astats=metadata=1:reset=1,ametadata=print:key=lavfi.astats.Overall.RMS_level:file='$escapedOut'\" " +
            "-f null -"
    }

    /**
     * Builds the optional downscaled scene-cut detection FFmpeg arguments (default OFF in UI).
     */
    fun buildSceneBoostCommand(inputArg: String): String {
        return "-i \"$inputArg\" -an -vf \"scale=160:-2,select='gt(scene,0.35)',showinfo\" -f null -"
    }

    /**
     * Builds the lightweight mono .m4a audio extraction command for optional Gemini AI scoring/transcription.
     */
    fun buildLightweightAudioExtractCommand(
        inputArg: String,
        outputM4aPath: String,
        audioTrackIndex: Int = 0
    ): String {
        return "-y -i \"$inputArg\" -map 0:a:$audioTrackIndex? -vn -ac 1 -ar 16000 -c:a aac -b:a 32k \"$outputM4aPath\""
    }

    fun analyzeToCandidates(
        durationMs: Long,
        audioEnergyCurve: List<Float>,
        sceneBoostCurve: List<Float> = emptyList(),
        cues: List<TranscriptCue> = emptyList(),
        windowSec: Int = 30,
        maxCandidates: Int = 8
    ): List<ClipCandidate> {
        return ViralScorer.scoreCandidates(
            durationMs = durationMs,
            heatmapCurve = emptyList(),
            cues = cues,
            audioEnergyCurve = audioEnergyCurve,
            sceneBoostCurve = sceneBoostCurve,
            windowSec = windowSec,
            maxCandidates = maxCandidates
        )
    }
}
