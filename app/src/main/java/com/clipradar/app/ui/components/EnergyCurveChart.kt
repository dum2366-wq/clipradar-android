package com.clipradar.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.clipradar.app.ui.theme.ClipRadarAccent
import com.clipradar.app.ui.theme.ClipRadarSurfaceVariant
import com.clipradar.app.ui.theme.ClipRadarYellow
import kotlin.math.roundToLong

/**
 * Reusable energy / heatmap curve chart with optional manual start-end clip selection.
 */
@Composable
fun EnergyCurveChart(
    curve: List<Float>,
    durationMs: Long,
    manualRangeSec: ClosedFloatingPointRange<Float>,
    onManualRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Kurva Energi Audio (Offline)"
) {
    val totalSec = (durationMs / 1000f).coerceAtLeast(curve.size.toFloat()).coerceAtLeast(10f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ClipRadarSurfaceVariant)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White)
            Text(
                "${formatSec(manualRangeSec.start)} – ${formatSec(manualRangeSec.endInclusive)}",
                style = MaterialTheme.typography.labelMedium,
                color = ClipRadarYellow
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E1117))
        ) {
            val w = size.width
            val h = size.height
            val startFrac = (manualRangeSec.start / totalSec).coerceIn(0f, 1f)
            val endFrac = (manualRangeSec.endInclusive / totalSec).coerceIn(0f, 1f)

            // Selected range highlight
            drawRect(
                color = ClipRadarYellow.copy(alpha = 0.16f),
                topLeft = Offset(startFrac * w, 0f),
                size = Size(((endFrac - startFrac) * w).coerceAtLeast(2f), h)
            )

            if (curve.isNotEmpty()) {
                val stepX = if (curve.size > 1) w / (curve.size - 1) else w
                val linePath = Path()
                val fillPath = Path()
                curve.forEachIndexed { idx, value ->
                    val x = idx * stepX
                    val y = h - (value.coerceIn(0f, 1f) * (h * 0.85f)) - 4f
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(ClipRadarAccent.copy(alpha = 0.45f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = ClipRadarAccent,
                    style = Stroke(width = 3f)
                )
            }

            // Boundary markers
            drawLine(ClipRadarYellow, Offset(startFrac * w, 0f), Offset(startFrac * w, h), strokeWidth = 3f)
            drawLine(ClipRadarYellow, Offset(endFrac * w, 0f), Offset(endFrac * w, h), strokeWidth = 3f)
        }

        RangeSlider(
            value = manualRangeSec.start.coerceIn(0f, totalSec)..manualRangeSec.endInclusive.coerceIn(0f, totalSec),
            onValueChange = { onManualRangeChange(it) },
            valueRange = 0f..totalSec
        )
    }
}

fun formatSec(seconds: Float): String {
    val total = seconds.roundToLong().coerceAtLeast(0L)
    val m = total / 60L
    val s = total % 60L
    return String.format("%d:%02d", m, s)
}
