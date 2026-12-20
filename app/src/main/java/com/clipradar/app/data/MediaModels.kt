package com.clipradar.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class VideoSourceMode(val label: String) {
    YOUTUBE("Link YouTube"),
    OFFLINE("Video Offline")
}

@Serializable
enum class OfflineSortOrder(val label: String) {
    NEWEST("Terbaru"),
    LARGEST("Terbesar"),
    SHORTEST("Terpendek")
}

@Serializable
enum class FramingMode(val label: String) {
    CENTER_CROP("Crop 9:16"),
    BLUR_FIT("Fit + Blur"),
    BLACK_PAD("Fit Hitam"),
    VTUBER_GAMING("VTuber Gaming"),
    VTUBER_ZATSUDAN("VTuber Zatsudan")
}

@Serializable
enum class AvatarCornerPreset(
    val label: String,
    val avatarX: Float,
    val avatarY: Float,
    val avatarZoom: Float
) {
    BOTTOM_RIGHT("Kanan Bawah", 0.80f, 0.78f, 1.8f),
    BOTTOM_LEFT("Kiri Bawah", 0.20f, 0.78f, 1.8f),
    BOTTOM_CENTER("Tengah Bawah", 0.50f, 0.78f, 1.6f)
}

/**
 * Persisted per-VOD Live2D/3D avatar crop configuration for `vtuber_gaming` mode
 * (no ML Kit face detection).
 */
@Serializable
data class VtuberAvatarConfig(
    val avatarX: Float = AvatarCornerPreset.BOTTOM_RIGHT.avatarX,
    val avatarY: Float = AvatarCornerPreset.BOTTOM_RIGHT.avatarY,
    val avatarZoom: Float = AvatarCornerPreset.BOTTOM_RIGHT.avatarZoom
) {
    fun clamped(): VtuberAvatarConfig = copy(
        avatarX = avatarX.coerceIn(0.05f, 0.95f),
        avatarY = avatarY.coerceIn(0.05f, 0.95f),
        avatarZoom = avatarZoom.coerceIn(1.0f, 3.0f)
    )

    fun withPreset(preset: AvatarCornerPreset): VtuberAvatarConfig = copy(
        avatarX = preset.avatarX,
        avatarY = preset.avatarY,
        avatarZoom = preset.avatarZoom
    )
}

@Serializable
data class SpeakerTag(
    val name: String,
    val colorArgb: Int
) {
    val bracketLabel: String get() = "[$name]"
}

@Serializable
data class OfflineVideoItem(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val lastModifiedMs: Long = 0L,
    val mimeType: String = "video/mp4"
) {
    val sizeMb: Double get() = sizeBytes / (1024.0 * 1024.0)
    val isLargeFile: Boolean get() = sizeBytes > LARGE_FILE_THRESHOLD_BYTES
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}x${height}" else "—"

    companion object {
        const val LARGE_FILE_THRESHOLD_BYTES = 500L * 1024L * 1024L
    }
}

@Serializable
data class AudioTrackInfo(
    val streamIndex: Int,
    val audioRelativeIndex: Int,
    val codecName: String,
    val language: String,
    val title: String,
    val channels: Int
) {
    val displayLabel: String
        get() {
            val parts = mutableListOf<String>()
            parts.add("Track #${audioRelativeIndex + 1}")
            if (language.isNotBlank()) parts.add(language.uppercase())
            if (title.isNotBlank()) parts.add(title)
            parts.add("$codecName ${channels}ch")
            return parts.joinToString(" • ")
        }
}

@Serializable
data class SubtitleTrackInfo(
    val streamIndex: Int,
    val subtitleRelativeIndex: Int,
    val codecName: String,
    val language: String,
    val title: String
) {
    val isTextSubtitle: Boolean
        get() = codecName.lowercase() in setOf("subrip", "srt", "ass", "ssa", "webvtt", "mov_text")

    val displayLabel: String
        get() {
            val parts = mutableListOf<String>()
            parts.add("Sub #${subtitleRelativeIndex + 1}")
            if (language.isNotBlank()) parts.add(language.uppercase())
            if (title.isNotBlank()) parts.add(title)
            parts.add(codecName.uppercase())
            return parts.joinToString(" • ")
        }
}

@Serializable
data class OfflineMediaProbeResult(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val audioTracks: List<AudioTrackInfo> = emptyList(),
    val subtitleTracks: List<SubtitleTrackInfo> = emptyList()
)

@Serializable
data class TranscriptCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@Serializable
data class WordTiming(
    val word: String,
    val startMs: Long,
    val endMs: Long
)

@Serializable
data class ClipCandidate(
    val startMs: Long,
    val endMs: Long,
    val score: Float,
    val title: String,
    val reason: String,
    val audioPeak: Float = 0f,
    val sceneCutDensity: Float = 0f,
    val heatmapPeak: Float = 0f,
    val hookHeadline: String = ""
)

@Serializable
data class ViralWeights(
    val heatmap: Float = 0.40f,
    val hookDensity: Float = 0.30f,
    val audioEnergy: Float = 0.20f,
    val sceneBoost: Float = 0.10f
)
