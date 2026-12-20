package com.clipradar.app.media

import com.clipradar.app.data.FramingMode
import com.clipradar.app.data.VtuberAvatarConfig

/**
 * Builds FFmpegKit render commands for Draft (540x960) and Final (1080x1920) vertical exports.
 * Preserves offline `audioTrackIndex` via `-map 0:a:<idx>?` and supports VTuber split-screen presets.
 */
object ExportRenderer {

    fun buildRenderCommand(
        inputArg: String,
        outputPath: String,
        startMs: Long,
        endMs: Long,
        audioTrackIndex: Int,
        framingMode: FramingMode,
        assSubtitlePath: String?,
        fontsDirPath: String?,
        isDraft: Boolean,
        avatarConfig: VtuberAvatarConfig = VtuberAvatarConfig()
    ): String {
        val width = if (isDraft) 540 else 1080
        val height = if (isDraft) 960 else 1920
        val startSec = (startMs / 1000.0).coerceAtLeast(0.0)
        val durSec = ((endMs - startMs) / 1000.0).coerceAtLeast(0.5)
        val cfg = avatarConfig.clamped()

        val baseFilter = when (framingMode) {
            FramingMode.CENTER_CROP,
            FramingMode.VTUBER_ZATSUDAN ->
                "scale=$width:$height:force_original_aspect_ratio=increase,crop=$width:$height"
            FramingMode.BLACK_PAD ->
                "scale=$width:$height:force_original_aspect_ratio=decrease,pad=$width:$height:(ow-iw)/2:(oh-ih)/2:black"
            FramingMode.BLUR_FIT ->
                "split[bg][fg];[bg]scale=$width:$height:force_original_aspect_ratio=increase,crop=$width:$height,boxblur=16:2[bgb];[fg]scale=$width:$height:force_original_aspect_ratio=decrease[fgs];[bgb][fgs]overlay=(W-w)/2:(H-h)/2"
            FramingMode.VTUBER_GAMING -> {
                val topH = (height * 0.52f).toInt() and 0x7FFE
                val botH = (height - topH) and 0x7FFE
                val cropFrac = (1.0f / cfg.avatarZoom).coerceIn(0.25f, 1.0f)
                val cropWExpr = "iw*${"%.3f".format(cropFrac)}"
                val cropHExpr = "ih*${"%.3f".format(cropFrac)}"
                val xCenterExpr = "iw*${"%.3f".format(cfg.avatarX)}-(ow/2)"
                val yCenterExpr = "ih*${"%.3f".format(cfg.avatarY)}-(oh/2)"
                val cropX = "max(0,min(iw-ow,$xCenterExpr))"
                val cropY = "max(0,min(ih-oh,$yCenterExpr))"
                "split[gp][av];" +
                    "[gp]scale=$width:$topH:force_original_aspect_ratio=increase,crop=$width:$topH[top];" +
                    "[av]crop=$cropWExpr:$cropHExpr:$cropX:$cropY,scale=$width:$botH:force_original_aspect_ratio=increase,crop=$width:$botH[bot];" +
                    "[top][bot]vstack=inputs=2"
            }
        }

        val fullFilter = if (!assSubtitlePath.isNullOrBlank()) {
            val escAss = assSubtitlePath.replace("'", "\\'").replace(":", "\\:")
            val fontsOpt = if (!fontsDirPath.isNullOrBlank()) {
                val escDir = fontsDirPath.replace("'", "\\'").replace(":", "\\:")
                ":fontsdir='$escDir'"
            } else {
                ""
            }
            "$baseFilter,ass='$escAss'$fontsOpt"
        } else {
            baseFilter
        }

        val preset = if (isDraft) "ultrafast" else "veryfast"
        val crf = if (isDraft) 28 else 21

        return "-y -ss $startSec -t $durSec -i \"$inputArg\" " +
            "-map 0:v:0 -map 0:a:$audioTrackIndex? " +
            "-vf \"$fullFilter\" " +
            "-c:v libx264 -preset $preset -crf $crf -pix_fmt yuv420p " +
            "-c:a aac -b:a ${if (isDraft) "96k" else "128k"} " +
            "-movflags +faststart \"$outputPath\""
    }
}
