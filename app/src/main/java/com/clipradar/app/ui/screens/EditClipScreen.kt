package com.clipradar.app.ui.screens

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.clipradar.app.data.AvatarCornerPreset
import com.clipradar.app.data.FramingMode
import com.clipradar.app.data.SpeakerTag
import com.clipradar.app.data.SubtitleStyle
import com.clipradar.app.data.VtuberAvatarConfig
import com.clipradar.app.ui.components.SubtitleEditorPanel
import com.clipradar.app.ui.components.SubtitleWysiwygOverlay
import com.clipradar.app.ui.theme.ClipRadarSurface
import kotlin.math.roundToInt

@Composable
fun EditClipScreen(
    videoUriString: String?,
    sampleSubtitleText: String,
    subtitleStyle: SubtitleStyle,
    framingMode: FramingMode,
    avatarConfig: VtuberAvatarConfig,
    speakerTags: List<SpeakerTag>,
    showGuides: Boolean,
    onSubtitleStyleChange: (SubtitleStyle) -> Unit,
    onFramingModeChange: (FramingMode) -> Unit,
    onAvatarConfigChange: (VtuberAvatarConfig) -> Unit,
    onAvatarPresetSelected: (AvatarCornerPreset) -> Unit,
    onCaptionDraftChange: (String) -> Unit,
    onInsertSpeakerTag: (SpeakerTag) -> Unit,
    onTranslateClipperStyle: () -> Unit,
    onToggleGuides: () -> Unit,
    onSaveDefaultStyle: () -> Unit,
    onExportDraft: () -> Unit,
    onExportFinal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(videoUriString) {
        ExoPlayer.Builder(context).build().apply {
            if (!videoUriString.isNullOrBlank()) {
                setMediaItem(MediaItem.fromUri(Uri.parse(videoUriString)))
                prepare()
            }
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 42.dp, vertical = 8.dp)
                .aspectRatio(9f / 16f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (!videoUriString.isNullOrBlank()) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text("Pilih video terlebih dahulu di tab Link & Scan", color = Color.LightGray)
            }

            SubtitleWysiwygOverlay(
                style = subtitleStyle,
                sampleText = sampleSubtitleText.ifBlank { "Contoh Subtitle Keren ClipRadar" },
                showGuides = showGuides,
                onStyleChange = onSubtitleStyleChange
            )
        }

        // Framing presets including VTuber Gaming & VTuber Zatsudan (no ML Kit Face Detection)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FramingMode.entries.forEach { mode ->
                FilterChip(
                    selected = framingMode == mode,
                    onClick = { onFramingModeChange(mode) },
                    label = { Text(mode.label) }
                )
            }
            FilterChip(
                selected = showGuides,
                onClick = onToggleGuides,
                label = { Text("Safe Zone") }
            )
        }

        // VTuber Gaming Live2D avatar box configuration (saved per VOD project)
        if (framingMode == FramingMode.VTUBER_GAMING) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = ClipRadarSurface)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Kotak Zoom Avatar Live2D (tersimpan per VOD)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AvatarCornerPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = { onAvatarPresetSelected(preset) },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    Text("avatarX: ${(avatarConfig.avatarX * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = avatarConfig.avatarX,
                        onValueChange = { onAvatarConfigChange(avatarConfig.copy(avatarX = it)) },
                        valueRange = 0.05f..0.95f
                    )
                    Text("avatarY: ${(avatarConfig.avatarY * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = avatarConfig.avatarY,
                        onValueChange = { onAvatarConfigChange(avatarConfig.copy(avatarY = it)) },
                        valueRange = 0.05f..0.95f
                    )
                    Text("avatarZoom: ${"%.1f".format(avatarConfig.avatarZoom)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = avatarConfig.avatarZoom,
                        onValueChange = { onAvatarConfigChange(avatarConfig.copy(avatarZoom = it)) },
                        valueRange = 1.0f..3.0f
                    )
                }
            }
        }

        // Caption editor with quick speaker tags & Gemini clipper translation
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            colors = CardDefaults.cardColors(containerColor = ClipRadarSurface)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Editor Caption & Tag Pembicara", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = sampleSubtitleText,
                    onValueChange = onCaptionDraftChange,
                    label = { Text("Teks Caption Aktif") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    speakerTags.forEach { tag ->
                        FilterChip(
                            selected = subtitleStyle.highlightColor == tag.colorArgb,
                            onClick = { onInsertSpeakerTag(tag) },
                            label = { Text(tag.bracketLabel, color = Color(tag.colorArgb)) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = onTranslateClipperStyle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Terjemahkan & Rapikan ala Clipper (JP/EN → ID)")
                }
            }
        }

        SubtitleEditorPanel(
            style = subtitleStyle,
            onStyleChange = onSubtitleStyleChange,
            onSaveDefault = onSaveDefaultStyle
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onExportDraft, modifier = Modifier.weight(1f)) {
                Text("Render Draft (540p)")
            }
            Button(onClick = onExportFinal, modifier = Modifier.weight(1f)) {
                Text("Render Final (1080p)")
            }
        }
    }
}
