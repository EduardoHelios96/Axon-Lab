package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.audio.AudioBackend
import com.example.core.audio.AudioDiagnostics
import com.example.core.audio.LocalAxonSound
import com.example.core.audio.SoundCue
import com.example.core.data.AppLanguage
import com.example.core.data.BackupImportPreview
import com.example.core.data.UserLabState
import com.example.core.engine.BackupStatus
import com.example.core.engine.SemanticHapticType
import com.example.core.engine.StemReadoutScale
import com.example.core.notify.DailyReminderScheduler
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.rememberSemanticHaptics
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SettingsScreen(
    state: UserLabState,
    backupMessage: String?,
    onLanguageChange: (AppLanguage) -> Unit,
    onSoundToggle: (Boolean) -> Unit,
    onHapticsToggle: (Boolean) -> Unit,
    onZeroDistractionToggle: (Boolean) -> Unit,
    onAmbientParticlesToggle: (Boolean) -> Unit,
    onOledModeToggle: (Boolean) -> Unit = {},
    onPrefer120HzToggle: (Boolean) -> Unit = {},
    onStemReadoutScaleChange: (StemReadoutScale) -> Unit,
    onMutatorsToggle: (Boolean) -> Unit = {},
    onParadoxSandboxToggle: (Boolean) -> Unit = {},
    onDailyReminderChange: (Boolean, Int, Int) -> Unit,
    onTestSound: () -> Unit,
    onDurationChange: (Int) -> Unit,
    onTutorialDefaultChange: (Boolean) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onExportMonthlyReport: (Uri) -> Unit,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier,
    onPreSessionCheckToggle: (Boolean) -> Unit = {},
    onOpenVault: () -> Unit = {},
    importPreview: BackupImportPreview? = null,
    onConfirmImportBackup: (merge: Boolean) -> Unit = {},
    onDismissImportPreview: () -> Unit = {},
    onExportAnkiTsv: (Uri) -> Unit = {},
    onFrameMetricsDebugToggle: (Boolean) -> Unit = {},
    onVisualEdgePulseToggle: (Boolean) -> Unit = {},
    onOneHandedModeToggle: (Boolean) -> Unit = {},
    audioDiagnostics: AudioDiagnostics = AudioDiagnostics(),
    onAudioBackendChange: (AudioBackend) -> Unit = {},
    onAudioVolumeChange: (Float) -> Unit = {},
    onTestAudioBackend: (AudioBackend) -> Unit = { onTestSound() },
    onRefreshAudioDiagnostics: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val axonSound = LocalAxonSound.current
    val semanticHaptics = rememberSemanticHaptics(state.hapticsEnabled)
    val isSpanish = state.language.isSpanish
    var showResetDialog by remember { mutableStateOf(false) }
    var showTimePickerDialog by remember { mutableStateOf(false) }
    var reminderDeniedHint by remember { mutableStateOf(false) }
    var pendingTime by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var reportCopied by remember { mutableStateOf(false) }
    var localVolume by remember(state.audioMasterVolume) { mutableFloatStateOf(state.audioMasterVolume) }

    LaunchedEffect(Unit) {
        onRefreshAudioDiagnostics()
    }
    LaunchedEffect(reportCopied) {
        if (reportCopied) {
            kotlinx.coroutines.delay(1800L)
            reportCopied = false
        }
    }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var debugPanelRevealed by remember(state.frameMetricsDebugEnabled) {
        mutableStateOf(state.frameMetricsDebugEnabled)
    }
    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.error

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingTime ?: (state.dailyReminderHour to state.dailyReminderMinute)
        pendingTime = null
        if (granted) {
            reminderDeniedHint = false
            onDailyReminderChange(true, target.first, target.second)
        } else {
            reminderDeniedHint = true
            onDailyReminderChange(false, target.first, target.second)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    val reportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) onExportMonthlyReport(uri)
    }

    val ankiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/tab-separated-values")
    ) { uri ->
        if (uri != null) onExportAnkiTsv(uri)
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(if (isSpanish) "¿Reiniciar progreso?" else "Reset all progress?") },
            text = {
                Text(
                    if (isSpanish) {
                        "Se borrará el historial local de sesiones cognitivas, exámenes STEM, racha diaria y niveles adaptativos."
                    } else {
                        "This clears local cognitive session history, STEM exam records, daily streak, and adaptive difficulty levels."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetProgress()
                        showResetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = coral)
                ) { Text(if (isSpanish) "Reiniciar" else "Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(if (isSpanish) "Cancelar" else "Cancel")
                }
            }
        )
    }

    if (importPreview != null) {
        val ver = importPreview.verification
        val statusColor = when (ver.status) {
            BackupStatus.VALID -> emerald
            BackupStatus.LEGACY_NO_CHECKSUM -> MaterialTheme.colorScheme.tertiary
            BackupStatus.CHECKSUM_MISMATCH, BackupStatus.MALFORMED -> coral
        }
        AlertDialog(
            onDismissRequest = onDismissImportPreview,
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (isSpanish) "Vista previa de respaldo" else "Backup Import Preview",
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = ver.status.label(isSpanish),
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                    if (ver.canImport && importPreview.sanitized != null) {
                        val d = importPreview.diff
                        Text(
                            text = if (isSpanish) {
                                "Esquema: v${ver.schemaVersion}\nEntrantes: ${d.incomingCount} · Nuevos: ${d.newCount} · Duplicados: ${d.duplicateCount}"
                            } else {
                                "Schema: v${ver.schemaVersion}\nIncoming: ${d.incomingCount} · New: ${d.newCount} · Duplicates: ${d.duplicateCount}"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = if (isSpanish) {
                                "Importación bloqueada para proteger tu historial local."
                            } else {
                                "Import blocked to protect your local history."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = coral
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ver.canImport) {
                        OutlinedButton(
                            onClick = { onConfirmImportBackup(false) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("backup_replace_button")
                        ) {
                            Text(if (isSpanish) "Reemplazar" else "Replace")
                        }
                        Button(
                            onClick = { onConfirmImportBackup(true) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("backup_merge_button")
                        ) {
                            Text(if (isSpanish) "Fusionar" else "Merge")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissImportPreview,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("backup_cancel_button")
                ) {
                    Text(if (isSpanish) "Cancelar" else "Cancel")
                }
            }
        )
    }

    if (showTimePickerDialog) {
        ReminderTimePickerDialog(
            initialHour = state.dailyReminderHour,
            initialMinute = state.dailyReminderMinute,
            isSpanish = isSpanish,
            onDismiss = { showTimePickerDialog = false },
            onConfirm = { h, m ->
                showTimePickerDialog = false
                if (state.dailyReminderEnabled) {
                    if (DailyReminderScheduler.hasNotificationPermission(context)) {
                        onDailyReminderChange(true, h, m)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pendingTime = h to m
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else {
                    onDailyReminderChange(false, h, m)
                }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = if (isSpanish) "Ajustes" else "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Local JSON Backup (100% Offline via Storage Access Framework)
            item {
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.42f)) {
                    Text(
                        text = if (isSpanish) "Respaldo e informe mensual" else "Backup & monthly report",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isSpanish) {
                            "Exporta o restaura tu historial, rachas, EMA y exámenes STEM sin internet."
                        } else {
                            "Export or restore history, streaks, EMA, and STEM exams fully offline."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("axon_lab_backup.json") },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_backup_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(modifier = Modifier.padding(3.dp))
                            Text(if (isSpanish) "Exportar" else "Export")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("import_backup_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null)
                            Spacer(modifier = Modifier.padding(3.dp))
                            Text(if (isSpanish) "Importar" else "Import")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { reportLauncher.launch("axon_lab_monthly_report.md") },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_report_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isSpanish) "Exportar Informe Mensual (.md)" else "Export Monthly Report (.md)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { ankiLauncher.launch("axon_lab_anki_deck.tsv") },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_anki_tsv_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isSpanish) "Exportar mazo Anki (.tsv)" else "Export Anki deck (.tsv)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenVault,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_open_vault_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isSpanish) "Abrir Bóveda de Historial (N=1)" else "Open History Vault (N=1)")
                    }
                    if (!backupMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val isErrorBanner = backupMessage.contains("error", ignoreCase = true) ||
                            backupMessage.contains("inválido", ignoreCase = true) ||
                            backupMessage.contains("invalid", ignoreCase = true) ||
                            backupMessage.contains("failed", ignoreCase = true)
                        Text(
                            text = backupMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isErrorBanner) coral else emerald
                        )
                    }
                }
            }

            // Language ES / EN
            item {
                LabSurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = cyan)
                        Text(
                            text = if (isSpanish) "Idioma / Language" else "Language / Idioma",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = state.language == AppLanguage.ES,
                            onClick = { onLanguageChange(AppLanguage.ES) },
                            label = { Text("Español (ES)") },
                            modifier = Modifier.testTag("lang_es_chip"),
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cyan.copy(alpha = 0.22f), selectedLabelColor = cyan)
                        )
                        FilterChip(
                            selected = state.language == AppLanguage.EN,
                            onClick = { onLanguageChange(AppLanguage.EN) },
                            label = { Text("English (EN)") },
                            modifier = Modifier.testTag("lang_en_chip"),
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cyan.copy(alpha = 0.22f), selectedLabelColor = cyan)
                        )
                    }
                }
            }

            // Ornamental Global Audio Bus + 3-Engine Live Diagnostic Console
            item {
                LabSurfaceCard(borderColor = emerald.copy(alpha = 0.36f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = emerald)
                            Column {
                                Text(
                                    text = if (isSpanish) "Audio ornamental" else "Ornamental audio",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Sonido global con 3 motores independientes"
                                    } else {
                                        "Global cues with 3 independent backends"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.soundEnabled,
                            onCheckedChange = { enabled ->
                                onSoundToggle(enabled)
                                if (enabled) axonSound?.play(SoundCue.TOGGLE_ON)
                            },
                            modifier = Modifier.testTag("sound_toggle_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isSpanish) {
                            "Audio 100% ornamental: ningún protocolo ni lab depende de él."
                        } else {
                            "100% ornamental audio: no protocol or lab depends on it."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSpanish) "Ganancia maestra" else "Master gain",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(localVolume * 100f).toInt().coerceIn(0, 100)}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = emerald
                        )
                    }
                    Slider(
                        value = localVolume,
                        onValueChange = { localVolume = it },
                        onValueChangeFinished = {
                            onAudioVolumeChange(localVolume)
                            axonSound?.play(SoundCue.UI_TAP)
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth().testTag("audio_volume_slider")
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isSpanish) "Motor activo" else "Active backend",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioBackend.entries.forEach { option ->
                            FilterChip(
                                selected = state.audioBackend == option,
                                onClick = {
                                    onAudioBackendChange(option)
                                    axonSound?.play(SoundCue.UI_TAP)
                                },
                                label = { Text(option.label, maxLines = 1, softWrap = false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("audio_backend_${option.id}_chip"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = emerald.copy(alpha = 0.22f),
                                    selectedLabelColor = emerald
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isSpanish) "Prueba directa por motor (ignora silencio)" else "Direct backend test (bypasses mute)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onTestAudioBackend(AudioBackend.SOUND_POOL) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("test_audio_wav_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("Test WAV", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onTestAudioBackend(AudioBackend.TONE_GEN) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("test_audio_tone_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("Test Tone", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onTestAudioBackend(AudioBackend.AUDIO_TRACK) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("test_audio_pcm_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("Test PCM", maxLines = 1, softWrap = false, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF050811),
                        border = BorderStroke(1.dp, cyan.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth().testTag("audio_diagnostics_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isSpanish) "Diagnóstico en vivo" else "Live Diagnostics",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = cyan
                            )
                            val diagStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFeatureSettings = "tnum"
                            )
                            val outs = if (audioDiagnostics.outputDevices.isEmpty()) {
                                if (isSpanish) "Ninguno" else "None"
                            } else {
                                audioDiagnostics.outputDevices.joinToString(", ")
                            }
                            Text(
                                text = "STREAM_MUSIC: ${audioDiagnostics.streamMusicVol}/${audioDiagnostics.streamMusicMax}  |  Ringer: ${audioDiagnostics.ringerModeLabel}",
                                style = diagStyle,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Mode: ${audioDiagnostics.audioModeLabel}  |  Focus: ${audioDiagnostics.audioFocusStatus}",
                                style = diagStyle,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Outputs: $outs",
                                style = diagStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isSpanish) {
                                    "SoundPool cargados: ${audioDiagnostics.soundPoolLoadedCount}/${audioDiagnostics.soundPoolTotalCount}  |  Cache: ${audioDiagnostics.wavCacheBytes} B"
                                } else {
                                    "SoundPool loaded: ${audioDiagnostics.soundPoolLoadedCount}/${audioDiagnostics.soundPoolTotalCount}  |  Cache: ${audioDiagnostics.wavCacheBytes} B"
                                },
                                style = diagStyle,
                                color = emerald
                            )
                            Text(
                                text = if (isSpanish) {
                                    "Última prueba [${audioDiagnostics.lastTestBackend}]: ${audioDiagnostics.lastTestStatus}"
                                } else {
                                    "Last test [${audioDiagnostics.lastTestBackend}]: ${audioDiagnostics.lastTestStatus}"
                                },
                                style = diagStyle,
                                color = if (audioDiagnostics.lastTestStatus.startsWith("ERR")) coral else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                axonSound?.play(SoundCue.UI_TAP)
                                onRefreshAudioDiagnostics()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audio_diag_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSpanish) "Refrescar" else "Refresh", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                axonSound?.play(SoundCue.UI_TAP)
                                val report = audioDiagnostics.formatReport(
                                    activeBackend = state.audioBackend,
                                    enabled = state.soundEnabled,
                                    masterVolume = localVolume,
                                    isSpanish = isSpanish
                                )
                                clipboard.setText(AnnotatedString(report))
                                reportCopied = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audio_diag_copy_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (reportCopied) {
                                    if (isSpanish) "Copiado" else "Copied"
                                } else {
                                    if (isSpanish) "Copiar reporte" else "Copy report"
                                },
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Vibration, contentDescription = null, tint = cyan)
                            Column {
                                Text(
                                    text = if (isSpanish) "Háptica sutil" else "Subtle haptics",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) "Pulso ligero en aciertos y errores" else "Light tap on hits & errors",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.hapticsEnabled,
                            onCheckedChange = { enabled ->
                                axonSound?.play(if (enabled) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                onHapticsToggle(enabled)
                            },
                            modifier = Modifier.testTag("haptics_toggle_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isSpanish) "Probar háptica" else "Test haptics",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { semanticHaptics.play(SemanticHapticType.HIT) },
                            enabled = state.hapticsEnabled,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("test_haptic_hit_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(if (isSpanish) "Acierto" else "Hit", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { semanticHaptics.play(SemanticHapticType.MISS_OR_ERROR) },
                            enabled = state.hapticsEnabled,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("test_haptic_error_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(if (isSpanish) "Error" else "Error", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { semanticHaptics.play(SemanticHapticType.LEVEL_UP) },
                            enabled = state.hapticsEnabled,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("test_haptic_levelup_button"),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text(if (isSpanish) "Nivel" else "Level", maxLines = 1)
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = emerald)
                            Column {
                                Text(
                                    text = if (isSpanish) "Pulso visual en bordes" else "OLED edge visual pulse",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Destello fino en el perímetro (~180 ms) al responder"
                                    } else {
                                        "Subtle perimeter flash (~180 ms) on trial feedback"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.visualEdgePulseEnabled,
                            onCheckedChange = { enabled ->
                                axonSound?.play(if (enabled) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                onVisualEdgePulseToggle(enabled)
                            },
                            modifier = Modifier.testTag("visual_edge_pulse_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.PhonelinkSetup, contentDescription = null, tint = cyan)
                            Column {
                                Text(
                                    text = if (isSpanish) "Modo una mano" else "One-handed mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Reubica los controles de juego en la zona inferior del pulgar"
                                    } else {
                                        "Shifts game controls into the lower thumb zone"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.oneHandedModeEnabled,
                            onCheckedChange = { enabled ->
                                axonSound?.play(if (enabled) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                onOneHandedModeToggle(enabled)
                            },
                            modifier = Modifier.testTag("one_handed_mode_switch")
                        )
                    }
                }
            }

            // Focus Mode & Offline Daily Reminder
            item {
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.32f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.DoNotDisturbOn, contentDescription = null, tint = cyan)
                            Column {
                                Text(
                                    text = if (isSpanish) "Modo sin distracciones" else "Zero-distraction mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Pantalla activa, barra oculta y vertical durante la sesión"
                                    } else {
                                        "Keep awake, hide status bar & lock portrait in session"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.zeroDistractionEnabled,
                            onCheckedChange = { enabled ->
                                axonSound?.play(if (enabled) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                onZeroDistractionToggle(enabled)
                            },
                            modifier = Modifier.testTag("zero_distraction_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = emerald)
                            Column {
                                Text(
                                    text = if (isSpanish) "Recordatorio diario offline" else "Offline daily reminder",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Alarma inexacta diaria · sin permiso exacto"
                                    } else {
                                        "Inexact daily alarm · zero exact-alarm bloat"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.dailyReminderEnabled,
                            onCheckedChange = { enable ->
                                if (!enable) {
                                    reminderDeniedHint = false
                                    onDailyReminderChange(false, state.dailyReminderHour, state.dailyReminderMinute)
                                } else if (DailyReminderScheduler.hasNotificationPermission(context)) {
                                    reminderDeniedHint = false
                                    onDailyReminderChange(true, state.dailyReminderHour, state.dailyReminderMinute)
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier.testTag("daily_reminder_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val formattedTime = "%02d:%02d".format(state.dailyReminderHour, state.dailyReminderMinute)
                    OutlinedButton(
                        onClick = { showTimePickerDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reminder_time_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSpanish) "Hora del recordatorio: $formattedTime" else "Reminder time: $formattedTime",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                    }

                    if (reminderDeniedHint) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isSpanish) {
                                "Permiso de notificaciones denegado. Actívalo en ajustes del sistema para recibir el aviso."
                            } else {
                                "Notification permission denied. Enable it in system settings to receive reminders."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = coral
                        )
                    }
                }
            }

            // Session Length & Tutorial Toggle
            item {
                LabSurfaceCard {
                    Text(
                        text = if (isSpanish) "Duración de sesión" else "Session duration",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(60, 75, 90).forEach { sec ->
                            FilterChip(
                                selected = state.sessionDurationSec == sec,
                                onClick = { onDurationChange(sec) },
                                label = { Text("${sec}s") },
                                modifier = Modifier.testTag("duration_${sec}_chip"),
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = emerald.copy(alpha = 0.22f), selectedLabelColor = emerald)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (isSpanish) "Mostrar guía de 10s" else "Show 10s protocol guide",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (isSpanish) "Breve tutorial antes de cada sesión" else "Brief guide before each session",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = state.showTutorialByDefault, onCheckedChange = onTutorialDefaultChange)
                    }
                }
            }

            // Accessibility & Battery (Ambient Particles + STEM Readout Scale)
            item {
                LabSurfaceCard(borderColor = emerald.copy(alpha = 0.28f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = cyan)
                            Column {
                                Text(
                                    text = if (isSpanish) "Partículas ambientales" else "Ambient particles",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Desactivar ahorra batería en pantallas de 120 Hz"
                                    } else {
                                        "Disable to save battery on 120 Hz displays"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.ambientParticlesEnabled,
                            onCheckedChange = { enabled ->
                                axonSound?.play(if (enabled) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                onAmbientParticlesToggle(enabled)
                            },
                            modifier = Modifier.testTag("ambient_particles_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = cyan)
                            Column {
                                Text(
                                    text = if (isSpanish) "Modo OLED negro puro" else "Pure Black OLED mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Fondo #000000 real para máximo ahorro en AMOLED"
                                    } else {
                                        "True #000000 pixel-off background for AMOLED power savings"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.oledModeEnabled,
                            onCheckedChange = { enabled ->
                                axonSound?.play(if (enabled) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                onOledModeToggle(enabled)
                            },
                            modifier = Modifier.testTag("oled_mode_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = emerald)
                            Column {
                                Text(
                                    text = if (isSpanish) "Preferir 120 Hz" else "Prefer 120 Hz refresh",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Solicita la mayor tasa de refresco en la resolución física actual"
                                    } else {
                                        "Requests highest supported refresh rate at current physical resolution"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.prefer120HzEnabled,
                            onCheckedChange = { enabled ->
                                axonSound?.play(if (enabled) SoundCue.TOGGLE_ON else SoundCue.TOGGLE_OFF)
                                onPrefer120HzToggle(enabled)
                            },
                            modifier = Modifier.testTag("prefer_120hz_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.TextFields, contentDescription = null, tint = emerald)
                        Text(
                            text = if (isSpanish) "Escala de lectura STEM" else "STEM Readout Scale",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StemReadoutScale.entries.forEach { scale ->
                            FilterChip(
                                selected = state.stemReadoutScale == scale,
                                onClick = { onStemReadoutScaleChange(scale) },
                                label = { Text(scale.label(isSpanish)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("readout_scale_${scale.id}_chip"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = emerald.copy(alpha = 0.22f),
                                    selectedLabelColor = emerald
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (isSpanish) "Mutadores Caos (auto ≥85%)" else "Chaos Mutators (auto ≥85%)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (isSpanish) {
                                    "Activa sin pistas, ruido, inverso o tiempo −20% contra mesetas"
                                } else {
                                    "Triggers no-hints, noise, reverse, or −20% timer vs plateaus"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.mutatorsEnabled,
                            onCheckedChange = onMutatorsToggle,
                            modifier = Modifier.testTag("mutators_auto_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (isSpanish) "Desbloquear Paradox Sandbox" else "Unlock Paradox Sandbox",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (isSpanish) {
                                    "Vista previa dev de las 15 paradojas sin alterar maestría"
                                } else {
                                    "Dev preview for all 15 paradoxes without altering mastery"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.paradoxSandboxUnlocked,
                            onCheckedChange = onParadoxSandboxToggle,
                            modifier = Modifier.testTag("paradox_sandbox_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (isSpanish) "Check-in previo a sesión (N=1)" else "Pre-session check-in (N=1)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (isSpanish) {
                                    "Tira opcional de 2 s (sueño, alerta, ejercicio, cafeína) · local"
                                } else {
                                    "Optional 2s strip (sleep, alertness, exercise, caffeine) · local"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.preSessionCheckEnabled,
                            onCheckedChange = onPreSessionCheckToggle,
                            modifier = Modifier.testTag("pre_session_check_switch")
                        )
                    }
                }
            }

            // Offline Badge (tap 5x to reveal 120Hz FrameMetrics Debug toggle)
            item {
                LabSurfaceCard(
                    borderColor = emerald.copy(alpha = 0.4f),
                    modifier = Modifier
                        .testTag("settings_version_card")
                        .clickable {
                            versionTapCount++
                            if (versionTapCount >= 5) {
                                debugPanelRevealed = true
                            }
                        }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.OfflineBolt, contentDescription = null, tint = emerald)
                        Column {
                            Text(
                                text = "AXON-LAB v0.20 • Offline-First",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSpanish) {
                                    "6 protocolos + 15 Labs STEM · SDT d'/c · Háptica semántica."
                                } else {
                                    "6 protocols + 15 STEM Labs · SDT d'/c · Semantic haptics."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (debugPanelRevealed) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = if (isSpanish) "Telemetría 120Hz (Debug)" else "120Hz Telemetry (Debug)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cyan
                                )
                                Text(
                                    text = if (isSpanish) {
                                        "Overlay FrameMetrics real: p95 | p99 | >8.3ms%"
                                    } else {
                                        "Live FrameMetrics overlay: p95 | p99 | >8.3ms%"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.frameMetricsDebugEnabled,
                                onCheckedChange = onFrameMetricsDebugToggle,
                                modifier = Modifier.testTag("frame_metrics_debug_switch")
                            )
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("reset_progress_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = coral)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                    Spacer(modifier = Modifier.padding(4.dp))
                    Text(if (isSpanish) "Reiniciar historial local" else "Reset local history")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    isSpanish: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var hour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf((initialMinute / 5) * 5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isSpanish) "Hora del recordatorio" else "Reminder time")
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { hour = (hour + 1) % 24 },
                        modifier = Modifier.testTag("reminder_hour_inc")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = if (isSpanish) "Sumar hora" else "Increase hour")
                    }
                    Text(
                        text = "%02d".format(hour),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { hour = (hour + 23) % 24 },
                        modifier = Modifier.testTag("reminder_hour_dec")
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = if (isSpanish) "Restar hora" else "Decrease hour")
                    }
                }

                Text(
                    text = ":",
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { minute = (minute + 5) % 60 },
                        modifier = Modifier.testTag("reminder_minute_inc")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = if (isSpanish) "Sumar minutos" else "Increase minutes")
                    }
                    Text(
                        text = "%02d".format(minute),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    IconButton(
                        onClick = { minute = (minute + 55) % 60 },
                        modifier = Modifier.testTag("reminder_minute_dec")
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = if (isSpanish) "Restar minutos" else "Decrease minutes")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(hour, minute) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("reminder_time_confirm")
            ) {
                Text(if (isSpanish) "Guardar" else "Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isSpanish) "Cancelar" else "Cancel")
            }
        }
    )
}
