package com.clipradar.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.clipradar.app.data.PositionPreset
import com.clipradar.app.data.SubtitleAlignment
import com.clipradar.app.data.SubtitleFont
import com.clipradar.app.data.SubtitleLayoutMode
import com.clipradar.app.data.SubtitleStyle
import com.clipradar.app.data.TextCase
import com.clipradar.app.ui.theme.ClipRadarSurface
import kotlin.math.roundToInt

private val COLOR_PRESETS = listOf(
    0xFFFFFFFF.toInt(),
    0xFFFFD600.toInt(),
    0xFF00E5FF.toInt(),
    0xFFFF5A36.toInt(),
    0xFF00E676.toInt(),
    0xFF000000.toInt()
)

/**
 * Compact tabbed subtitle editor panel keeping the Media3 video preview clearly visible.
 * Tabs: Ukuran, Posisi, Arah, Warna.
 */
@Composable
fun SubtitleEditorPanel(
    style: SubtitleStyle,
    onStyleChange: (SubtitleStyle) -> Unit,
    onSaveDefault: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Ukuran", "Posisi", "Arah", "Warna")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ClipRadarSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        when (selectedTab) {
            0 -> SizeTab(style, onStyleChange)
            1 -> PositionTab(style, onStyleChange)
            2 -> LayoutTab(style, onStyleChange)
            3 -> ColorTab(style, onStyleChange)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(onClick = onSaveDefault) {
                Text("Simpan jadi Default")
            }
        }
    }
}

@Composable
private fun SizeTab(style: SubtitleStyle, onChange: (SubtitleStyle) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Ukuran Huruf: ${style.fontSize} px", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = style.fontSize.toFloat(),
            onValueChange = { onChange(style.copy(fontSize = it.roundToInt())) },
            valueRange = SubtitleStyle.MIN_FONT_SIZE.toFloat()..SubtitleStyle.MAX_FONT_SIZE.toFloat()
        )
        Text("Jarak Huruf (Letter Spacing): ${style.letterSpacing}", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = style.letterSpacing.toFloat(),
            onValueChange = { onChange(style.copy(letterSpacing = it.roundToInt())) },
            valueRange = 0f..12f
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Tebal (Bold)", style = MaterialTheme.typography.labelMedium)
            Switch(checked = style.isBold, onCheckedChange = { onChange(style.copy(isBold = it)) })
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TextCase.entries.forEach { tc ->
                FilterChip(
                    selected = style.textCase == tc,
                    onClick = { onChange(style.copy(textCase = tc)) },
                    label = { Text(tc.label) }
                )
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubtitleFont.entries.forEach { f ->
                FilterChip(
                    selected = style.fontFamily == f,
                    onClick = { onChange(style.copy(fontFamily = f)) },
                    label = { Text(f.label) }
                )
            }
        }
    }
}

@Composable
private fun PositionTab(style: SubtitleStyle, onChange: (SubtitleStyle) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PositionPreset.entries.forEach { preset ->
                FilterChip(
                    selected = false,
                    onClick = { onChange(style.withPreset(preset)) },
                    label = { Text(preset.label) }
                )
            }
        }
        Text(
            "Atas ↔ Bawah (Y): ${(style.posYPercent * 100).roundToInt()}% (y=${style.assPosY()})",
            style = MaterialTheme.typography.labelMedium
        )
        Slider(
            value = style.posYPercent,
            onValueChange = { onChange(style.copy(posYPercent = it)) },
            valueRange = SubtitleStyle.MIN_POS_Y..SubtitleStyle.MAX_POS_Y
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Kiri ↔ Kanan (X): ${(style.posXPercent * 100).roundToInt()}% (x=${style.assPosX()})",
                style = MaterialTheme.typography.labelMedium
            )
            OutlinedButton(onClick = { onChange(style.copy(posXPercent = 0.50f)) }) {
                Text("Reset Tengah")
            }
        }
        Slider(
            value = style.posXPercent,
            onValueChange = { onChange(style.copy(posXPercent = it)) },
            valueRange = SubtitleStyle.MIN_POS_X..SubtitleStyle.MAX_POS_X
        )
    }
}

@Composable
private fun LayoutTab(style: SubtitleStyle, onChange: (SubtitleStyle) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubtitleLayoutMode.entries.forEach { mode ->
                FilterChip(
                    selected = style.layoutMode == mode,
                    onClick = { onChange(style.copy(layoutMode = mode)) },
                    label = { Text(mode.label) }
                )
            }
        }
        if (style.layoutMode == SubtitleLayoutMode.HORIZONTAL) {
            Text("Maks Kata / Baris: ${style.maxWordsPerLine}", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = style.maxWordsPerLine.toFloat(),
                onValueChange = { onChange(style.copy(maxWordsPerLine = it.roundToInt())) },
                valueRange = 1f..6f,
                steps = 4
            )
        }
        Text("Maks Baris: ${style.maxLines}", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = style.maxLines.toFloat(),
            onValueChange = { onChange(style.copy(maxLines = it.roundToInt())) },
            valueRange = 1f..3f,
            steps = 1
        )
        Text("Margin Samping: ${style.marginHorizontal} px", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = style.marginHorizontal.toFloat(),
            onValueChange = { onChange(style.copy(marginHorizontal = it.roundToInt())) },
            valueRange = 40f..240f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleAlignment.entries.forEach { align ->
                FilterChip(
                    selected = style.alignment == align,
                    onClick = { onChange(style.copy(alignment = align)) },
                    label = { Text(align.label) }
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("Pop-in", modifier = Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.labelMedium)
            Switch(checked = style.popInEnabled, onCheckedChange = { onChange(style.copy(popInEnabled = it)) })
        }
    }
}

@Composable
private fun ColorTab(style: SubtitleStyle, onChange: (SubtitleStyle) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ColorRow("Warna Teks", style.primaryColor) { onChange(style.copy(primaryColor = it)) }
        ColorRow("Highlight Karaoke", style.highlightColor) { onChange(style.copy(highlightColor = it)) }
        ColorRow("Outline / Kotak", style.outlineColor) { onChange(style.copy(outlineColor = it)) }

        Text("Tebal Outline: ${style.outlineWidth}", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = style.outlineWidth.toFloat(),
            onValueChange = { onChange(style.copy(outlineWidth = it.roundToInt())) },
            valueRange = 0f..12f
        )
        Text("Bayangan (Shadow): ${style.shadowDepth}", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = style.shadowDepth.toFloat(),
            onValueChange = { onChange(style.copy(shadowDepth = it.roundToInt())) },
            valueRange = 0f..8f
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Kotak Latar (BorderStyle=3)", style = MaterialTheme.typography.labelMedium)
            Switch(
                checked = style.backgroundBoxEnabled,
                onCheckedChange = { onChange(style.copy(backgroundBoxEnabled = it)) }
            )
        }
        if (style.backgroundBoxEnabled) {
            Text("Opasitas Kotak: ${style.boxOpacity}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = style.boxOpacity.toFloat(),
                onValueChange = { onChange(style.copy(boxOpacity = it.roundToInt())) },
                valueRange = 0f..100f
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun ColorRow(label: String, selected: Int, onPick: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            COLOR_PRESETS.forEach { argb ->
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (argb == selected) 3.dp else 1.dp,
                            color = if (argb == selected) Color.White else Color.Gray,
                            shape = CircleShape
                        )
                        .clickable { onPick(argb) }
                )
            }
        }
    }
}
