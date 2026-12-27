package com.example.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.core.engine.AxonRank
import com.example.core.engine.CognitiveDomain
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabAmber
import com.example.ui.theme.LabAquaTeal
import com.example.ui.theme.LabCoral
import com.example.ui.theme.LabCyan
import com.example.ui.theme.LabEmerald
import com.example.ui.theme.LabViolet
import com.example.ui.theme.LocalOledMode
import com.example.ui.theme.NavBarHairline
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val BRAIN_ASPECT = 1.32f
private const val INTRA_LINK_COUNT = 51
private const val ARCUATE_SAMPLES = 56
private const val FOLIA_COUNT = 5

private data class CorticalZoneSpec(
    val domain: CognitiveDomain,
    val code: String,
    val normX: Float,
    val normY: Float,
    val tooltipEs: String,
    val tooltipEn: String,
    val color: Color
)

private data class MeshNode(
    val normX: Float,
    val normY: Float,
    val zoneIdx: Int,
    val radiusScale: Float
)

/**
 * Holo-Connectome lateral-view neuro-anatomical brain rendered in pure Compose Canvas.
 *
 * Uses density-scaled strokes/radii, Offscreen compositing for accurate BlendMode.Screen
 * volumetric lobe blending, lifecycle-paused ticks on ON_STOP, and remember + drawWithCache
 * so zero heap allocations occur inside onDrawBehind at 120Hz.
 * Visualizes literature-associated networks — NOT live brain scans or IQ claims.
 */
