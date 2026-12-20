package com.clipradar.app.media

import android.content.Context
import com.clipradar.app.data.SubtitleFont
import java.io.File

/**
 * Copies bundled sans-serif bold fonts from `assets/fonts/` into `filesDir/fonts/`
 * so FFmpeg `libass` can load them reliably via `fontsdir`.
 */
object FontManager {

    private const val FONTS_DIR_NAME = "fonts"

    fun ensureFontsCopied(context: Context): File {
        val dir = File(context.filesDir, FONTS_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()

        for (font in SubtitleFont.entries) {
            val outFile = File(dir, font.assetFileName)
            if (!outFile.exists() || outFile.length() == 0L) {
                runCatching {
                    context.assets.open("$FONTS_DIR_NAME/${font.assetFileName}").use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        }
        return dir
    }

    fun getFontsDir(context: Context): File = File(context.filesDir, FONTS_DIR_NAME)
}
