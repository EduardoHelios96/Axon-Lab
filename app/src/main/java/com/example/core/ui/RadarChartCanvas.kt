package com.example.core.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.core.engine.CognitiveDomain
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val DIAL_TICK_COUNT = 20

/**
 * 6-axis hexagonal native Compose Canvas radar chart (zero allocations inside DrawScope).
 * Shows a clean dashed target state (50% & 85% rings + single quiet neutral origin pulse + micro-label)
 * when all domain scores are 0%, preventing stacked rainbow dots at center.
 */
@Composable
fun CognitiveRadarChart(
    domainScores: Map<CognitiveDomain, Double>,
    modifier: Modifier = Modifier,
    isSpanish: Boolean = true
) {
    val domains = remember { CognitiveDomain.entries }
    val hasData = remember(domainScores) { domains.any { (domainScores[it] ?: 0.0) > 0.0 } }

    val v0 by animateFloatAsState(((domainScores[domains[0]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r0")
    val v1 by animateFloatAsState(((domainScores[domains[1]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r1")
    val v2 by animateFloatAsState(((domainScores[domains[2]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r2")
    val v3 by animateFloatAsState(((domainScores[domains[3]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r3")
    val v4 by animateFloatAsState(((domainScores[domains[4]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r4")
    val v5 by animateFloatAsState(((domainScores[domains[5]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r5")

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

    val idlePulse = if (!hasData && isLifecycleActive) {
        val inf = rememberInfiniteTransition(label = "radar_idle_pulse")
        val anim by inf.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "origin_dot"
        )
        anim
    } else {
        0.45f
    }

    val outline = MaterialTheme.colorScheme.outline
    val neutralMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = remember(outline) { outline.copy(alpha = 0.45f) }
    val outerGridColor = remember(outline) { outline.copy(alpha = 0.65f) }
    val axisColor = remember(outline) { outline.copy(alpha = 0.55f) }
    val fillPrimary = MaterialTheme.colorScheme.primary
    val target50Color = remember(neutralMuted) { neutralMuted.copy(alpha = 0.34f) }
    val target85Color = remember(fillPrimary) { fillPrimary.copy(alpha = 0.32f) }
    val neutralDotCore = remember(neutralMuted) { neutralMuted.copy(alpha = 0.65f) }
    val fillPrimaryAlpha = remember(fillPrimary) { fillPrimary.copy(alpha = 0.22f) }
    val accentColors = remember { domains.map { it.accentColor() } }
    val accentHaloColors = remember(accentColors) { accentColors.map { it.copy(alpha = 0.30f) } }
    val polygonPath = remember { Path() }
    val ringPath = remember { Path() }
    val ringStrokeInner = remember { Stroke(width = 1.1f) }
    val ringStrokeOuter = remember { Stroke(width = 1.8f) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val targetDashStroke = remember(dashEffect) { Stroke(width = 1.4f, pathEffect = dashEffect) }
    val polyStroke = remember { Stroke(width = 2.6f, cap = StrokeCap.Round) }
    val angles = remember { DoubleArray(6) { i -> -PI / 2.0 + i * (PI / 3.0) } }
    val values = remember { FloatArray(6) }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxRadius = (minOf(size.width, size.height) * 0.42f).coerceAtLeast(10f)

            // Radial spokes
            for (i in 0..5) {
                drawLine(
                    color = axisColor,
                    start = Offset(cx, cy),
                    end = Offset(cx + (cos(angles[i]) * maxRadius).toFloat(), cy + (sin(angles[i]) * maxRadius).toFloat()),
                    strokeWidth = 1.15f
                )
            }

            if (!hasData) {
                // Clean outer 100% boundary
                ringPath.reset()
                for (i in 0..5) {
                    val px = cx + (cos(angles[i]) * maxRadius).toFloat()
                    val py = cy + (sin(angles[i]) * maxRadius).toFloat()
                    if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                }
                ringPath.close()
                drawPath(ringPath, color = outerGridColor, style = ringStrokeOuter)

                // Dashed 50% and 85% target polygon rings
                ringPath.reset()
                val r50 = maxRadius * 0.50f
                for (i in 0..5) {
                    val px = cx + (cos(angles[i]) * r50).toFloat()
                    val py = cy + (sin(angles[i]) * r50).toFloat()
                    if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                }
                ringPath.close()
                drawPath(ringPath, color = target50Color, style = targetDashStroke)

                ringPath.reset()
                val r85 = maxRadius * 0.85f
                for (i in 0..5) {
                    val px = cx + (cos(angles[i]) * r85).toFloat()
                    val py = cy + (sin(angles[i]) * r85).toFloat()
                    if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                }
                ringPath.close()
                drawPath(ringPath, color = target85Color, style = targetDashStroke)

                // Single quiet neutral origin pulse dot (no rainbow center stack)
                val origin = Offset(cx, cy)
                drawCircle(color = neutralMuted.copy(alpha = 0.22f * idlePulse), radius = 10f + 4f * idlePulse, center = origin)
                drawCircle(color = neutralDotCore.copy(alpha = 0.45f + 0.35f * idlePulse), radius = 3.2f, center = origin)
            } else {
                for (level in 1..4) {
                    val r = maxRadius * (level / 4f)
                    ringPath.reset()
                    for (i in 0..5) {
                        val px = cx + (cos(angles[i]) * r).toFloat()
                        val py = cy + (sin(angles[i]) * r).toFloat()
                        if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                    }
                    ringPath.close()
                    drawPath(ringPath, color = if (level == 4) outerGridColor else gridColor, style = if (level == 4) ringStrokeOuter else ringStrokeInner)
                }

                values[0] = v0.coerceAtLeast(0.06f)
                values[1] = v1.coerceAtLeast(0.06f)
                values[2] = v2.coerceAtLeast(0.06f)
                values[3] = v3.coerceAtLeast(0.06f)
                values[4] = v4.coerceAtLeast(0.06f)
                values[5] = v5.coerceAtLeast(0.06f)

                polygonPath.reset()
                for (i in 0..5) {
                    val r = maxRadius * values[i]
                    val px = cx + (cos(angles[i]) * r).toFloat()
                    val py = cy + (sin(angles[i]) * r).toFloat()
                    if (i == 0) polygonPath.moveTo(px, py) else polygonPath.lineTo(px, py)
                }
                polygonPath.close()

                drawPath(polygonPath, color = fillPrimaryAlpha)
                drawPath(polygonPath, color = fillPrimary, style = polyStroke)

                for (i in 0..5) {
                    val r = maxRadius * values[i]
                    val px = cx + (cos(angles[i]) * r).toFloat()
                    val py = cy + (sin(angles[i]) * r).toFloat()
                    drawCircle(color = accentHaloColors[i], radius = 8.5f, center = Offset(px, py))
                    drawCircle(color = accentColors[i], radius = 4.4f, center = Offset(px, py))
                }
            }
        }

        if (!hasData) {
            Text(
                text = if (isSpanish) "Sin datos" else "No data",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    letterSpacing = 0.4.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.padding(top = 34.dp)
            )
        }
    }
}

/**
 * Precision radial progress dial with 20 pre-allocated tick marks (4 major at 0/25/50/75%),
 * smooth round arc cap, and tabular percentage readout.
 */
@Composable
fun ScoreProgressRing(
    percent: Double,
    accentColor: Color,
    modifier: Modifier = Modifier,
    ringSize: Dp = 112.dp,
    strokeWidth: Dp = 9.dp,
    subtitle: String? = null
) {
    val animated by animateFloatAsState(
        targetValue = (percent / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "ring_progress"
    )
    val outline = MaterialTheme.colorScheme.outline
    val trackColor = remember(outline) { outline.copy(alpha = 0.42f) }
    val minorTickColor = remember(outline) { outline.copy(alpha = 0.34f) }
    val majorTickColor = remember(outline) { outline.copy(alpha = 0.72f) }
    val localDensity = LocalDensity.current
    val strokePx = remember(strokeWidth, localDensity) { with(localDensity) { strokeWidth.toPx() } }
    val arcStroke = remember(strokePx) { Stroke(strokePx, cap = StrokeCap.Round) }
    val displayValue = percent.roundToInt().coerceIn(0, 100)

    Box(modifier = modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerRadius = minOf(cx, cy)
                    val tickGap = 3f * density
                    val minorLen = 3.2f * density
                    val majorLen = 6.2f * density

                    val tickCoords = FloatArray(DIAL_TICK_COUNT * 4)
                    for (i in 0 until DIAL_TICK_COUNT) {
                        val angle = -PI / 2.0 + i * (2.0 * PI / DIAL_TICK_COUNT)
                        val cosA = cos(angle).toFloat()
                        val sinA = sin(angle).toFloat()
                        val isMajor = (i % 5 == 0)
                        val rOut = outerRadius - 0.5f * density
                        val rIn = rOut - (if (isMajor) majorLen else minorLen)
                        val base = i * 4
                        tickCoords[base] = cx + cosA * rIn
                        tickCoords[base + 1] = cy + sinA * rIn
                        tickCoords[base + 2] = cx + cosA * rOut
                        tickCoords[base + 3] = cy + sinA * rOut
                    }

                    val ringInset = strokePx / 2f + majorLen + tickGap
                    val arcSize = Size(
                        (size.width - ringInset * 2f).coerceAtLeast(10f),
                        (size.height - ringInset * 2f).coerceAtLeast(10f)
                    )
                    val arcTopLeft = Offset(ringInset, ringInset)
                    val minorStrokeW = 1.0f * density
                    val majorStrokeW = 1.6f * density

                    onDrawBehind {
                        // 20 precision dial ticks (4 major at 0/25/50/75%)
                        for (i in 0 until DIAL_TICK_COUNT) {
                            val isMajor = (i % 5 == 0)
                            val base = i * 4
                            drawLine(
                                color = if (isMajor) majorTickColor else minorTickColor,
                                start = Offset(tickCoords[base], tickCoords[base + 1]),
                                end = Offset(tickCoords[base + 2], tickCoords[base + 3]),
                                strokeWidth = if (isMajor) majorStrokeW else minorStrokeW,
                                cap = StrokeCap.Round
                            )
                        }

                        drawArc(trackColor, 0f, 360f, false, arcTopLeft, arcSize, style = arcStroke)
                        if (animated > 0.002f) {
                            drawArc(accentColor, -90f, 360f * animated, false, arcTopLeft, arcSize, style = arcStroke)
                        }
                    }
                }
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$displayValue%",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (ringSize >= 100.dp) 24.sp else 16.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = accentColor
                )
            }
        }
    }
}
