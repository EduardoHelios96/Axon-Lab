package com.example.core.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.SessionContext
import com.example.core.engine.SleepBucket

/**
 * Optional, skippable 2-second pre-session context strip (strictly local & non-medical).
 * All chips and actions reserve >=48dp touch targets and honor Dark/OLED theme tokens.
 */
@Composable
fun ContextStrip(
    isSpanish: Boolean,
    onContinue: (SessionContext?) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sleepBucket by remember { mutableStateOf<SleepBucket?>(null) }
    var alertness by remember { mutableStateOf<Int?>(null) }
    var exercisedToday by remember { mutableStateOf<Boolean?>(null) }
    var caffeineRecent by remember { mutableStateOf<Boolean?>(null) }

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary

    LabSurfaceCard(
        borderColor = cyan.copy(alpha = 0.45f),
        modifier = modifier.fillMaxWidth().testTag("context_strip_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSpanish) "Check-in rápido (opcional)" else "Quick check-in (optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = cyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSpanish) "Solo auto-observación local · No médico" else "Local self-observation · Non-medical",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onSkip,
                modifier = Modifier.heightIn(min = 48.dp).testTag("context_skip_button")
            ) {
                Text(if (isSpanish) "Omitir" else "Skip")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isSpanish) "Sueño" else "Sleep",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SleepBucket.entries.forEach { bucket ->
                FilterChip(
                    selected = sleepBucket == bucket,
                    onClick = { sleepBucket = if (sleepBucket == bucket) null else bucket },
                    label = { Text(bucket.label(isSpanish)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("ctx_sleep_${bucket.code.lowercase()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = cyan.copy(alpha = 0.22f),
                        selectedLabelColor = cyan
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isSpanish) "Alerta (1–5)" else "Alertness (1–5)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            (1..5).forEach { level ->
                FilterChip(
                    selected = alertness == level,
                    onClick = { alertness = if (alertness == level) null else level },
                    label = { Text("$level") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("ctx_alert_$level"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = emerald.copy(alpha = 0.22f),
                        selectedLabelColor = emerald
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = exercisedToday == true,
                onClick = {
                    exercisedToday = when (exercisedToday) {
                        true -> false
                        false -> null
                        null -> true
                    }
                },
                label = {
                    val stateTxt = when (exercisedToday) {
                        true -> if (isSpanish) "Sí" else "Yes"
                        false -> "No"
                        null -> "—"
                    }
                    Text(if (isSpanish) "Ejercicio: $stateTxt" else "Exercise: $stateTxt")
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("ctx_exercise_chip"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = emerald.copy(alpha = 0.22f),
                    selectedLabelColor = emerald
                )
            )
            FilterChip(
                selected = caffeineRecent == true,
                onClick = {
                    caffeineRecent = when (caffeineRecent) {
                        true -> false
                        false -> null
                        null -> true
                    }
                },
                label = {
                    val stateTxt = when (caffeineRecent) {
                        true -> if (isSpanish) "Sí" else "Yes"
                        false -> "No"
                        null -> "—"
                    }
                    Text(if (isSpanish) "Cafeína: $stateTxt" else "Caffeine: $stateTxt")
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("ctx_caffeine_chip"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = amber.copy(alpha = 0.22f),
                    selectedLabelColor = amber
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                val ctx = SessionContext(
                    sleepBucket = sleepBucket,
                    alertness = alertness,
                    exercisedToday = exercisedToday,
                    caffeineRecent = caffeineRecent
                )
                onContinue(if (ctx.hasAny) ctx.sanitized() else null)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("context_continue_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = if (isSpanish) "Continuar a la sesión" else "Continue to session",
                fontWeight = FontWeight.Bold
            )
        }
    }
}
