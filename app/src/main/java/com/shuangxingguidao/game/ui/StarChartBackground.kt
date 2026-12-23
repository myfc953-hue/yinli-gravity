package com.shuangxingguidao.game.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class DotSpec(val x: Float, val y: Float, val radius: Float, val alpha: Float, val phase: Float, val color: Color)

@Composable
fun StarChartBackground(
    modifier: Modifier = Modifier,
    starDensity: Int = 70,
    animationsEnabled: Boolean = true,
) {
    val density = starDensity.coerceIn(0, 300)
    val random = remember(density) { Random(1701 + density) }
    val dots = remember(density) {
        List(density) {
            DotSpec(
                x = random.nextFloat(), y = random.nextFloat(),
                radius = 0.45f + random.nextFloat() * 1.0f,
                alpha = 0.08f + random.nextFloat() * 0.20f,
                phase = random.nextFloat(),
                color = when (random.nextInt(7)) {
                    0 -> OrbitPalette.Rose
                    1 -> OrbitPalette.Amber
                    2 -> OrbitPalette.Sage
                    3 -> OrbitPalette.Azure
                    4 -> OrbitPalette.Violet
                    else -> OrbitPalette.Ink
                },
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "star chart")
    val drift by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(42000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.85f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val t = if (animationsEnabled) drift else 0f

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.radialGradient(
            colors = listOf(OrbitPalette.PaperShade, OrbitPalette.Paper, OrbitPalette.PaperDeep),
            center = Offset(w * 0.42f, h * 0.38f),
            radius = maxOf(w, h) * 0.85f,
        ))
        // A faint warm bloom and a cool bloom add depth without becoming a dark theme.
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0x33E8C79A), Color(0x00F8F5ED)),
                center = Offset(w * 0.82f, h * 0.18f), radius = w * 0.48f,
            ),
            radius = w * 0.48f, center = Offset(w * 0.82f, h * 0.18f),
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0x1F92B6C8), Color(0x00F8F5ED)),
                center = Offset(w * 0.08f, h * 0.86f), radius = w * 0.44f,
            ),
            radius = w * 0.44f, center = Offset(w * 0.08f, h * 0.86f),
        )
        // Long, delicate orbital arcs.
        val center = Offset(w * 0.52f, h * 0.5f)
        val orbitColor = OrbitPalette.MapLine.copy(alpha = 0.16f)
        drawOval(
            color = orbitColor,
            topLeft = Offset(center.x - w * 0.53f, center.y - h * 0.57f),
            size = androidx.compose.ui.geometry.Size(w * 1.06f, h * 1.14f),
            style = Stroke(width = 0.8.dp.toPx()),
        )
        drawOval(
            color = orbitColor.copy(alpha = 0.10f),
            topLeft = Offset(center.x - w * 0.37f, center.y - h * 0.43f),
            size = androidx.compose.ui.geometry.Size(w * 0.74f, h * 0.86f),
            style = Stroke(width = 0.7.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 11.dp.toPx()))),
        )
        rotate(t * 360f, pivot = center) {
            val a = t * 2f * PI.toFloat()
            val rx = w * 0.38f
            val ry = h * 0.43f
            val p = Offset(center.x + cos(a + 0.5f) * rx, center.y + sin(a + 0.5f) * ry)
            drawCircle(color = OrbitPalette.Amber.copy(alpha = 0.38f), radius = 4.dp.toPx(), center = p)
            val q = Offset(center.x + cos(a + 2.9f) * rx * 0.78f, center.y + sin(a + 2.9f) * ry * 0.78f)
            drawCircle(color = OrbitPalette.Azure.copy(alpha = 0.32f), radius = 3.dp.toPx(), center = q)
        }
        // Dust / background stars.
        for (d in dots) {
            val px = (d.x + (t * 0.8f * d.phase)) % 1f
            val py = (d.y + (t * 0.35f * (1f - d.phase))) % 1f
            drawCircle(
                color = d.color.copy(alpha = d.alpha * (if (animationsEnabled) (0.8f + 0.2f * breathe) else 1f)),
                radius = d.radius.dp.toPx(),
                center = Offset(px * w, py * h),
            )
        }
        // Subtle paper edge vignette.
        drawRect(
            Brush.verticalGradient(
                listOf(Color(0x22EDE2CC), Color(0x00FFFFFF), Color(0x1ABFB09A)),
            )
        )
    }
}
