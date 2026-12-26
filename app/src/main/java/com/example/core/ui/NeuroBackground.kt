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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
private const val ALPHA_BUCKETS = 8

/**
 * Lightweight 120Hz-safe atmospheric Neuro-Lab backdrop.
 * Deep midnight radial vignette (#0B1020 -> #050812) or true #000000 OLED surface,
 * with a subtle drifting synaptic constellation that pauses cleanly on ON_STOP.
 * All coordinate buffers, colors, and gradient brushes are cached outside onDraw.
 */
@Composable
fun NeuroBackground(
    modifier: Modifier = Modifier,
    ambientParticlesEnabled: Boolean = true,
    oledModeEnabled: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleActive by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isLifecycleActive = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> isLifecycleActive = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldTick = ambientParticlesEnabled && isLifecycleActive
    val phase = if (shouldTick) {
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
    val nodeColorCyan = remember { LabCyan.copy(alpha = 0.16f) }
    val nodeColorEmerald = remember { LabEmerald.copy(alpha = 0.14f) }
    val nodeHaloCyan = remember { LabCyan.copy(alpha = 0.16f * 0.45f) }
    val nodeHaloEmerald = remember { LabEmerald.copy(alpha = 0.14f * 0.45f) }
    val cyanLinePalette = remember {
        Array(ALPHA_BUCKETS) { idx ->
            LabCyan.copy(alpha = 0.075f * ((idx + 1).toFloat() / ALPHA_BUCKETS))
        }
    }
    val emeraldLinePalette = remember {
        Array(ALPHA_BUCKETS) { idx ->
            LabEmerald.copy(alpha = 0.065f * ((idx + 1).toFloat() / ALPHA_BUCKETS))
        }
    }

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
                            drawRect(color = OledBgPure, size = size)
                        } else {
                            drawRect(brush = bgBrush, size = size)
                        }

                        if (!shouldTick) return@onDrawBehind

                        for (i in 0 until NODE_COUNT) {
                            val p = phase * speedMult[i] + i * 0.9f
                            curX[i] = (baseX[i] + cos(p) * ampX[i]) * w
                            curY[i] = (baseY[i] + sin(p) * ampY[i]) * h
                        }

                        for (i in 0 until NODE_COUNT) {
                            val x1 = curX[i]
                            val y1 = curY[i]
                            for (j in i + 1 until NODE_COUNT) {
                                val dx = x1 - curX[j]
                                val dy = y1 - curY[j]
                                val distSq = dx * dx + dy * dy
                                if (distSq < thresholdSq) {
                                    val factor = (1f - (sqrt(distSq) / thresholdPx)).coerceIn(0f, 0.999f)
                                    val bucket = (factor * ALPHA_BUCKETS).toInt().coerceIn(0, ALPHA_BUCKETS - 1)
                                    val lineColor = if (nodeIsEmerald[i] || nodeIsEmerald[j]) {
                                        emeraldLinePalette[bucket]
                                    } else {
                                        cyanLinePalette[bucket]
                                    }
                                    drawLine(
                                        color = lineColor,
                                        start = Offset(x1, y1),
                                        end = Offset(curX[j], curY[j]),
                                        strokeWidth = 1.2f
                                    )
                                }
                            }
                        }

                        for (i in 0 until NODE_COUNT) {
                            val isEm = nodeIsEmerald[i]
                            val center = Offset(curX[i], curY[i])
                            drawCircle(
                                color = if (isEm) nodeHaloEmerald else nodeHaloCyan,
                                radius = 8f,
                                center = center
                            )
                            drawCircle(
                                color = if (isEm) nodeColorEmerald else nodeColorCyan,
                                radius = 2.6f,
                                center = center
                            )
                        }
                    }
                }
        )
        content()
    }
}
