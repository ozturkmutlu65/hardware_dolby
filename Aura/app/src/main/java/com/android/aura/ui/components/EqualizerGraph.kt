/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.android.aura.core.Bands
import com.android.aura.core.formatHz
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The equalizer as a curve. The points can be dragged up and down.
 *
 * @param gains What the user set
 * @param result What the engine gets: that with the tones and the headphone correction
 * @param points The bands with a point
 */
@Composable
fun EqualizerGraph(
    gains: List<Int>,
    result: List<Int>,
    points: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onChange: (band: Int, gain: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentChange by rememberUpdatedState(onChange)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(260.dp)
            .pointerInput(points) {
                detectTapGestures { currentSelect(nearest(it.x, size.width.toFloat(), points)) }
            }
            .pointerInput(points) {
                val area = size.height - LABELS.toPx()
                var band = points.first()
                detectDragGestures(
                    onDragStart = {
                        band = nearest(it.x, size.width.toFloat(), points)
                        currentSelect(band)
                    },
                ) { change, _ ->
                    change.consume()
                    val share = 1f - 2f * (change.position.y - MARGIN.toPx()) /
                        (area - 2 * MARGIN.toPx())
                    val gain = (share.coerceIn(-1f, 1f) * Bands.MAX).roundToInt()
                    // Zero is hard to hit otherwise
                    currentChange(band, if (abs(gain) < Bands.UNITS_PER_DB / 3) 0 else gain)
                }
            },
    ) {
        val area = size.height - LABELS.toPx()
        fun x(band: Int) = xOf(points.indexOf(band), size.width, points.size)
        fun y(gain: Int): Float {
            val half = area / 2 - MARGIN.toPx()
            return area / 2 - half * gain / Bands.MAX
        }

        for (db in listOf(-10, -5, 0, 5, 10)) {
            drawLine(
                color = colors.outlineVariant,
                start = Offset(0f, y(db * Bands.UNITS_PER_DB)),
                end = Offset(size.width, y(db * Bands.UNITS_PER_DB)),
                strokeWidth = 1.dp.toPx(),
                pathEffect = if (db == 0) null else {
                    PathEffect.dashPathEffect(floatArrayOf(6f, 10f))
                },
                alpha = if (db == 0) 1f else 0.5f,
            )
        }

        fun curve(values: List<Int>) = Path().apply {
            points.forEachIndexed { index, band ->
                val px = x(band)
                val py = y(values[band])
                if (index == 0) {
                    moveTo(px, py)
                } else {
                    val before = points[index - 1]
                    val middle = (x(before) + px) / 2
                    cubicTo(middle, y(values[before]), middle, py, px, py)
                }
            }
        }

        if (result != gains) {
            drawPath(
                path = curve(result),
                color = colors.tertiary,
                alpha = 0.7f,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
                ),
            )
        }

        val line = curve(gains)
        val fill = Path().apply {
            addPath(line)
            lineTo(x(points.last()), area)
            lineTo(x(points.first()), area)
            close()
        }
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                listOf(colors.primary.copy(alpha = 0.35f), colors.primary.copy(alpha = 0f)),
                endY = area,
            ),
        )
        drawPath(line, colors.primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))

        for (band in points) {
            val point = Offset(x(band), y(gains[band]))
            if (band == selected) {
                drawCircle(colors.primary.copy(alpha = 0.25f), 14.dp.toPx(), point)
            }
            drawCircle(colors.primary, 7.dp.toPx(), point)
            drawCircle(colors.surfaceContainer, 3.5.dp.toPx(), point)
        }

        // Every other label when there are many, they don't fit
        points.forEachIndexed { index, band ->
            if (points.size > 10 && index % 2 == 1) return@forEachIndexed
            val label = measurer.measure(formatHz(Bands.FREQUENCIES[band]), labelStyle)
            val left = (x(band) - label.size.width / 2f)
                .coerceIn(0f, size.width - label.size.width)
            drawText(label, topLeft = Offset(left, size.height - label.size.height))
        }
    }
}

/**
 * The curve alone, small.
 */
@Composable
fun MiniCurve(gains: List<Int>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val inner = Size(size.width, size.height - 4.dp.toPx())
        val path = Path().apply {
            gains.forEachIndexed { index, gain ->
                val x = inner.width * index / gains.lastIndex
                val y = 2.dp.toPx() + inner.height / 2 * (1f - gain.toFloat() / Bands.MAX)
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

private val LABELS = 24.dp
private val MARGIN = 16.dp

private fun xOf(index: Int, width: Float, count: Int): Float = width * (index + 0.5f) / count

private fun nearest(x: Float, width: Float, points: List<Int>): Int =
    points[(x / width * points.size).toInt().coerceIn(points.indices)]
