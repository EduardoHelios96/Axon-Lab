package com.example.core.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.engine.SemanticHapticPatterns
import com.example.core.engine.SemanticHapticType

enum class EdgePulseKind(val color: Color) {
    HIT(Color(0xFF34D399)),
    ERROR(Color(0xFFFB7185)),
    LEVEL_UP(Color(0xFF38BDF8))
}

data class EdgePulseEvent(
    val id: Long,
    val kind: EdgePulseKind
)

/**
 * Android hardware haptic dispatcher for AXON-LAB v0.20.
 * Uses VibratorManager on API 31+, primitives on API 30+, predefined effects on API 29+,
 * one-shot/waveforms on API 26+, and gracefully no-ops when unsupported or disabled.
 */
@Stable
class SemanticHapticsEngine(
    context: Context,
    @Volatile var isEnabled: Boolean = true
) {
    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()?.takeIf { runCatching { it.hasVibrator() }.getOrDefault(false) }

    private val supportsTickPrimitive: Boolean = checkPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, Build.VERSION_CODES.R)
    private val supportsClickPrimitive: Boolean = checkPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, Build.VERSION_CODES.R)
    private val supportsThudPrimitive: Boolean = checkPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, Build.VERSION_CODES.S)

    private fun checkPrimitive(primitiveId: Int, minSdk: Int): Boolean {
        val v = vibrator ?: return false
        if (Build.VERSION.SDK_INT < minSdk) return false
        return runCatching {
            v.areAllPrimitivesSupported(primitiveId)
        }.getOrDefault(false)
    }

    fun play(type: SemanticHapticType) {
        if (!isEnabled) return
        val v = vibrator ?: return
        val spec = SemanticHapticPatterns.specFor(type)
        runCatching {
            when (type) {
                SemanticHapticType.TICK -> {
                    when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && supportsTickPrimitive -> {
                            v.vibrate(
                                VibrationEffect.startComposition()
                                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                                    .compose()
                            )
                        }
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                            v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                        }
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                            v.vibrate(VibrationEffect.createOneShot(spec.fallbackOneShotMs, spec.fallbackAmplitude))
                        }
                        else -> {
                            @Suppress("DEPRECATION")
                            v.vibrate(spec.fallbackOneShotMs)
                        }
                    }
                }
                SemanticHapticType.HIT -> {
                    when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && supportsClickPrimitive -> {
                            v.vibrate(
                                VibrationEffect.startComposition()
                                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f)
                                    .compose()
                            )
                        }
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                            v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                        }
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                            v.vibrate(VibrationEffect.createOneShot(spec.fallbackOneShotMs, spec.fallbackAmplitude))
                        }
                        else -> {
                            @Suppress("DEPRECATION")
                            v.vibrate(spec.fallbackOneShotMs)
                        }
                    }
                }
                SemanticHapticType.SNAP -> {
                    when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsThudPrimitive -> {
                            v.vibrate(
                                VibrationEffect.startComposition()
                                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.72f)
                                    .compose()
                            )
                        }
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                            v.vibrate(VibrationEffect.createOneShot(spec.fallbackOneShotMs, spec.fallbackAmplitude))
                        }
                        else -> {
                            @Suppress("DEPRECATION")
                            v.vibrate(spec.fallbackOneShotMs)
                        }
                    }
                }
                SemanticHapticType.MISS_OR_ERROR, SemanticHapticType.LEVEL_UP -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val amps = if (v.hasAmplitudeControl()) {
                            spec.amplitudes
                        } else {
                            IntArray(spec.timingsMs.size) { i ->
                                if (i % 2 == 1) VibrationEffect.DEFAULT_AMPLITUDE else 0
                            }
                        }
                        v.vibrate(VibrationEffect.createWaveform(spec.timingsMs, amps, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(spec.timingsMs, -1)
                    }
                }
            }
        }
    }
}

@Composable
fun rememberSemanticHaptics(enabled: Boolean): SemanticHapticsEngine {
    val context = LocalContext.current.applicationContext
    val engine = remember(context) { SemanticHapticsEngine(context, enabled) }
    engine.isEnabled = enabled
    return engine
}

/**
 * Zero-allocation OLED perimeter edge flash overlay (~180ms decay).
 * Renders a razor-thin translucent bezel pulse over content without triggering layout passes.
 */
@Composable
fun EdgeFeedbackPulse(
    event: EdgePulseEvent?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val alphaAnim = remember { Animatable(0f) }
    val pulseColor = event?.kind?.color ?: EdgePulseKind.HIT.color

    LaunchedEffect(event?.id, enabled) {
        if (!enabled || event == null) {
            alphaAnim.snapTo(0f)
            return@LaunchedEffect
        }
        alphaAnim.snapTo(0.85f)
        alphaAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        content()
        if (enabled) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val outerStrokePx = remember(density) { with(density) { 10.dp.toPx() } }
            val innerStrokePx = remember(density) { with(density) { 2.5.dp.toPx() } }
            val radiusPx = remember(density) { with(density) { 24.dp.toPx() } }
            val outerStroke = remember(outerStrokePx) { Stroke(width = outerStrokePx) }
            val innerStroke = remember(innerStrokePx) { Stroke(width = innerStrokePx) }
            val cornerRadius = remember(radiusPx) { CornerRadius(radiusPx, radiusPx) }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val a = alphaAnim.value
                if (a > 0.01f) {
                    val insetOuter = outerStrokePx * 0.5f
                    val insetInner = innerStrokePx * 0.5f
                    drawRoundRect(
                        color = pulseColor.copy(alpha = a * 0.24f),
                        topLeft = Offset(insetOuter, insetOuter),
                        size = Size(
                            (size.width - outerStrokePx).coerceAtLeast(0f),
                            (size.height - outerStrokePx).coerceAtLeast(0f)
                        ),
                        cornerRadius = cornerRadius,
                        style = outerStroke
                    )
                    drawRoundRect(
                        color = pulseColor.copy(alpha = a * 0.85f),
                        topLeft = Offset(insetInner, insetInner),
                        size = Size(
                            (size.width - innerStrokePx).coerceAtLeast(0f),
                            (size.height - innerStrokePx).coerceAtLeast(0f)
                        ),
                        cornerRadius = cornerRadius,
                        style = innerStroke
                    )
                }
            }
        }
    }
}
