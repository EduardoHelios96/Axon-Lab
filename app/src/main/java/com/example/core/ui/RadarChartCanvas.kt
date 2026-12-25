package com.example.core.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.engine.CognitiveDomain
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 6-axis hexagonal native Compose Canvas radar chart (zero allocations inside DrawScope).
 */
@Composable
fun CognitiveRadarChart(
    domainScores: Map<CognitiveDomain, Double>,
    modifier: Modifier = Modifier
) {
    val domains = remember { CognitiveDomain.entries }
    val v0 by animateFloatAsState(((domainScores[domains[0]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r0")
    val v1 by animateFloatAsState(((domainScores[domains[1]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r1")
    val v2 by animateFloatAsState(((domainScores[domains[2]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r2")
    val v3 by animateFloatAsState(((domainScores[domains[3]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r3")
    val v4 by animateFloatAsState(((domainScores[domains[4]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r4")
    val v5 by animateFloatAsState(((domainScores[domains[5]] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "r5")

    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val axisColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.70f)
    val fillPrimary = MaterialTheme.colorScheme.primary
    val accentColors = remember { domains.map { Color(it.accentHex) } }
    val polygonPath = remember { Path() }
    val ringPath = remember { Path() }
    val angles = remember {
        DoubleArray(6) { i -> -PI / 2.0 + i * (PI / 3.0) }
    }
    val values = remember { FloatArray(6) }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxRadius = (minOf(size.width, size.height) * 0.41f).coerceAtLeast(10f)

        for (level in 1..4) {
            val r = maxRadius * (level / 4f)
            ringPath.reset()
            for (i in 0..5) {
                val px = cx + (cos(angles[i]) * r).toFloat()
                val py = cy + (sin(angles[i]) * r).toFloat()
                if (i == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
            }
            ringPath.close()
            drawPath(ringPath, color = gridColor, style = Stroke(width = if (level == 4) 2f else 1.2f))
        }

        for (i in 0..5) {
            drawLine(
                color = axisColor,
                start = Offset(cx, cy),
                end = Offset(cx + (cos(angles[i]) * maxRadius).toFloat(), cy + (sin(angles[i]) * maxRadius).toFloat()),
                strokeWidth = 1.3f
            )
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

        drawPath(polygonPath, color = fillPrimary.copy(alpha = 0.22f))
        drawPath(polygonPath, color = fillPrimary, style = Stroke(width = 2.8f, cap = StrokeCap.Round))

        for (i in 0..5) {
            val r = maxRadius * values[i]
            val px = cx + (cos(angles[i]) * r).toFloat()
            val py = cy + (sin(angles[i]) * r).toFloat()
            drawCircle(color = accentColors[i].copy(alpha = 0.30f), radius = 9f, center = Offset(px, py))
            drawCircle(color = accentColors[i], radius = 4.6f, center = Offset(px, py))
        }
    }
}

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
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val displayValue = percent.roundToInt().coerceIn(0, 100)

    Box(modifier = modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(trackColor, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(strokePx, cap = StrokeCap.Round))
            drawArc(accentColor, -90f, 360f * animated, false, Offset(inset, inset), arcSize, style = Stroke(strokePx, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$displayValue%",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (ringSize >= 100.dp) 26.sp else 16.sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accentColor)
            }
        }
    }
}
