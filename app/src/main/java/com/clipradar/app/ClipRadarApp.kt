package com.clipradar.app

import android.app.Application
import com.clipradar.app.media.FontManager

class ClipRadarApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Copy bundled sans-serif bold fonts to filesDir/fonts/ for FFmpeg libass
        FontManager.ensureFontsCopied(this)
    }
}
