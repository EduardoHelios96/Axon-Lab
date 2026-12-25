package com.example.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.LabBgDeep
import com.example.ui.theme.LabCyan
import com.example.ui.theme.LabEmerald
import com.example.ui.theme.OledBgPure
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val NODE_COUNT = 18
private const val CONNECTION_DIST_RATIO = 0.30f

/**
 * Lightweight 120Hz-safe atmospheric Neuro-Lab backdrop.
 * Deep midnight radial vignette (#0B1020 -> #050812) with a subtle drifting synaptic
 * constellation. All coordinate buffers and gradient brushes are cached outside onDraw.
 */
@Composable
fun NeuroBackground(
    modifier: Modifier = Modifier,
    ambientParticlesEnabled: Boolean = true,
    oledModeEnabled: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val phase = if (ambientParticlesEnabled) {
        val transition = rememberInfiniteTransition(label = "neuro_bg")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "synaptic_drift"
        )
        anim
    } else {
        0f
    }

    // Pre-allocated normalized node anchors & orbital amplitudes (zero allocations in onDraw).
    val baseX = remember {
        floatArrayOf(
            0.09f, 0.24f, 0.42f, 0.61f, 0.80f, 0.93f,
            0.14f, 0.33f, 0.52f, 0.72f, 0.88f, 0.06f,
            0.27f, 0.47f, 0.68f, 0.85f, 0.19f, 0.60f
        )
    }
    val baseY = remember {
        floatArrayOf(
            0.08f, 0.15f, 0.07f, 0.16f, 0.09f, 0.19f,
            0.34f, 0.29f, 0.38f, 0.32f, 0.43f, 0.62f,
            0.57f, 0.66f, 0.58f, 0.72f, 0.87f, 0.89f
        )
    }
    val ampX = remember {
        floatArrayOf(
            0.018f, 0.022f, 0.016f, 0.020f, 0.015f, 0.019f,
            0.024f, 0.017f, 0.021f, 0.018f, 0.014f, 0.019f,
            0.020f, 0.015f, 0.022f, 0.017f, 0.018f, 0.021f
        )
    }
    val ampY = remember {
        floatArrayOf(
            0.015f, 0.018f, 0.020f, 0.014f, 0.019f, 0.016f,
            0.014f, 0.021f, 0.016f, 0.019f, 0.018f, 0.020f,
            0.014f, 0.018f, 0.015f, 0.019f, 0.016f, 0.017f
        )
    }
    val speedMult = remember {
        floatArrayOf(
            1f, 2f, 1f, 3f, 2f, 1f,
            2f, 1f, 3f, 2f, 1f, 2f,
            1f, 2f, 3f, 1f, 2f, 1f
        )
    }
    val nodeIsEmerald = remember {
        booleanArrayOf(
            false, true, false, false, true, false,
            true, false, true, false, true, false,
            false, true, false, true, false, true
        )
    }
    val curX = remember { FloatArray(NODE_COUNT) }
    val curY = remember { FloatArray(NODE_COUNT) }

    val deepMidnight = remember { Color(0xFF050812) }
    val glowTop = remember { Color(0xFF111C38) }
    val lineColorCyan = remember { LabCyan.copy(alpha = 0.075f) }
    val lineColorEmerald = remember { LabEmerald.copy(alpha = 0.065f) }
    val nodeColorCyan = remember { LabCyan.copy(alpha = 0.16f) }
    val nodeColorEmerald = remember { LabEmerald.copy(alpha = 0.14f) }

    Box(modifier = modifier.fillMaxSize()) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val maxDim = if (w > h) w else h
                    val thresholdPx = maxDim * CONNECTION_DIST_RATIO
                    val thresholdSq = thresholdPx * thresholdPx
                    val bgBrush = Brush.radialGradient(
                        colors = listOf(glowTop, LabBgDeep, deepMidnight),
                        center = Offset(w * 0.5f, h * 0.20f),
                        radius = maxDim * 0.85f
                    )

                    onDrawBehind {
                        if (oledModeEnabled) {
                            // Pixel-off pure black AMOLED surface (no vignette fill)
                            drawRect(color = OledBgPure, size = size)
                        } else {
                            // Deep midnight radial vignette (#0B1020 -> #050812)
                            drawRect(brush = bgBrush, size = size)
                        }

                        if (!ambientParticlesEnabled) return@onDrawBehind

                        // Update pre-allocated node positions smoothly
                        for (i in 0 until NODE_COUNT) {
                            val p = phase * speedMult[i] + i * 0.9f
                            curX[i] = (baseX[i] + cos(p) * ampX[i]) * w
                            curY[i] = (baseY[i] + sin(p) * ampY[i]) * h
                        }

                        // Faint synaptic links
                        for (i in 0 until NODE_COUNT) {
                            val x1 = curX[i]
                            val y1 = curY[i]
                            for (j in i + 1 until NODE_COUNT) {
                                val dx = x1 - curX[j]
                                val dy = y1 - curY[j]
                                val distSq = dx * dx + dy * dy
                                if (distSq < thresholdSq) {
                                    val factor = 1f - (sqrt(distSq) / thresholdPx)
                                    val baseColor = if (nodeIsEmerald[i] || nodeIsEmerald[j]) lineColorEmerald else lineColorCyan
                                    drawLine(
                                        color = baseColor.copy(alpha = baseColor.alpha * factor),
                                        start = Offset(x1, y1),
                                        end = Offset(curX[j], curY[j]),
                                        strokeWidth = 1.2f
                                    )
                                }
                            }
                        }

                        // Subtle drifting nodes
                        for (i in 0 until NODE_COUNT) {
                            val c = if (nodeIsEmerald[i]) nodeColorEmerald else nodeColorCyan
                            val center = Offset(curX[i], curY[i])
                            drawCircle(color = c.copy(alpha = c.alpha * 0.45f), radius = 8f, center = center)
                            drawCircle(color = c, radius = 2.6f, center = center)
                        }
                    }
                }
        )
        content()
    }
}