@Composable
fun BrainEvolutionView(
    domainScores: Map<CognitiveDomain, Double>,
    rank: AxonRank,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    // Zone indices: 0=WM, 1=INH, 2=SPD, 3=QNT, 4=SWI, 5=VIS (matches 3x2 grid order)
    val zones = remember {
        listOf(
            CorticalZoneSpec(
                CognitiveDomain.WORKING_MEMORY, "WM", 0.25f, 0.33f,
                "dlPFC · N-Back Espacial (Memoria de trabajo)",
                "dlPFC · Spatial N-Back (Working memory)", LabCyan
            ),
            CorticalZoneSpec(
                CognitiveDomain.INHIBITORY_CONTROL, "INH", 0.43f, 0.22f,
                "ACC / Medial-Frontal · Flanker/Stroop (Inhibición)",
                "ACC / Medial-Frontal · Flanker/Stroop (Inhibition)", LabEmerald
            ),
            CorticalZoneSpec(
                CognitiveDomain.PROCESSING_SPEED, "SPD", 0.80f, 0.45f,
                "Occipito-Parietal · Speed Scan (UFOV)",
                "Occipito-Parietal · Speed Scan (UFOV)", LabAmber
            ),
            CorticalZoneSpec(
                CognitiveDomain.NUMERICAL_AGILITY, "QNT", 0.59f, 0.22f,
                "IPS · Quant-Pulse (Surco intraparietal)",
                "IPS · Quant-Pulse (Intraparietal sulcus)", LabCoral
            ),
            CorticalZoneSpec(
                CognitiveDomain.COGNITIVE_FLEXIBILITY, "SWI", 0.30f, 0.53f,
                "vlPFC / Temporal · Task-Switch (Flexibilidad)",
                "vlPFC / Temporal · Task-Switch (Set-shifting)", LabViolet
            ),
            CorticalZoneSpec(
                CognitiveDomain.VISUOSPATIAL_MEMORY, "VIS", 0.69f, 0.35f,
                "Parietal Posterior · Corsi-Span (Visoespacial)",
                "Posterior Parietal · Corsi-Span (Visuospatial)", LabAquaTeal
            )
        )
    }

    var selectedZone by remember { mutableStateOf<CorticalZoneSpec?>(null) }

    val animSpec = remember { spring<Float>(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow) }
    val wmLevel by animateFloatAsState(((domainScores[CognitiveDomain.WORKING_MEMORY] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), animSpec, label = "hc_wm")
    val inhLevel by animateFloatAsState(((domainScores[CognitiveDomain.INHIBITORY_CONTROL] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), animSpec, label = "hc_inh")
    val spdLevel by animateFloatAsState(((domainScores[CognitiveDomain.PROCESSING_SPEED] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), animSpec, label = "hc_spd")
    val qntLevel by animateFloatAsState(((domainScores[CognitiveDomain.NUMERICAL_AGILITY] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), animSpec, label = "hc_qnt")
    val swiLevel by animateFloatAsState(((domainScores[CognitiveDomain.COGNITIVE_FLEXIBILITY] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), animSpec, label = "hc_swi")
    val visLevel by animateFloatAsState(((domainScores[CognitiveDomain.VISUOSPATIAL_MEMORY] ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), animSpec, label = "hc_vis")

    val hasAnyActivity = remember(domainScores) {
        domainScores.values.any { it > 0.0 }
    }

    // Lifecycle-aware infinite animation ticks (paused cleanly on ON_STOP)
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

    val pulse: Float
    val travel: Float
    val scanY: Float
    if (isLifecycleActive) {
        val inf = rememberInfiniteTransition(label = "holo_connectome")
        val pAnim by inf.animateFloat(
            initialValue = if (hasAnyActivity) 0.78f else 0.70f,
            targetValue = if (hasAnyActivity) 1.0f else 0.88f,
            animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "lobe_pulse"
        )
        val tAnim by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(if (hasAnyActivity) 3600 else 6400, easing = LinearEasing), RepeatMode.Restart),
            label = "arcuate_travel"
        )
        val sAnim by inf.animateFloat(
            initialValue = 0.06f,
            targetValue = 0.94f,
            animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
            label = "holo_scan"
        )
        pulse = pAnim
        travel = tAnim
        scanY = sAnim
    } else {
        pulse = 0.82f
        travel = 0f
        scanY = 0.50f
    }

    // Pre-allocated Paths & level buffer (zero per-frame heap allocations)
    val cortexPath = remember { Path() }
    val cerebellumPath = remember { Path() }
    val foliaPath = remember { Path() }
    val brainstemPath = remember { Path() }
    val brainstemTractsPath = remember { Path() }
    val majorFissuresPath = remember { Path() }
    val gyriPath = remember { Path() }
    val specularPath = remember { Path() }
    val levels = remember { FloatArray(6) }

    val grooveColor = remember { Color(0xFF030712).copy(alpha = 0.90f) }
    val foliaGrooveColor = remember { Color(0xFF030712).copy(alpha = 0.52f) }
    val foliaRidgeColor = remember { LabCyan.copy(alpha = 0.14f) }
    val ridgeCyan = remember { LabCyan.copy(alpha = 0.16f) }
    val ridgeCyanMajor = remember { LabCyan.copy(alpha = 0.24f) }
    val outlineCyan = remember { LabCyan.copy(alpha = 0.80f) }
    val holoRimOuter = remember { LabCyan.copy(alpha = 0.11f) }
    val holoRimMid = remember { LabCyan.copy(alpha = 0.22f) }
    val scanTint = remember { LabCyan.copy(alpha = 0.10f) }
    val coreWhite = remember { Color(0xFFF0F9FF) }
    val deepBase = remember { Color(0xFF061022) }
    val midBase = remember { Color(0xFF0E2142) }
    val abyssBase = remember { Color(0xFF020611) }

    // 38 organic S-curve & looping sulci/gyri (cubicTo) + 4 major fissure curves = 42 total (zero straight segments)
    val gyriSegments = remember {
        arrayOf(
            // Frontal lobe — anterior pole & orbital curls (9)
            floatArrayOf(0.14f, 0.42f, 0.14f, 0.33f, 0.21f, 0.38f, 0.22f, 0.29f),
            floatArrayOf(0.15f, 0.31f, 0.19f, 0.24f, 0.23f, 0.32f, 0.27f, 0.22f),
            floatArrayOf(0.15f, 0.47f, 0.20f, 0.41f, 0.24f, 0.47f, 0.29f, 0.38f),
            floatArrayOf(0.20f, 0.24f, 0.25f, 0.17f, 0.30f, 0.26f, 0.35f, 0.17f),
            floatArrayOf(0.23f, 0.35f, 0.29f, 0.28f, 0.33f, 0.37f, 0.38f, 0.28f),
            floatArrayOf(0.28f, 0.26f, 0.33f, 0.21f, 0.35f, 0.29f, 0.40f, 0.20f),
            floatArrayOf(0.19f, 0.39f, 0.23f, 0.33f, 0.27f, 0.39f, 0.32f, 0.31f),
            floatArrayOf(0.23f, 0.45f, 0.28f, 0.39f, 0.32f, 0.46f, 0.37f, 0.37f),
            floatArrayOf(0.13f, 0.45f, 0.18f, 0.51f, 0.21f, 0.45f, 0.25f, 0.51f),
            // Precentral / medial-frontal vertical sinuous meanders (6)
            floatArrayOf(0.35f, 0.15f, 0.40f, 0.19f, 0.35f, 0.28f, 0.42f, 0.30f),
            floatArrayOf(0.41f, 0.12f, 0.46f, 0.19f, 0.39f, 0.27f, 0.45f, 0.33f),
            floatArrayOf(0.37f, 0.33f, 0.42f, 0.35f, 0.37f, 0.43f, 0.43f, 0.44f),
            floatArrayOf(0.42f, 0.36f, 0.46f, 0.39f, 0.42f, 0.46f, 0.48f, 0.46f),
            floatArrayOf(0.32f, 0.19f, 0.36f, 0.13f, 0.39f, 0.20f, 0.43f, 0.14f),
            floatArrayOf(0.46f, 0.21f, 0.50f, 0.26f, 0.45f, 0.33f, 0.50f, 0.36f),
            // Parietal crown & supramarginal loops (10)
            floatArrayOf(0.50f, 0.12f, 0.56f, 0.18f, 0.48f, 0.27f, 0.54f, 0.32f),
            floatArrayOf(0.55f, 0.13f, 0.60f, 0.19f, 0.56f, 0.26f, 0.62f, 0.28f),
            floatArrayOf(0.59f, 0.16f, 0.65f, 0.13f, 0.67f, 0.22f, 0.72f, 0.19f),
            floatArrayOf(0.51f, 0.27f, 0.57f, 0.23f, 0.58f, 0.34f, 0.64f, 0.30f),
            floatArrayOf(0.56f, 0.34f, 0.62f, 0.30f, 0.64f, 0.39f, 0.70f, 0.34f),
            floatArrayOf(0.62f, 0.25f, 0.67f, 0.22f, 0.69f, 0.31f, 0.75f, 0.27f),
            floatArrayOf(0.66f, 0.20f, 0.71f, 0.26f, 0.74f, 0.21f, 0.78f, 0.28f),
            floatArrayOf(0.54f, 0.41f, 0.60f, 0.36f, 0.63f, 0.44f, 0.69f, 0.38f),
            floatArrayOf(0.61f, 0.44f, 0.66f, 0.39f, 0.70f, 0.46f, 0.75f, 0.40f),
            floatArrayOf(0.49f, 0.38f, 0.53f, 0.32f, 0.56f, 0.41f, 0.60f, 0.36f),
            // Occipital lobe curving fan folds (6)
            floatArrayOf(0.73f, 0.30f, 0.78f, 0.27f, 0.80f, 0.36f, 0.85f, 0.34f),
            floatArrayOf(0.72f, 0.38f, 0.78f, 0.34f, 0.81f, 0.43f, 0.87f, 0.40f),
            floatArrayOf(0.74f, 0.46f, 0.79f, 0.42f, 0.82f, 0.50f, 0.88f, 0.47f),
            floatArrayOf(0.71f, 0.52f, 0.76f, 0.48f, 0.79f, 0.56f, 0.85f, 0.53f),
            floatArrayOf(0.68f, 0.57f, 0.73f, 0.53f, 0.77f, 0.60f, 0.82f, 0.56f),
            floatArrayOf(0.77f, 0.24f, 0.82f, 0.28f, 0.83f, 0.34f, 0.87f, 0.36f),
            // Temporal lobe sinuous horizontal gyri hugging the undercut (7)
            floatArrayOf(0.26f, 0.55f, 0.34f, 0.50f, 0.41f, 0.58f, 0.49f, 0.51f),
            floatArrayOf(0.48f, 0.52f, 0.54f, 0.46f, 0.60f, 0.53f, 0.66f, 0.47f),
            floatArrayOf(0.29f, 0.60f, 0.37f, 0.55f, 0.44f, 0.63f, 0.53f, 0.56f),
            floatArrayOf(0.51f, 0.57f, 0.57f, 0.51f, 0.63f, 0.58f, 0.68f, 0.52f),
            floatArrayOf(0.33f, 0.65f, 0.41f, 0.60f, 0.48f, 0.67f, 0.57f, 0.60f),
            floatArrayOf(0.38f, 0.67f, 0.45f, 0.63f, 0.52f, 0.68f, 0.59f, 0.62f),
            floatArrayOf(0.61f, 0.51f, 0.65f, 0.46f, 0.69f, 0.52f, 0.72f, 0.46f)
        )
    }

    // 42 organically clustered neural nodes inside the 6 cortical lobes (7 per domain)
    val meshNodes = remember {
        arrayOf(
            // WM (0..6)
            MeshNode(0.17f, 0.38f, 0, 0.90f), MeshNode(0.21f, 0.28f, 0, 0.95f), MeshNode(0.25f, 0.33f, 0, 1.40f),
            MeshNode(0.29f, 0.24f, 0, 0.85f), MeshNode(0.32f, 0.34f, 0, 0.95f), MeshNode(0.19f, 0.45f, 0, 0.80f),
            MeshNode(0.28f, 0.41f, 0, 0.88f),
            // INH (7..13)
            MeshNode(0.36f, 0.19f, 1, 0.88f), MeshNode(0.41f, 0.15f, 1, 0.85f), MeshNode(0.43f, 0.22f, 1, 1.40f),
            MeshNode(0.47f, 0.18f, 1, 0.88f), MeshNode(0.39f, 0.29f, 1, 0.92f), MeshNode(0.46f, 0.29f, 1, 0.85f),
            MeshNode(0.43f, 0.37f, 1, 0.88f),
            // SPD (14..20)
            MeshNode(0.75f, 0.37f, 2, 0.88f), MeshNode(0.81f, 0.34f, 2, 0.85f), MeshNode(0.80f, 0.45f, 2, 1.40f),
            MeshNode(0.85f, 0.43f, 2, 0.85f), MeshNode(0.75f, 0.51f, 2, 0.92f), MeshNode(0.83f, 0.52f, 2, 0.82f),
            MeshNode(0.72f, 0.56f, 2, 0.78f),
            // QNT (21..27)
            MeshNode(0.52f, 0.16f, 3, 0.85f), MeshNode(0.57f, 0.14f, 3, 0.88f), MeshNode(0.59f, 0.22f, 3, 1.40f),
            MeshNode(0.64f, 0.17f, 3, 0.85f), MeshNode(0.54f, 0.28f, 3, 0.90f), MeshNode(0.62f, 0.29f, 3, 0.86f),
            MeshNode(0.57f, 0.36f, 3, 0.82f),
            // SWI (28..34)
            MeshNode(0.24f, 0.51f, 4, 0.88f), MeshNode(0.30f, 0.53f, 4, 1.40f), MeshNode(0.36f, 0.47f, 4, 0.90f),
            MeshNode(0.37f, 0.58f, 4, 0.85f), MeshNode(0.45f, 0.54f, 4, 0.94f), MeshNode(0.47f, 0.62f, 4, 0.82f),
            MeshNode(0.54f, 0.55f, 4, 0.84f),
            // VIS (35..41)
            MeshNode(0.67f, 0.25f, 5, 0.88f), MeshNode(0.73f, 0.25f, 5, 0.85f), MeshNode(0.69f, 0.35f, 5, 1.40f),
            MeshNode(0.64f, 0.40f, 5, 0.90f), MeshNode(0.71f, 0.43f, 5, 0.86f), MeshNode(0.63f, 0.48f, 5, 0.82f),
            MeshNode(0.69f, 0.29f, 5, 0.80f)
        )
    }

    // 51 intra-lobe links (indices 0..50) + 12 inter-lobe white-matter association tracts (51..62)
    val meshLinks = remember {
        arrayOf(
            // WM intra (10)
            intArrayOf(0, 1), intArrayOf(1, 2), intArrayOf(0, 2), intArrayOf(2, 3), intArrayOf(2, 4),
            intArrayOf(0, 5), intArrayOf(5, 6), intArrayOf(2, 6), intArrayOf(3, 4), intArrayOf(1, 3),
            // INH intra (9)
            intArrayOf(7, 8), intArrayOf(8, 9), intArrayOf(7, 9), intArrayOf(9, 10), intArrayOf(9, 11),
            intArrayOf(11, 12), intArrayOf(9, 13), intArrayOf(12, 13), intArrayOf(10, 12),
            // SPD intra (8)
            intArrayOf(14, 15), intArrayOf(14, 16), intArrayOf(15, 17), intArrayOf(16, 17),
            intArrayOf(16, 18), intArrayOf(16, 19), intArrayOf(18, 20), intArrayOf(17, 19),
            // QNT intra (8)
            intArrayOf(21, 22), intArrayOf(21, 23), intArrayOf(22, 23), intArrayOf(23, 24),
            intArrayOf(23, 25), intArrayOf(25, 26), intArrayOf(23, 27), intArrayOf(26, 27),
            // SWI intra (8)
            intArrayOf(28, 29), intArrayOf(29, 30), intArrayOf(29, 31), intArrayOf(30, 32),
            intArrayOf(31, 32), intArrayOf(32, 33), intArrayOf(32, 34), intArrayOf(33, 34),
            // VIS intra (8)
            intArrayOf(35, 36), intArrayOf(35, 37), intArrayOf(36, 41), intArrayOf(37, 38),
            intArrayOf(37, 39), intArrayOf(38, 40), intArrayOf(39, 40), intArrayOf(37, 41),
            // Inter-lobe white-matter association tracts (12, unlocked progressively by rank)
            intArrayOf(2, 9), intArrayOf(2, 29), intArrayOf(9, 23), intArrayOf(23, 37),
            intArrayOf(37, 16), intArrayOf(30, 13), intArrayOf(34, 40), intArrayOf(4, 11),
            intArrayOf(26, 38), intArrayOf(18, 40), intArrayOf(3, 7), intArrayOf(24, 35)
        )
    }

    // Main arcuate fasciculus waypoints anchored directly across the 6 domain hubs
    // WM -> INH -> QNT -> VIS -> SPD -> SWI loop
    val arcuateWaypoints = remember {
        arrayOf(
            floatArrayOf(0.25f, 0.33f),
            floatArrayOf(0.43f, 0.22f),
            floatArrayOf(0.59f, 0.22f),
            floatArrayOf(0.69f, 0.35f),
            floatArrayOf(0.80f, 0.45f),
            floatArrayOf(0.58f, 0.54f),
            floatArrayOf(0.42f, 0.55f),
            floatArrayOf(0.30f, 0.53f)
        )
    }

    // Secondary cortico-cortical pulse curves connecting key hub pairs (zoneA -> zoneB)
    val tractPairs = remember {
        arrayOf(
            intArrayOf(0, 4), // WM <-> SWI
            intArrayOf(1, 5), // INH <-> VIS
            intArrayOf(3, 2)  // QNT <-> SPD
        )
    }

    val activeInterLobe = (4 + rank.ordinal * 2).coerceAtMost(meshLinks.size - INTRA_LINK_COUNT)
    val visibleLinkCount = INTRA_LINK_COUNT + activeInterLobe

    val descText = if (isSpanish) {
        "Mapa holo-conectoma lateral de redes cognitivas asociadas. Toca una región para ver detalles."
    } else {
        "Lateral holo-connectome map of associated cognitive networks. Tap a region for details."
    }

    val row1 = remember(zones) { zones.subList(0, 3) }
    val row2 = remember(zones) { zones.subList(3, 6) }
    val isOled = LocalOledMode.current

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .semantics { contentDescription = descText }
                .testTag("brain_evolution_canvas")
                .pointerInput(zones) {
                    detectTapGestures { tap ->
                        val cw = size.width.toFloat()
                        val ch = size.height.toFloat()
                        val drawH = minOf(ch, cw / BRAIN_ASPECT)
                        val drawW = drawH * BRAIN_ASPECT
                        val ox = (cw - drawW) * 0.5f
                        val oy = (ch - drawH) * 0.5f
                        var nearest: CorticalZoneSpec? = null
                        var bestDist = 48.dp.toPx()
                        for (z in zones) {
                            val d = hypot(tap.x - (ox + z.normX * drawW), tap.y - (oy + z.normY * drawH))
                            if (d < bestDist) {
                                bestDist = d
                                nearest = z
                            }
                        }
                        selectedZone = if (nearest == selectedZone) null else nearest
                    }
                }
        ) {
            val rankColor = Color(rank.colorHex)
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val dp = density
                        val cw = size.width
                        val ch = size.height
                        val drawH = minOf(ch, cw / BRAIN_ASPECT)
                        val drawW = drawH * BRAIN_ASPECT
                        val ox = (cw - drawW) * 0.5f
                        val oy = (ch - drawH) * 0.5f

                        fun px(nx: Float) = ox + nx * drawW
                        fun py(ny: Float) = oy + ny * drawH

                        val haloCenter = Offset(px(0.50f), py(0.43f))
                        val haloRadius = drawW * 0.56f
                        val haloBrush = Brush.radialGradient(
                            colors = listOf(rankColor.copy(alpha = 0.20f), LabCyan.copy(alpha = 0.06f), Color.Transparent),
                            center = haloCenter,
                            radius = haloRadius
                        )
                        val cortexFillBrush = Brush.radialGradient(
                            colors = listOf(midBase.copy(alpha = 0.94f), deepBase.copy(alpha = 0.96f), abyssBase.copy(alpha = 0.98f)),
                            center = Offset(px(0.46f), py(0.36f)),
                            radius = drawW * 0.49f
                        )
                        val brainstemFillBrush = Brush.verticalGradient(
                            colors = listOf(
                                midBase.copy(alpha = 0.88f),
                                deepBase.copy(alpha = 0.94f),
                                abyssBase.copy(alpha = 0.72f)
                            ),
                            startY = py(0.64f),
                            endY = py(0.97f)
                        )
                        val cerebellumFillBrush = Brush.radialGradient(
                            colors = listOf(midBase.copy(alpha = 0.90f), abyssBase.copy(alpha = 0.96f)),
                            center = Offset(px(0.71f), py(0.71f)),
                            radius = drawW * 0.19f
                        )

                        // 1) Smooth, bulbous lateral cortex silhouette
                        cortexPath.reset()
                        cortexPath.moveTo(px(0.10f), py(0.43f))
                        cortexPath.cubicTo(px(0.09f), py(0.28f), px(0.18f), py(0.15f), px(0.33f), py(0.11f))
                        cortexPath.cubicTo(px(0.47f), py(0.06f), px(0.63f), py(0.08f), px(0.75f), py(0.18f))
                        cortexPath.cubicTo(px(0.84f), py(0.26f), px(0.91f), py(0.37f), px(0.90f), py(0.48f))
                        cortexPath.cubicTo(px(0.89f), py(0.57f), px(0.82f), py(0.63f), px(0.69f), py(0.60f))
                        cortexPath.cubicTo(px(0.63f), py(0.65f), px(0.52f), py(0.69f), px(0.40f), py(0.68f))
                        cortexPath.cubicTo(px(0.29f), py(0.67f), px(0.22f), py(0.61f), px(0.23f), py(0.54f))
                        cortexPath.cubicTo(px(0.24f), py(0.50f), px(0.19f), py(0.55f), px(0.14f), py(0.52f))
                        cortexPath.cubicTo(px(0.10f), py(0.49f), px(0.10f), py(0.46f), px(0.10f), py(0.43f))
                        cortexPath.close()

                        specularPath.reset()
                        specularPath.moveTo(px(0.16f), py(0.29f))
                        specularPath.cubicTo(px(0.28f), py(0.12f), px(0.55f), py(0.08f), px(0.73f), py(0.19f))

                        // 2) Smoothly tapered anatomical brainstem (rounded pons bulge -> graceful medulla taper)
                        brainstemPath.reset()
                        brainstemPath.moveTo(px(0.495f), py(0.635f))
                        brainstemPath.cubicTo(px(0.448f), py(0.695f), px(0.456f), py(0.778f), px(0.508f), py(0.822f))
                        brainstemPath.cubicTo(px(0.534f), py(0.858f), px(0.546f), py(0.916f), px(0.562f), py(0.958f))
                        brainstemPath.cubicTo(px(0.576f), py(0.978f), px(0.606f), py(0.974f), px(0.616f), py(0.950f))
                        brainstemPath.cubicTo(px(0.610f), py(0.892f), px(0.594f), py(0.818f), px(0.606f), py(0.742f))
                        brainstemPath.cubicTo(px(0.614f), py(0.688f), px(0.584f), py(0.642f), px(0.545f), py(0.635f))
                        brainstemPath.cubicTo(px(0.526f), py(0.632f), px(0.510f), py(0.633f), px(0.495f), py(0.635f))
                        brainstemPath.close()

                        brainstemTractsPath.reset()
                        brainstemTractsPath.moveTo(px(0.522f), py(0.665f))
                        brainstemTractsPath.cubicTo(px(0.502f), py(0.748f), px(0.544f), py(0.848f), px(0.578f), py(0.946f))
                        brainstemTractsPath.moveTo(px(0.570f), py(0.672f))
                        brainstemTractsPath.cubicTo(px(0.556f), py(0.758f), px(0.582f), py(0.848f), px(0.600f), py(0.938f))

                        // 3) Plump cerebellum + 5 delicate curved horizontal folia striations (14% alpha)
                        cerebellumPath.reset()
                        cerebellumPath.moveTo(px(0.58f), py(0.65f))
                        cerebellumPath.cubicTo(px(0.61f), py(0.82f), px(0.78f), py(0.85f), px(0.84f), py(0.71f))
                        cerebellumPath.cubicTo(px(0.85f), py(0.62f), px(0.76f), py(0.58f), px(0.66f), py(0.60f))
                        cerebellumPath.cubicTo(px(0.62f), py(0.61f), px(0.59f), py(0.62f), px(0.58f), py(0.65f))
                        cerebellumPath.close()

                        foliaPath.reset()
                        for (f in 0 until FOLIA_COUNT) {
                            val t = (f + 0.5f) / FOLIA_COUNT.toFloat()
                            val fy = 0.626f + t * 0.162f
                            val inset = (t - 0.48f) * (t - 0.48f) * 0.11f
                            val lx = 0.606f + inset
                            val rx = 0.824f - inset * 1.15f
                            foliaPath.moveTo(px(lx), py(fy))
                            foliaPath.cubicTo(
                                px(lx + (rx - lx) * 0.34f), py(fy + 0.020f),
                                px(lx + (rx - lx) * 0.70f), py(fy + 0.015f),
                                px(rx), py(fy - 0.009f)
                            )
                        }

                        // 4) 38 organic S-curve/looping sulci/gyri + 4 major fissures
                        gyriPath.reset()
                        for (seg in gyriSegments) {
                            gyriPath.moveTo(px(seg[0]), py(seg[1]))
                            gyriPath.cubicTo(px(seg[2]), py(seg[3]), px(seg[4]), py(seg[5]), px(seg[6]), py(seg[7]))
                        }

                        majorFissuresPath.reset()
                        majorFissuresPath.moveTo(px(0.23f), py(0.54f))
                        majorFissuresPath.cubicTo(px(0.32f), py(0.49f), px(0.46f), py(0.48f), px(0.60f), py(0.43f))
                        majorFissuresPath.moveTo(px(0.35f), py(0.49f))
                        majorFissuresPath.cubicTo(px(0.34f), py(0.44f), px(0.31f), py(0.41f), px(0.29f), py(0.39f))
                        majorFissuresPath.moveTo(px(0.48f), py(0.09f))
                        majorFissuresPath.cubicTo(px(0.46f), py(0.21f), px(0.50f), py(0.34f), px(0.44f), py(0.46f))
                        majorFissuresPath.moveTo(px(0.74f), py(0.18f))
                        majorFissuresPath.cubicTo(px(0.70f), py(0.26f), px(0.73f), py(0.34f), px(0.68f), py(0.42f))

                        // Density-scaled strokes
                        val rimOuterStroke = Stroke(width = 9.0f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val rimMidStroke = Stroke(width = 3.8f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val outlineStroke = Stroke(width = 1.3f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val specularStroke = Stroke(width = 1.0f * dp, cap = StrokeCap.Round)
                        val stemStroke = Stroke(width = 1.1f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val stemTractStroke = Stroke(width = 0.7f * dp, cap = StrokeCap.Round)
                        val foliaGrooveStroke = Stroke(width = 1.3f * dp, cap = StrokeCap.Round)
                        val foliaRidgeStroke = Stroke(width = 0.75f * dp, cap = StrokeCap.Round)
                        val gyriGrooveStroke = Stroke(width = 2.8f * dp, cap = StrokeCap.Round)
                        val gyriRidgeStroke = Stroke(width = 0.85f * dp, cap = StrokeCap.Round)
                        val gyriLitStroke = Stroke(width = 1.15f * dp, cap = StrokeCap.Round)
                        val fissureGrooveStroke = Stroke(width = 3.6f * dp, cap = StrokeCap.Round)
                        val fissureRidgeStroke = Stroke(width = 1.05f * dp, cap = StrokeCap.Round)
                        val meshLinkStroke = Stroke(width = 0.65f * dp, cap = StrokeCap.Round)
                        val meshLinkBrightStroke = Stroke(width = 1.0f * dp, cap = StrokeCap.Round)
                        val arcuateGlowStroke = Stroke(width = 3.2f * dp, cap = StrokeCap.Round)
                        val arcuateCoreStroke = Stroke(width = 1.05f * dp, cap = StrokeCap.Round)
                        val tractPulseStroke = Stroke(width = 0.9f * dp, cap = StrokeCap.Round)
                        val selectedRingStroke = Stroke(width = 1.4f * dp)
                        val secondaryOutline = outlineCyan.copy(alpha = 0.48f)

                        // Cached zone centers + multi-stop volumetric radial glow brushes
                        val zoneCenters = Array(zones.size) { i -> Offset(px(zones[i].normX), py(zones[i].normY)) }
                        val glowRadii = FloatArray(zones.size) { i -> if (i == 2 || i == 4) drawW * 0.25f else drawW * 0.28f }
                        val zoneGlowBrushes = Array(zones.size) { i ->
                            val c = zones[i].color
                            Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to c.copy(alpha = 0.95f),
                                    0.38f to c.copy(alpha = 0.48f),
                                    0.74f to c.copy(alpha = 0.14f),
                                    1.0f to Color.Transparent
                                ),
                                center = zoneCenters[i],
                                radius = glowRadii[i]
                            )
                        }

                        // Pre-computed synaptic mesh nodes & curved quadratic links
                        val nodeCenters = Array(meshNodes.size) { i -> Offset(px(meshNodes[i].normX), py(meshNodes[i].normY)) }
                        val linkPaths = Array(meshLinks.size) { lIdx ->
                            val a = nodeCenters[meshLinks[lIdx][0]]
                            val b = nodeCenters[meshLinks[lIdx][1]]
                            val dx = b.x - a.x
                            val dy = b.y - a.y
                            val bend = if (lIdx % 2 == 0) 0.22f else -0.22f
                            val mx = (a.x + b.x) * 0.5f - dy * bend
                            val my = (a.y + b.y) * 0.5f + dx * bend
                            Path().apply {
                                moveTo(a.x, a.y)
                                quadraticTo(mx, my, b.x, b.y)
                            }
                        }

                        // Pre-computed cortico-cortical curves & control points between hub pairs
                        val tractPaths = Array(tractPairs.size) { pIdx ->
                            val a = zoneCenters[tractPairs[pIdx][0]]
                            val b = zoneCenters[tractPairs[pIdx][1]]
                            val dx = b.x - a.x
                            val dy = b.y - a.y
                            val bend = if (pIdx == 1) -0.24f else 0.18f
                            val cx = (a.x + b.x) * 0.5f - dy * bend
                            val cy = (a.y + b.y) * 0.5f + dx * bend
                            Path().apply {
                                moveTo(a.x, a.y)
                                quadraticTo(cx, cy, b.x, b.y)
                            }
                        }
                        val tractCtrlX = FloatArray(tractPairs.size) { pIdx ->
                            val a = zoneCenters[tractPairs[pIdx][0]]
                            val b = zoneCenters[tractPairs[pIdx][1]]
                            val dy = b.y - a.y
                            val bend = if (pIdx == 1) -0.24f else 0.18f
                            (a.x + b.x) * 0.5f - dy * bend
                        }
                        val tractCtrlY = FloatArray(tractPairs.size) { pIdx ->
                            val a = zoneCenters[tractPairs[pIdx][0]]
                            val b = zoneCenters[tractPairs[pIdx][1]]
                            val dx = b.x - a.x
                            val bend = if (pIdx == 1) -0.24f else 0.18f
                            (a.y + b.y) * 0.5f + dx * bend
                        }

                        // Main arcuate fasciculus bundle & sampled positions for smooth travelling comet pulse
                        val arcuatePts = Array(arcuateWaypoints.size) { i -> Offset(px(arcuateWaypoints[i][0]), py(arcuateWaypoints[i][1])) }
                        val arcuatePath = Path().apply {
                            moveTo(arcuatePts[0].x, arcuatePts[0].y)
                            for (i in 1 until arcuatePts.size - 1) {
                                quadraticTo(arcuatePts[i].x, arcuatePts[i].y, (arcuatePts[i].x + arcuatePts[i + 1].x) * 0.5f, (arcuatePts[i].y + arcuatePts[i + 1].y) * 0.5f)
                            }
                            lineTo(arcuatePts.last().x, arcuatePts.last().y)
                        }
                        val sampleX = FloatArray(ARCUATE_SAMPLES)
                        val sampleY = FloatArray(ARCUATE_SAMPLES)
                        val segCount = arcuatePts.size - 1
                        for (s in 0 until ARCUATE_SAMPLES) {
                            val u = s.toFloat() / (ARCUATE_SAMPLES - 1) * segCount
                            val idx = u.toInt().coerceIn(0, segCount - 1)
                            val lt = u - idx
                            val p0 = arcuatePts[idx]
                            val p1 = arcuatePts[idx + 1]
                            val prev = arcuatePts[(idx - 1).coerceAtLeast(0)]
                            val sx = if (idx == 0) p0.x else (prev.x + p0.x) * 0.5f
                            val sy = if (idx == 0) p0.y else (prev.y + p0.y) * 0.5f
                            val ex = if (idx == segCount - 1) p1.x else (p0.x + p1.x) * 0.5f
                            val ey = if (idx == segCount - 1) p1.y else (p0.y + p1.y) * 0.5f
                            val inv = 1f - lt
                            sampleX[s] = inv * inv * sx + 2f * inv * lt * p0.x + lt * lt * ex
                            sampleY[s] = inv * inv * sy + 2f * inv * lt * p0.y + lt * lt * ey
                        }

                        val scanBandHeight = drawH * 0.16f
                        val scanBandBrush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, scanTint, Color.Transparent),
                            startY = 0f,
                            endY = scanBandHeight
                        )
                        val arcuateBrush = Brush.linearGradient(
                            colors = listOf(
                                LabCyan.copy(0.60f),
                                LabEmerald.copy(0.46f),
                                LabCoral.copy(0.48f),
                                LabAquaTeal.copy(0.50f),
                                LabAmber.copy(0.52f),
                                LabViolet.copy(0.54f)
                            ),
                            start = arcuatePts.first(),
                            end = arcuatePts.last()
                        )

                        onDrawBehind {
                            levels[0] = wmLevel
                            levels[1] = inhLevel
                            levels[2] = spdLevel
                            levels[3] = qntLevel
                            levels[4] = swiLevel
                            levels[5] = visLevel

                            val ambientDim = if (hasAnyActivity) 1f else 0.42f

                            drawCircle(brush = haloBrush, radius = haloRadius, center = haloCenter, alpha = pulse * (if (hasAnyActivity) 1f else 0.55f))

                            // Smoothly tapered brainstem
                            drawPath(path = brainstemPath, brush = brainstemFillBrush)
                            drawPath(path = brainstemPath, color = secondaryOutline, style = stemStroke)
                            drawPath(path = brainstemTractsPath, color = foliaRidgeColor, style = stemTractStroke)

                            // Cerebellum + 5 delicate curved horizontal folia striations at 14% alpha
                            drawPath(path = cerebellumPath, brush = cerebellumFillBrush)
                            drawPath(path = cerebellumPath, color = secondaryOutline, style = stemStroke)
                            drawPath(path = foliaPath, color = foliaGrooveColor, style = foliaGrooveStroke)
                            drawPath(path = foliaPath, color = foliaRidgeColor, style = foliaRidgeStroke)

                            // Holographic outer rim glow around entire cortex
                            drawPath(path = cortexPath, color = holoRimOuter, style = rimOuterStroke, blendMode = BlendMode.Screen)
                            drawPath(path = cortexPath, color = holoRimMid, style = rimMidStroke, blendMode = BlendMode.Screen)

                            drawPath(path = cortexPath, brush = cortexFillBrush)

                            clipPath(cortexPath) {
                                // Dual-stroke organic sulci/gyri (dark groove + cyan rim)
                                drawPath(path = gyriPath, color = grooveColor, style = gyriGrooveStroke)
                                drawPath(path = gyriPath, color = ridgeCyan, style = gyriRidgeStroke)

                                drawPath(path = majorFissuresPath, color = grooveColor, style = fissureGrooveStroke)
                                drawPath(path = majorFissuresPath, color = ridgeCyanMajor, style = fissureRidgeStroke)

                                // Volumetric glowing lobes (BlendMode.Screen) illuminating nearby folds
                                for (i in zones.indices) {
                                    val s = levels[i]
                                    val glowA = ((0.18f + s * 0.72f) * pulse * (if (s > 0.01f) 1f else 0.62f)).coerceIn(0f, 1f)
                                    drawCircle(
                                        brush = zoneGlowBrushes[i],
                                        radius = glowRadii[i],
                                        center = zoneCenters[i],
                                        alpha = glowA,
                                        blendMode = BlendMode.Screen
                                    )
                                }

                                // Soft screen highlight pass along gyri ridges
                                drawPath(
                                    path = gyriPath,
                                    color = LabCyan.copy(alpha = 0.11f * pulse * (if (hasAnyActivity) 1f else 0.7f)),
                                    style = gyriLitStroke,
                                    blendMode = BlendMode.Screen
                                )

                                // Slow holographic scan band sweeping vertically
                                val sy = oy + scanY * drawH - scanBandHeight * 0.5f
                                drawRect(
                                    brush = scanBandBrush,
                                    topLeft = Offset(ox, sy),
                                    size = Size(drawW, scanBandHeight),
                                    alpha = 0.45f * ambientDim + 0.12f,
                                    blendMode = BlendMode.Screen
                                )

                                // Dense curved synaptic mesh fiber links
                                for (lIdx in 0 until visibleLinkCount) {
                                    val aIdx = meshLinks[lIdx][0]
                                    val bIdx = meshLinks[lIdx][1]
                                    val za = meshNodes[aIdx].zoneIdx
                                    val zb = meshNodes[bIdx].zoneIdx
                                    val avg = (levels[za] + levels[zb]) * 0.5f
                                    val isInter = lIdx >= INTRA_LINK_COUNT
                                    val alpha = ((if (isInter) 0.16f else 0.11f) + avg * 0.52f) * pulse * (if (avg > 0.01f) 1f else 0.75f)
                                    drawPath(
                                        path = linkPaths[lIdx],
                                        color = zones[za].color.copy(alpha = alpha.coerceIn(0f, 0.82f)),
                                        style = if (isInter || avg >= 0.35f) meshLinkBrightStroke else meshLinkStroke,
                                        blendMode = BlendMode.Screen
                                    )
                                }

                                // Cortico-cortical association curves with directional traveling pulse
                                for (pIdx in tractPairs.indices) {
                                    val za = tractPairs[pIdx][0]
                                    val zb = tractPairs[pIdx][1]
                                    val pairActivity = (levels[za] + levels[zb]) * 0.5f
                                    val lineAlpha = (0.12f + pairActivity * 0.34f) * pulse * (if (hasAnyActivity) 1f else 0.55f)
                                    drawPath(
                                        path = tractPaths[pIdx],
                                        color = zones[za].color.copy(alpha = lineAlpha.coerceIn(0f, 0.65f)),
                                        style = tractPulseStroke,
                                        blendMode = BlendMode.Screen
                                    )
                                    val t = ((travel + pIdx * 0.33f) % 1f)
                                    val inv = 1f - t
                                    val a = zoneCenters[za]
                                    val b = zoneCenters[zb]
                                    val pxDot = inv * inv * a.x + 2f * inv * t * tractCtrlX[pIdx] + t * t * b.x
                                    val pyDot = inv * inv * a.y + 2f * inv * t * tractCtrlY[pIdx] + t * t * b.y
                                    val dotCenter = Offset(pxDot, pyDot)
                                    val dotAlpha = (0.20f + pairActivity * 0.70f) * ambientDim
                                    drawCircle(
                                        color = zones[zb].color.copy(alpha = dotAlpha * 0.55f),
                                        radius = (3.4f + pairActivity * 1.8f) * dp,
                                        center = dotCenter,
                                        blendMode = BlendMode.Screen
                                    )
                                    drawCircle(
                                        color = coreWhite.copy(alpha = dotAlpha * 0.85f),
                                        radius = (1.1f + pairActivity * 0.5f) * dp,
                                        center = dotCenter
                                    )
                                }

                                // Main arcuate bundle + slow luminous comet pulse
                                drawPath(
                                    path = arcuatePath,
                                    brush = arcuateBrush,
                                    style = arcuateGlowStroke,
                                    alpha = (0.16f + if (hasAnyActivity) 0.22f else 0.0f) * pulse,
                                    blendMode = BlendMode.Screen
                                )
                                drawPath(
                                    path = arcuatePath,
                                    brush = arcuateBrush,
                                    style = arcuateCoreStroke,
                                    alpha = (0.34f + if (hasAnyActivity) 0.38f else 0.0f) * pulse,
                                    blendMode = BlendMode.Screen
                                )

                                val headIdx = (travel * (ARCUATE_SAMPLES - 1)).toInt().coerceIn(0, ARCUATE_SAMPLES - 1)
                                for (tail in 0..6) {
                                    val sIdx = (headIdx - tail).let { if (it < 0) it + ARCUATE_SAMPLES else it }
                                    val fade = 1f - tail / 7f
                                    val pos = Offset(sampleX[sIdx], sampleY[sIdx])
                                    drawCircle(
                                        color = LabCyan.copy(alpha = 0.26f * fade * ambientDim),
                                        radius = (3.6f * fade + 0.9f) * dp,
                                        center = pos,
                                        blendMode = BlendMode.Screen
                                    )
                                    drawCircle(
                                        color = coreWhite.copy(alpha = 0.88f * fade * fade * ambientDim),
                                        radius = (1.4f * fade + 0.35f) * dp,
                                        center = pos
                                    )
                                }

                                // 42 organic synaptic nodes clustered inside lobes
                                for (nIdx in meshNodes.indices) {
                                    val node = meshNodes[nIdx]
                                    val z = zones[node.zoneIdx]
                                    val s = levels[node.zoneIdx]
                                    val c = nodeCenters[nIdx]
                                    val isHub = node.radiusScale > 1.2f
                                    val haloR = (if (isHub) 7.2f else 2.8f) * (0.9f + s * 0.45f) * dp
                                    val coreR = (if (isHub) 2.2f else 1.0f) * node.radiusScale * dp
                                    drawCircle(
                                        color = z.color.copy(alpha = ((if (isHub) 0.34f else 0.20f) + s * 0.42f).coerceIn(0f, 1f)),
                                        radius = haloR,
                                        center = c,
                                        blendMode = BlendMode.Screen
                                    )
                                    drawCircle(
                                        color = if (isHub && s >= 0.45f) coreWhite else z.color.copy(alpha = 0.72f + s * 0.28f),
                                        radius = coreR,
                                        center = c
                                    )
                                }
                            }

                            // Crisp outer rim + delicate upper specular curve
                            drawPath(path = cortexPath, color = outlineCyan, style = outlineStroke)
                            drawPath(path = specularPath, color = coreWhite.copy(alpha = 0.24f), style = specularStroke)

                            val sel = selectedZone
                            if (sel != null) {
                                val selIdx = zones.indexOf(sel)
                                if (selIdx >= 0) {
                                    val sc = zoneCenters[selIdx]
                                    drawCircle(color = sel.color.copy(alpha = 0.34f * pulse), radius = 11.5f * dp, center = sc, blendMode = BlendMode.Screen)
                                    drawCircle(color = sel.color, radius = 9.0f * dp, center = sc, style = selectedRingStroke)
                                }
                            }
                        }
                    }
            )
        }

        // Actionable 3x2 Domain Micro-Cards: dot + code + descriptor + tabular % + chevron + 2dp bottom track
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(row1, row2).forEach { rowZones ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowZones.forEach { zone ->
                        val active = selectedZone == zone
                        val pct = (domainScores[zone.domain] ?: 0.0).roundToInt().coerceIn(0, 100)
                        val progress = (pct / 100f).coerceIn(0f, 1f)
                        val cardBg = if (active) {
                            zone.color.copy(alpha = 0.16f)
                        } else if (isOled) {
                            Color(0xFF0A0F18)
                        } else {
                            Color(0xFF0C1322)
                        }
                        Surface(
                            onClick = { selectedZone = if (active) null else zone },
                            shape = RoundedCornerShape(12.dp),
                            color = cardBg,
                            border = BorderStroke(
                                width = if (active) 1.3.dp else 1.dp,
                                color = if (active) zone.color.copy(alpha = 0.85f) else NavBarHairline.copy(alpha = 0.85f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("brain_zone_chip_${zone.code.lowercase()}")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 9.dp, end = 5.dp, top = 8.dp, bottom = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(zone.color.copy(alpha = if (active || pct > 0) 1f else 0.72f))
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = zone.code,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                lineHeight = 12.sp
                                            ),
                                            color = if (active) Color.White else MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "$pct%",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (pct > 0 || active) zone.color else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = zone.color.copy(alpha = if (active) 0.9f else 0.42f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Text(
                                        text = zone.domain.shortTitle(isSpanish),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 11.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth().padding(start = 11.dp, end = 4.dp)
                                    )
                                }
                                // Thin 2dp bottom progress track
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .background(zone.color.copy(alpha = 0.14f))
                                ) {
                                    if (progress > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progress)
                                                .fillMaxHeight()
                                                .background(zone.color)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = selectedZone != null, enter = fadeIn(), exit = fadeOut()) {
            val z = selectedZone
            if (z != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = z.color.copy(alpha = 0.13f),
                    border = BorderStroke(1.dp, z.color.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = (if (isSpanish) z.tooltipEs else z.tooltipEn) +
                            if (isSpanish) " · Red asociada (no escáner)" else " · Associated network (not scan)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
