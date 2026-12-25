package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.CalibrationEngine
import com.example.core.engine.ChaosMutator
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

/**
 * Reusable dark Neuro-Lab metacognitive confidence selector (50%..100%).
 * Generic by design so current STEM labs and future BAYES-LAB / GAME-THEORY
 * modules plug in directly with zero refactoring.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfidenceSlider(
    accent: Color,
    isSpanish: Boolean,
    promptLabel: String? = null,
    onConfirm: (confidence: Double) -> Unit,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    tagPrefix: String = "confidence"
) {
    var selected by remember { mutableDoubleStateOf(0.70) }
    val warnColor = MaterialTheme.colorScheme.tertiary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = promptLabel ?: if (isSpanish) {
                        "¿Qué tan seguro estás?"
                    } else {
                        "How confident are you?"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${(selected * 100.0).roundToInt()}%",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (selected >= CalibrationEngine.BLIND_SPOT_THRESHOLD) warnColor else accent
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isSpanish) {
                    "Fallar con ≥80% registra un punto ciego (Brier)."
                } else {
                    "Missing at ≥80% logs a blind spot (Brier penalty)."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CalibrationEngine.CONFIDENCE_STEPS.forEach { step ->
                    val pct = (step * 100.0).roundToInt()
                    val isSel = selected == step
                    val chipTint = if (step >= CalibrationEngine.BLIND_SPOT_THRESHOLD) warnColor else accent
                    FilterChip(
                        selected = isSel,
                        onClick = { selected = step },
                        label = {
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("${tagPrefix}_chip_$pct"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipTint.copy(alpha = 0.24f),
                            selectedLabelColor = chipTint
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (onCancel != null) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("${tagPrefix}_cancel_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isSpanish) "Cambiar" else "Edit")
                    }
                }
                Button(
                    onClick = { onConfirm(selected) },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_confirm_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = MaterialTheme.colorScheme.background
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (isSpanish) "Confirmar" else "Confirm",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Compact badge displaying an active Chaos Mutator in Dashboard cards and STEM Exam headers.
 */
@Composable
fun MutatorBadge(
    mutator: ChaosMutator,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    if (!mutator.isActive) return
    val warn = MaterialTheme.colorScheme.tertiary
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = warn.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, warn.copy(alpha = 0.48f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = warn,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = mutator.badge(isSpanish),
                style = MaterialTheme.typography.labelSmall,
                color = warn,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
