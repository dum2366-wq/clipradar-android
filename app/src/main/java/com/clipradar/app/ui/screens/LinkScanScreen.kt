package com.clipradar.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.clipradar.app.data.ClipCandidate
import com.clipradar.app.data.OfflineSortOrder
import com.clipradar.app.data.OfflineVideoItem
import com.clipradar.app.data.VideoSourceMode
import com.clipradar.app.ui.components.EnergyCurveChart
import com.clipradar.app.ui.components.formatSec
import com.clipradar.app.ui.theme.ClipRadarSurface
import com.clipradar.app.ui.theme.ClipRadarYellow
import com.clipradar.app.ClipRadarUiState

@Composable
fun LinkScanScreen(
    state: ClipRadarUiState,
    onModeChange: (VideoSourceMode) -> Unit,
    onYoutubeUrlChange: (String) -> Unit,
    onScanYoutube: () -> Unit,
    onPickSingleVideo: () -> Unit,
    onPickDownloadFolder: () -> Unit,
    onScanGallery: () -> Unit,
    onSelectOfflineVideo: (OfflineVideoItem) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOrderChange: (OfflineSortOrder) -> Unit,
    onSelectAudioTrack: (Int) -> Unit,
    onExtractInternalSub: (Int) -> Unit,
    onImportExternalSub: () -> Unit,
    onToggleSceneBoost: (Boolean) -> Unit,
    onAnalyzeOffline: () -> Unit,
    onAnalyzeWithGemini: () -> Unit,
    onClearCache: () -> Unit,
    onManualRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    onOpenManualClipInEditor: () -> Unit,
    onOpenCandidateInEditor: (ClipCandidate) -> Unit,
    modifier: Modifier = Modifier
) {
    var showLargeFileDialog by remember { mutableStateOf<OfflineVideoItem?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                VideoSourceMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = state.sourceMode == mode,
                        onClick = { onModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, VideoSourceMode.entries.size)
                    ) {
                        Text(mode.label)
                    }
                }
            }
        }

        if (state.isBusy) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(state.statusMessage, style = MaterialTheme.typography.bodySmall, color = ClipRadarYellow)
                }
            }
        } else if (state.statusMessage.isNotBlank()) {
            item {
                Text(state.statusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFFB8C0CC))
            }
        }

        if (state.sourceMode == VideoSourceMode.YOUTUBE) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = ClipRadarSurface)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Scan Link YouTube (v1.0)", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = state.youtubeUrl,
                            onValueChange = onYoutubeUrlChange,
                            label = { Text("Tempel URL YouTube") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Button(onClick = onScanYoutube, modifier = Modifier.fillMaxWidth()) {
                            Text("Ambil Heatmap & Transkrip")
                        }
                    }
                }
            }
        } else {
            // Mode Video Offline
            item {
                Card(colors = CardDefaults.cardColors(containerColor = ClipRadarSurface)) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Sumber Video Offline", style = MaterialTheme.typography.titleMedium)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onPickSingleVideo, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.VideoFile, contentDescription = null)
                                Spacer(Modifier.padding(2.dp))
                                Text("Pilih 1 Video")
                            }
                            OutlinedButton(onClick = onPickDownloadFolder, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                                Spacer(Modifier.padding(2.dp))
                                Text("Folder Unduhan")
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onScanGallery, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                                Spacer(Modifier.padding(2.dp))
                                Text("Pindai Galeri")
                            }
                            OutlinedButton(onClick = onClearCache, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null)
                                Spacer(Modifier.padding(2.dp))
                                Text("Hapus Cache")
                            }
                        }
                    }
                }
            }

            if (state.offlineVideos.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = state.offlineSearchQuery,
                            onValueChange = onSearchQueryChange,
                            label = { Text("Cari nama file video...") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OfflineSortOrder.entries.forEach { order ->
                                FilterChip(
                                    selected = state.offlineSortOrder == order,
                                    onClick = { onSortOrderChange(order) },
                                    label = { Text(order.label) }
                                )
                            }
                        }
                    }
                }
                items(state.filteredOfflineVideos, key = { it.uriString }) { video ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (video.isLargeFile) showLargeFileDialog = video
                                else onSelectOfflineVideo(video)
                            },
                        colors = CardDefaults.cardColors(containerColor = ClipRadarSurface)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(video.displayName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${String.format("%.1f", video.sizeMb)} MB • ${video.resolutionLabel} • ${formatSec(video.durationMs / 1000f)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB8C0CC)
                            )
                        }
                    }
                }
            }

            if (state.selectedOfflineVideo != null) {
                item {
                    val v = state.selectedOfflineVideo
                    Card(colors = CardDefaults.cardColors(containerColor = ClipRadarSurface)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Video Aktif: ${v.displayName}", style = MaterialTheme.typography.titleSmall)

                            if (state.probeResult.audioTracks.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AudioFile, contentDescription = null)
                                    Spacer(Modifier.padding(4.dp))
                                    Text("Pilih Trek Audio (dual-audio MKV):", style = MaterialTheme.typography.labelLarge)
                                }
                                state.probeResult.audioTracks.forEach { track ->
                                    FilterChip(
                                        selected = state.selectedAudioTrackIndex == track.audioRelativeIndex,
                                        onClick = { onSelectAudioTrack(track.audioRelativeIndex) },
                                        label = { Text(track.displayLabel) }
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Subtitles, contentDescription = null)
                                Spacer(Modifier.padding(4.dp))
                                Text("Subtitle Lokal", style = MaterialTheme.typography.labelLarge)
                            }
                            state.probeResult.subtitleTracks.forEach { sub ->
                                OutlinedButton(
                                    onClick = { onExtractInternalSub(sub.subtitleRelativeIndex) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Ekstrak ${sub.displayLabel}")
                                }
                            }
                            OutlinedButton(onClick = onImportExternalSub, modifier = Modifier.fillMaxWidth()) {
                                Text("Impor Subtitle Terpisah (.srt/.vtt/.ass/.json3)")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Deteksi Adegan Cepat (scene_boost)", style = MaterialTheme.typography.labelMedium)
                                Switch(
                                    checked = state.sceneBoostEnabled,
                                    onCheckedChange = onToggleSceneBoost
                                )
                            }

                            Button(onClick = onAnalyzeOffline, modifier = Modifier.fillMaxWidth()) {
                                Text("Analisis Momen FYP Offline")
                            }
                            OutlinedButton(onClick = onAnalyzeWithGemini, modifier = Modifier.fillMaxWidth()) {
                                Text("Ekstrak Audio Ringan & Analisis via Gemini")
                            }
                        }
                    }
                }
            }

            if (state.energyCurve.isNotEmpty() || state.selectedOfflineVideo != null) {
                item {
                    EnergyCurveChart(
                        curve = state.energyCurve,
                        durationMs = state.probeResult.durationMs,
                        manualRangeSec = state.manualRangeSec,
                        onManualRangeChange = onManualRangeChange
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = onOpenManualClipInEditor, modifier = Modifier.fillMaxWidth()) {
                        Text("Potong Manual Rentang Ini → Edit Klip")
                    }
                }
            }
        }

        if (state.candidates.isNotEmpty()) {
            item {
                Text("Kandidat Momen Terbaik (${state.candidates.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(state.candidates) { cand ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCandidateInEditor(cand) },
                    colors = CardDefaults.cardColors(containerColor = ClipRadarSurface)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cand.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Skor ${(cand.score * 100).toInt()}",
                                color = ClipRadarYellow,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Text(
                            "${formatSec(cand.startMs / 1000f)} – ${formatSec(cand.endMs / 1000f)} • ${cand.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB8C0CC)
                        )
                    }
                }
            }
        }
    }

    showLargeFileDialog?.let { video ->
        AlertDialog(
            onDismissRequest = { showLargeFileDialog = null },
            title = { Text("File Video Besar (> 500 MB)") },
            text = {
                Text(
                    "Ukuran file ${String.format("%.1f", video.sizeMb)} MB. " +
                        "Sisa ruang cache: ${String.format("%.1f", state.availableStorageMb)} MB. " +
                        "Jika pembacaan SAF gagal saat seek, aplikasi mungkin perlu menyalin sementara ke cacheDir."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = video
                    showLargeFileDialog = null
                    onSelectOfflineVideo(chosen)
                }) {
                    Text("Lanjutkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLargeFileDialog = null }) {
                    Text("Batal")
                }
            }
        )
    }
}
