package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.ParadoxChallenge
import com.example.core.engine.ParadoxRegistry
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

/**
 * Compact dark Neuro-Lab Paradox Badge + Modal Dialog launched from lab cards/headers
 * without altering existing Sandbox/Exam flows. Routes binary answers through ConfidenceSlider.
 */
@Composable
fun ParadoxBadgeChip(
    unlocked: Boolean,
    progressPercent: Double,
    isSpanish: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (unlocked) accent else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = tint.copy(alpha = if (unlocked) 0.18f else 0.12f),
            border = BorderStroke(1.dp, tint.copy(alpha = if (unlocked) 0.55f else 0.30f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (unlocked) Icons.Rounded.AutoAwesome else Icons.Rounded.Lock,
                    contentDescription = if (isSpanish) "Paradoja" else "Paradox",
                    tint = tint,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = if (unlocked) {
                        if (isSpanish) "Paradoja" else "Paradox"
                    } else {
                        "${progressPercent.roundToInt()}% / 85%"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tint,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun ParadoxModal(
    challenge: ParadoxChallenge,
    unlocked: Boolean,
    progressPercent: Double,
    isSpanish: Boolean,
    accent: Color,
    onCalibrationRecorded: (CalibrationRecord) -> Unit,
    onDismiss: () -> Unit
) {
    val emerald = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error
    val amber = MaterialTheme.colorScheme.tertiary

    // Shuffle option display deterministically per challenge so correct answer isn't always index 0.
    val shuffledOrder = remember(challenge.labId) {
        val indices = challenge.optionsEs.indices.toMutableList()
        if (challenge.labId.ordinal % 2 == 0 && indices.size == 2) {
            indices.reverse()
        }
        indices
    }

    var selectedDisplayIdx by remember { mutableStateOf<Int?>(null) }
    var submittedCorrect by remember { mutableStateOf<Boolean?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "${challenge.labId.code} · ${challenge.title(isSpanish)}",
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (!unlocked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isSpanish) {
                            "Desbloqueo en ≥85% de maestría en modo Examen (actual: ${progressPercent.roundToInt()}%)."
                        } else {
                            "Unlocks at ≥85% Exam mastery in this lab (current: ${progressPercent.roundToInt()}%)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isSpanish) {
                            "También puedes previsualizarlo con el ajuste de desarrollador 'Paradox Sandbox' sin alterar tu maestría."
                        } else {
                            "You can also preview via the 'Unlock Paradox Sandbox' toggle in Settings without altering mastery."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    challenge.disclaimer(isSpanish)?.let { note ->
                        Text(text = note, style = MaterialTheme.typography.labelSmall, color = amber)
                    }
                    Text(
                        text = challenge.prompt(isSpanish),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    if (submittedCorrect == null) {
                        val opts = challenge.options(isSpanish)
                        shuffledOrder.forEachIndexed { displayIdx, origIdx ->
                            val isSelected = selectedDisplayIdx == displayIdx
                            Button(
                                onClick = { selectedDisplayIdx = displayIdx },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("paradox_opt_$displayIdx"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) accent else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isSelected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
                                )
                            ) {
                                Text(opts[origIdx], fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }

                        if (selectedDisplayIdx != null) {
                            ConfidenceSlider(
                                accent = accent,
                                isSpanish = isSpanish,
                                onConfirm = { conf ->
                                    val chosenOrig = shuffledOrder[selectedDisplayIdx!!]
                                    val ok = chosenOrig == challenge.correctOptionIndex
                                    submittedCorrect = ok
                                    onCalibrationRecorded(
                                        CalibrationRecord(
                                            id = "cal_${challenge.conceptTag}_${System.currentTimeMillis()}",
                                            moduleId = challenge.labId.registryId,
                                            conceptTag = challenge.conceptTag,
                                            confidence = conf,
                                            correct = ok,
                                            timestampMs = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onCancel = { selectedDisplayIdx = null },
                                tagPrefix = "paradox_conf"
                            )
                        }
                    } else {
                        val tint = if (submittedCorrect == true) emerald else errorColor
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tint.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (submittedCorrect == true) {
                                        if (isSpanish) "✓ Correcto · Registrado en Brier" else "✓ Correct · Logged to Brier"
                                    } else {
                                        if (isSpanish) "✗ Revisa la demostración" else "✗ Review the proof"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tint,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = challenge.proof(isSpanish),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (isSpanish) "Cerrar" else "Close")
            }
        }
    )
}
