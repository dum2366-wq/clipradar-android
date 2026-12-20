package com.clipradar.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clipradar.app.data.SubtitleAlignment
import com.clipradar.app.data.SubtitleStyle
import com.clipradar.app.subtitle.AssSubtitleGenerator
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive Compose WYSIWYG overlay positioned on top of the 9:16 Media3 PlayerView.
 * Supports drag-to-move (`posXPercent`, `posYPercent`), pinch-to-scale (`fontSize`),
 * snap-center guide lines, and Shorts/TikTok Safe Zone boundary guides.
 */
@Composable
fun SubtitleWysiwygOverlay(
    style: SubtitleStyle,
    sampleText: String,
    showGuides: Boolean,
    onStyleChange: (SubtitleStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var snapCenterX by remember { mutableStateOf(false) }
    var snapCenterY by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(style) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)

                    var nextX = (style.posXPercent + pan.x / w)
                        .coerceIn(SubtitleStyle.MIN_POS_X, SubtitleStyle.MAX_POS_X)
                    var nextY = (style.posYPercent + pan.y / h)
                        .coerceIn(SubtitleStyle.MIN_POS_Y, SubtitleStyle.MAX_POS_Y)

                    // Snap to center lines when within 2.5%
                    if (abs(nextX - 0.50f) < 0.025f) {
                        nextX = 0.50f
                        snapCenterX = true
                    } else {
                        snapCenterX = false
                    }
                    if (abs(nextY - 0.50f) < 0.025f) {
                        nextY = 0.50f
                        snapCenterY = true
                    } else {
                        snapCenterY = false
                    }

                    val nextFontSize = if (abs(zoom - 1f) > 0.01f) {
                        (style.fontSize * zoom).roundToInt()
                            .coerceIn(SubtitleStyle.MIN_FONT_SIZE, SubtitleStyle.MAX_FONT_SIZE)
                    } else {
                        style.fontSize
                    }

                    isDragging = true
                    onStyleChange(
                        style.copy(
                            posXPercent = nextX,
                            posYPercent = nextY,
                            fontSize = nextFontSize
                        )
                    )
                }
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val scaleFactor = widthPx / SubtitleStyle.PLAY_RES_X.toFloat()

        // Safe Zone & center snap lines
        if (showGuides || isDragging) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                // Shorts/TikTok Safe Zone boundaries (top 12%, bottom 22%, right 14%)
                val safeTop = size.height * 0.12f
                val safeBottom = size.height * 0.78f
                val safeRight = size.width * 0.86f
                val safeLeft = size.width * 0.06f

                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(safeLeft, safeTop),
                    end = Offset(safeRight, safeTop),
                    strokeWidth = 2f,
                    pathEffect = dash
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(safeLeft, safeBottom),
                    end = Offset(safeRight, safeBottom),
                    strokeWidth = 2f,
                    pathEffect = dash
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(safeRight, safeTop),
                    end = Offset(safeRight, safeBottom),
                    strokeWidth = 2f,
                    pathEffect = dash
                )

                if (snapCenterX || abs(style.posXPercent - 0.50f) < 0.005f) {
                    drawLine(
                        color = Color(0xFF00E5FF).copy(alpha = 0.75f),
                        start = Offset(size.width / 2f, 0f),
                        end = Offset(size.width / 2f, size.height),
                        strokeWidth = 2.5f
                    )
                }
                if (snapCenterY || abs(style.posYPercent - 0.50f) < 0.005f) {
                    drawLine(
                        color = Color(0xFF00E5FF).copy(alpha = 0.75f),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 2.5f
                    )
                }
            }
        }

        val previewText = AssSubtitleGenerator.formatPreviewText(sampleText, style)
        val scaledFontSp = (style.fontSize * scaleFactor * 0.85f).coerceAtLeast(10f)
        val textAlign = when (style.alignment) {
            SubtitleAlignment.LEFT -> TextAlign.Start
            SubtitleAlignment.CENTER -> TextAlign.Center
            SubtitleAlignment.RIGHT -> TextAlign.End
        }
        val boxBg = if (style.backgroundBoxEnabled) {
            Color(style.outlineColor).copy(alpha = (style.boxOpacity / 100f).coerceIn(0f, 1f))
        } else {
            Color.Transparent
        }

        val anchorX = (style.posXPercent * widthPx).roundToInt()
        val anchorY = (style.posYPercent * heightPx).roundToInt()

        Text(
            text = previewText,
            style = TextStyle(
                color = Color(style.primaryColor),
                fontSize = scaledFontSp.sp,
                fontWeight = if (style.isBold) FontWeight.ExtraBold else FontWeight.Normal,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = (style.letterSpacing * scaleFactor).sp,
                textAlign = textAlign,
                shadow = if (style.outlineWidth > 0 || style.shadowDepth > 0) {
                    Shadow(
                        color = Color(style.outlineColor),
                        offset = Offset(style.shadowDepth.toFloat(), style.shadowDepth.toFloat()),
                        blurRadius = (style.outlineWidth * 1.4f).coerceAtLeast(1f)
                    )
                } else null
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    IntOffset(
                        x = (anchorX - (widthPx * 0.35f).roundToInt()).coerceAtLeast(0),
                        y = (anchorY - 36).coerceAtLeast(0)
                    )
                }
                .background(boxBg, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
