/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TURN = (2 * PI).toFloat()

/**
 * The aura: rings whose waves are the sound of the mode. It switches the effect.
 *
 * @param playing Whether it moves. It stands still in silence, there is no reason to keep
 * drawing then
 * @param shape The gains of the mode, -1..1
 */
@Composable
fun AuraOrb(
    enabled: Boolean,
    playing: Boolean,
    icon: ImageVector,
    shape: List<Float>,
    description: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val on by animateFloatAsState(if (enabled) 1f else 0f, tween(500), label = "on")
    val turn = if (enabled && playing) {
        val transition = rememberInfiniteTransition(label = "aura")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = TURN,
            animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart),
            label = "turn",
        )
    } else null

    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(232.dp)
            .clip(CircleShape)
            .toggleable(
                value = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onValueChange = { onToggle() },
            )
            .semantics { contentDescription = description },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val angle = turn?.value ?: 0f
            val radius = size.minDimension / 2
            val main = lerp(colors.outlineVariant, colors.primary, on)
            val second = lerp(colors.outlineVariant, colors.tertiary, on)

            drawCircle(
                brush = Brush.radialGradient(
                    listOf(main.copy(alpha = 0.10f + 0.25f * on), main.copy(alpha = 0f)),
                    radius = radius,
                ),
                radius = radius,
            )
            for (ring in 0 until 3) {
                val direction = if (ring % 2 == 0) 1 else -1
                drawPath(
                    path = ringPath(
                        radius = radius * (0.60f + 0.12f * ring),
                        depth = radius * (0.015f + 0.05f * on),
                        turn = angle * direction * (ring + 1) + ring * 1.3f,
                        shape = shape,
                    ),
                    brush = Brush.sweepGradient(listOf(main, second, main)),
                    alpha = 0.9f - 0.28f * ring,
                    style = Stroke(width = (3.5f - ring).dp.toPx()),
                )
            }
            drawCircle(
                color = lerp(colors.surfaceContainerHigh, colors.primaryContainer, on),
                radius = radius * 0.46f,
            )
        }
        Icon(
            imageVector = if (enabled) icon else Icons.Rounded.PowerSettingsNew,
            contentDescription = null,
            tint = lerp(colors.onSurfaceVariant, colors.onPrimaryContainer, on),
            modifier = Modifier.size(52.dp),
        )
    }
}

/**
 * A circle with waves on it, as strong around it as the mode is over the frequencies.
 */
private fun DrawScope.ringPath(
    radius: Float,
    depth: Float,
    turn: Float,
    shape: List<Float>,
): Path = Path().apply {
    val steps = 120
    for (step in 0..steps) {
        val angle = TURN * step / steps
        // Goes there and back again, so that the ends meet
        val along = 1f - kotlin.math.abs(2f * (step % steps) / steps - 1f)
        val gain = shape.getOrElse((along * shape.lastIndex).toInt()) { 0f }
        val wave = sin(angle * 5 + turn) * 0.6f + sin(angle * 3 - turn) * 0.4f
        val r = radius + depth * (0.55f + gain) * wave + depth * gain
        val point = Offset(center.x + r * cos(angle), center.y + r * sin(angle))
        if (step == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
    }
    close()
}
