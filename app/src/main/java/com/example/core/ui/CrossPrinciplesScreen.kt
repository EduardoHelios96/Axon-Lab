package com.example.core.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.engine.EvaluatedIsomorphism
import com.example.core.engine.IsomorphismGraph
import com.example.core.engine.IsomorphismStatus
import com.example.core.engine.StemLabId
import com.example.core.engine.StemLabProgress
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dark Neuro-Lab Cross-Domain Structural Isomorphism Graph.
 * Zero onDraw allocations; radial node layout with >=48dp tappable nodes opening
 * a formal equivalence + break-point caveat ModalBottomSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrossPrinciplesScreen(
    isSpanish: Boolean,
    stemProgress: List<StemLabProgress>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val slate = MaterialTheme.colorScheme.onSurfaceVariant

    val evaluations = remember(stemProgress) { IsomorphismGraph.evaluateAll(stemProgress) }
    val progressMap = remember(stemProgress) { stemProgress.associateBy { it.labId } }
    val allNodes = remember { StemLabId.entries }

    var selectedEdge by remember { mutableStateOf<EvaluatedIsomorphism?>(null) }
    var selectedNode by remember { mutableStateOf<StemLabId?>(null) }

    // Pre-allocated normalized radial node coords + dash PathEffect (zero onDraw allocations)
    val normX = remember(allNodes.size) {
        FloatArray(allNodes.size) { idx ->
            val angle = -PI / 2.0 + (2.0 * PI * idx) / allNodes.size
            (0.5 + 0.37 * cos(angle)).toFloat()
        }
    }
    val normY = remember(allNodes.size) {
        FloatArray(allNodes.size) { idx ->
            val angle = -PI / 2.0 + (2.0 * PI * idx) / allNodes.size
            (0.5 + 0.37 * sin(angle)).toFloat()
        }
    }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f) }
    val cyanHalo = remember(cyan) { cyan.copy(alpha = 0.25f) }
    val amberDashed = remember(amber) { amber.copy(alpha = 0.72f) }
    val slateLocked = remember(slate) { slate.copy(alpha = 0.30f) }
    val nodeIndexMap = remember(allNodes) {
        allNodes.withIndex().associate { (idx, id) -> id to idx }
    }
    val edgeSourceIdx = remember(evaluations, nodeIndexMap) {
        IntArray(evaluations.size) { i -> nodeIndexMap[evaluations[i].edge.source] ?: -1 }
    }
    val edgeTargetIdx = remember(evaluations, nodeIndexMap) {
        IntArray(evaluations.size) { i -> nodeIndexMap[evaluations[i].edge.target] ?: -1 }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("iso_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = cyan
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSpanish) "Grafo de Principios Cruzados" else "Cross-Domain Graph",
                            style = MaterialTheme.typography.titleLarge,
                            color = cyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSpanish) {
                                "Analogías estructurales formales (≥70% en ambos extremos)"
                            } else {
                                "Formal structural analogies (≥70% in both endpoints)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = slate
                        )
                    }
                }
            }

            item {
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.42f)) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .testTag("iso_graph_canvas")
                    ) {
                        val boxW = constraints.maxWidth.toFloat()
                        val boxH = constraints.maxHeight.toFloat()
                        val nodeSizeDp = 48.dp
                        val nodeRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) {
                            (nodeSizeDp / 2).toPx()
                        }

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            for (i in evaluations.indices) {
                                val sIdx = edgeSourceIdx[i]
                                val tIdx = edgeTargetIdx[i]
                                if (sIdx < 0 || tIdx < 0) continue
                                val start = Offset(normX[sIdx] * size.width, normY[sIdx] * size.height)
                                val end = Offset(normX[tIdx] * size.width, normY[tIdx] * size.height)
                                when (evaluations[i].status) {
                                    IsomorphismStatus.UNLOCKED -> {
                                        drawLine(cyanHalo, start, end, strokeWidth = 10f, cap = StrokeCap.Round)
                                        drawLine(cyan, start, end, strokeWidth = 3.5f, cap = StrokeCap.Round)
                                    }
                                    IsomorphismStatus.PARTIAL -> {
                                        drawLine(amberDashed, start, end, strokeWidth = 3f, pathEffect = dashEffect, cap = StrokeCap.Round)
                                    }
                                    IsomorphismStatus.LOCKED -> {
                                        drawLine(slateLocked, start, end, strokeWidth = 2f, cap = StrokeCap.Round)
                                    }
                                }
                            }
                        }

                        allNodes.forEachIndexed { idx, labId ->
                            val prog = progressMap[labId]
                            val unlocked = (prog?.examSessions ?: 0) > 0 && (prog?.accuracyPercent ?: 0.0) >= IsomorphismGraph.UNLOCK_THRESHOLD_PERCENT
                            val accent = if (unlocked) emerald else slate
                            val shortTag = labId.code.take(4)
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                border = BorderStroke(if (unlocked) 2.dp else 1.dp, accent.copy(alpha = if (unlocked) 0.90f else 0.45f)),
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            x = (normX[idx] * boxW - nodeRadiusPx).roundToInt(),
                                            y = (normY[idx] * boxH - nodeRadiusPx).roundToInt()
                                        )
                                    }
                                    .size(nodeSizeDp)
                                    .clickable {
                                        selectedNode = labId
                                        selectedEdge = evaluations.firstOrNull {
                                            it.edge.source == labId || it.edge.target == labId
                                        }
                                    }
                                    .testTag("iso_node_${labId.code.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = shortTag,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (unlocked) cyan else slate,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isSpanish) {
                            "Cian = Desbloqueado  ·  Ámbar discontinuo = Parcial  ·  Gris = Bloqueado"
                        } else {
                            "Cyan = Unlocked  ·  Dashed amber = Partial  ·  Slate = Locked"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = slate
                    )
                }
            }

            items(evaluations, key = { it.edge.id }, contentType = { "iso_edge" }) { ev ->
                val color = when (ev.status) {
                    IsomorphismStatus.UNLOCKED -> cyan
                    IsomorphismStatus.PARTIAL -> amber
                    IsomorphismStatus.LOCKED -> slate
                }
                LabSurfaceCard(
                    borderColor = color.copy(alpha = 0.42f),
                    onClick = {
                        selectedNode = null
                        selectedEdge = ev
                    },
                    modifier = Modifier.testTag("iso_edge_${ev.edge.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.edge.title(isSpanish),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${ev.edge.source.code} (${ev.sourceAccuracy.roundToInt()}%) ↔ ${ev.edge.target.code} (${ev.targetAccuracy.roundToInt()}%)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = color
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = color.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (ev.status == IsomorphismStatus.LOCKED) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
                                }
                                Text(
                                    text = ev.status.label(isSpanish),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedEdge?.let { ev ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedEdge = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = selectedNode?.let { "${it.code} · ${ev.edge.title(isSpanish)}" } ?: ev.edge.title(isSpanish),
                    style = MaterialTheme.typography.titleLarge,
                    color = cyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${ev.edge.source.code} ↔ ${ev.edge.target.code}  ·  ${ev.status.label(isSpanish)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = when (ev.status) {
                        IsomorphismStatus.UNLOCKED -> emerald
                        IsomorphismStatus.PARTIAL -> amber
                        IsomorphismStatus.LOCKED -> slate
                    }
                )
                if (ev.status == IsomorphismStatus.LOCKED) {
                    Text(
                        text = if (isSpanish) {
                            "Alcanza ≥70% en al menos uno de los dos laboratorios para revelar el mapeo formal completo."
                        } else {
                            "Reach ≥70% Exam mastery in either endpoint lab to reveal the full formal mapping."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = slate
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, cyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = ev.edge.formalMapping(isSpanish),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = amber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, amber.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = ev.edge.breakPoint(isSpanish),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
