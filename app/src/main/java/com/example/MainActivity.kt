package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.audio.LocalAxonSound
import com.example.core.audio.SoundCue
import com.example.core.ui.FrameMetricsOverlayPill
import com.example.core.ui.LocalFormulaDrillRecorder
import com.example.core.ui.NeuroBackground
import com.example.core.widget.AxonPulseWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.ui.AppTab
import com.example.ui.LabViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FaqScienceScreen
import com.example.ui.screens.SessionScreen
import com.example.ui.screens.SessionVaultScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StemLabsScreen
import com.example.ui.theme.AxonLabTheme
import com.example.ui.theme.NavBarDark
import com.example.ui.theme.NavBarHairline
import com.example.ui.theme.OledBgPure
import java.util.Locale

/**
 * Symmetrical 24dp hexagonal molecular lattice icon for the Labs tab
 * (1.8dp uniform stroke, rounded caps & joins matching Panel, Ciencia, and Ajustes).
 */
private val LabsIconOutlined: ImageVector by lazy {
    ImageVector.Builder(
        name = "LabsLatticeOutlined",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Outer regular hexagon (strict bilateral & 6-fold symmetry)
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3.2f)
            lineTo(19.62f, 7.6f)
            lineTo(19.62f, 16.4f)
            lineTo(12f, 20.8f)
            lineTo(4.38f, 16.4f)
            lineTo(4.38f, 7.6f)
            close()
        }
        // 3 symmetrical 120° triad spokes meeting the inner ring
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3.2f)
            lineTo(12f, 9.2f)
            moveTo(19.62f, 16.4f)
            lineTo(14.42f, 13.4f)
            moveTo(4.38f, 16.4f)
            lineTo(9.58f, 13.4f)
        }
        // Centered nucleus ring (radius 2.8)
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 9.2f)
            arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 9.2f)
            close()
        }
    }.build()
}

private val LabsIconFilled: ImageVector by lazy {
    ImageVector.Builder(
        name = "LabsLatticeFilled",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.White),
            fillAlpha = 0.22f,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3.2f)
            lineTo(19.62f, 7.6f)
            lineTo(19.62f, 16.4f)
            lineTo(12f, 20.8f)
            lineTo(4.38f, 16.4f)
            lineTo(4.38f, 7.6f)
            close()
        }
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3.2f)
            lineTo(12f, 9.2f)
            moveTo(19.62f, 16.4f)
            lineTo(14.42f, 13.4f)
            moveTo(4.38f, 16.4f)
            lineTo(9.58f, 13.4f)
        }
        path(
            fill = SolidColor(Color.White),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 9.2f)
            arcTo(2.8f, 2.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 9.2f)
            close()
        }
    }.build()
}

class MainActivity : ComponentActivity() {
    private val widgetLaunchAction = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        if (savedInstanceState == null) {
            consumeWidgetAction(intent)
        }

        setContent {
            val vm: LabViewModel = viewModel()
            val state by vm.labState.collectAsStateWithLifecycle()
            val view = LocalView.current
            SideEffect {
                val controller = WindowInsetsControllerCompat(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }

            CompositionLocalProvider(
                LocalFormulaDrillRecorder provides { vm.recordCalibration(it) },
                LocalAxonSound provides vm.soundEngine
            ) {
            AxonLabTheme(oledMode = state.oledModeEnabled) {
                val tab by vm.selectedTab.collectAsStateWithLifecycle()
                val audioDiagnostics by vm.audioDiagnostics.collectAsStateWithLifecycle()
                val selectedPreset by vm.selectedPreset.collectAsStateWithLifecycle()
                val activeSession by vm.activeSession.collectAsStateWithLifecycle()
                val activeRoulette by vm.activeRoulette.collectAsStateWithLifecycle()
                val rouletteSummary by vm.rouletteSummary.collectAsStateWithLifecycle()
                val forcedStemLab by vm.forcedStemLab.collectAsStateWithLifecycle()
                val backupMessage by vm.backupMessage.collectAsStateWithLifecycle()
                val importPreview by vm.importPreview.collectAsStateWithLifecycle()
                val showVault by vm.showVault.collectAsStateWithLifecycle()
                val activeReplaySeed by vm.activeReplaySeed.collectAsStateWithLifecycle()
                val pendingWidgetAction by widgetLaunchAction.collectAsStateWithLifecycle()
                val isSpanish = state.language.isSpanish

                LaunchedEffect(state.prefer120HzEnabled) {
                    applyPreferredRefreshRate(state.prefer120HzEnabled)
                }

                LaunchedEffect(pendingWidgetAction) {
                    val action = pendingWidgetAction ?: return@LaunchedEffect
                    vm.handleWidgetLaunchAction(action)
                    widgetLaunchAction.value = null
                }

                rouletteSummary?.let { summary ->
                    val bBefore = summary.brierBefore?.let { "%.3f".format(Locale.US, it) } ?: "—"
                    val bAfter = summary.brierAfter?.let { "%.3f".format(Locale.US, it) } ?: "—"
                    val deltaText = if (summary.brierBefore != null && summary.brierAfter != null) {
                        val d = summary.brierAfter - summary.brierBefore
                        val sign = if (d >= 0) "+" else ""
                        "$sign${"%.3f".format(Locale.US, d)}"
                    } else "—"
                    val titleText = if (summary.presetLabel != null) {
                        if (isSpanish) "Sesión ${summary.presetLabel} completada" else "${summary.presetLabel} Session Complete"
                    } else {
                        if (isSpanish) "Ruleta Anti-Autopiloto completada" else "Anti-Autopilot Roulette Complete"
                    }
                    AlertDialog(
                        onDismissRequest = { vm.dismissRouletteSummary() },
                        title = { Text(titleText) },
                        text = {
                            Text(
                                if (isSpanish) {
                                    "Pasos: ${summary.stepsCompleted}\nBrier: $bBefore → $bAfter (Δ $deltaText)\nRetirados (7/21/60d): ${summary.retiredCount}\nPuntos ciegos activos: ${summary.blindSpotsCount}"
                                } else {
                                    "Steps: ${summary.stepsCompleted}\nBrier: $bBefore → $bAfter (Δ $deltaText)\nRetired (7/21/60d): ${summary.retiredCount}\nActive blind spots: ${summary.blindSpotsCount}"
                                }
                            )
                        },
                        confirmButton = {
                            Button(onClick = { vm.dismissRouletteSummary() }) {
                                Text("OK")
                            }
                        }
                    )
                }

                BackHandler(enabled = activeSession == null && !showVault && tab != AppTab.DASHBOARD) {
                    vm.selectTab(AppTab.DASHBOARD)
                }

                val primaryAccent = MaterialTheme.colorScheme.primary
                val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant
                val navBg = if (state.oledModeEnabled) OledBgPure else NavBarDark

                NeuroBackground(
                    ambientParticlesEnabled = state.ambientParticlesEnabled,
                    oledModeEnabled = state.oledModeEnabled
                ) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            if (activeSession == null && !showVault) {
                                Surface(
                                    color = navBg,
                                    tonalElevation = 0.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .navigationBarsPadding()
                                    ) {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = NavBarHairline
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val navItems = listOf(
                                                Triple(AppTab.DASHBOARD, if (isSpanish) "Panel" else "Lab", "nav_dashboard"),
                                                Triple(AppTab.LABS, "Labs", "nav_labs"),
                                                Triple(AppTab.FAQ, if (isSpanish) "Ciencia" else "Science", "nav_faq"),
                                                Triple(AppTab.SETTINGS, if (isSpanish) "Ajustes" else "Settings", "nav_settings")
                                            )
                                            navItems.forEach { (itemTab, label, tag) ->
                                                val selected = tab == itemTab
                                                val iconVec = when (itemTab) {
                                                    AppTab.DASHBOARD -> if (selected) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard
                                                    AppTab.LABS -> if (selected) LabsIconFilled else LabsIconOutlined
                                                    AppTab.FAQ -> if (selected) Icons.Rounded.Science else Icons.Outlined.Science
                                                    AppTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 56.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            if (tab != itemTab) {
                                                                vm.soundEngine.play(SoundCue.NAV_TAB)
                                                            }
                                                            vm.selectTab(itemTab)
                                                        }
                                                        .testTag(tag),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        // Sleek glowing top pill indicator
                                                        Box(
                                                            modifier = Modifier
                                                                .width(24.dp)
                                                                .height(2.5.dp)
                                                                .clip(RoundedCornerShape(99.dp))
                                                                .background(if (selected) primaryAccent else Color.Transparent)
                                                        )
                                                        Spacer(modifier = Modifier.height(5.dp))
                                                        // Soft active glow pill behind selected icon
                                                        Box(
                                                            modifier = Modifier
                                                                .width(46.dp)
                                                                .height(28.dp)
                                                                .clip(RoundedCornerShape(999.dp))
                                                                .background(
                                                                    if (selected) primaryAccent.copy(alpha = 0.14f) else Color.Transparent
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = iconVec,
                                                                contentDescription = label,
                                                                tint = if (selected) primaryAccent else inactiveTint,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.height(3.dp))
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontSize = 11.sp,
                                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                            ),
                                                            color = if (selected) primaryAccent else inactiveTint,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            val session = activeSession
                            if (session != null) {
                                SessionScreen(
                                    module = session.module,
                                    difficulty = state.difficultyFor(session.module.id),
                                    durationSec = state.sessionDurationSec,
                                    showTutorialFirst = state.showTutorialByDefault,
                                    soundEnabled = state.soundEnabled,
                                    hapticsEnabled = state.hapticsEnabled,
                                    zeroDistractionEnabled = state.zeroDistractionEnabled,
                                    isSpanish = isSpanish,
                                    audioEngine = vm.audioEngine,
                                    queueStepIndex = session.queueIndex,
                                    queueTotal = if (session.queue.isNotEmpty()) session.queue.size else null,
                                    onToggleMute = { vm.toggleSoundQuick() },
                                    onCommitResult = { mod, prevDiff, res -> vm.commitSessionResult(mod, prevDiff, res) },
                                    onAdvanceOrClose = { vm.advanceOrCloseSession() },
                                    onExit = { vm.exitSession() },
                                    preSessionCheckEnabled = state.preSessionCheckEnabled,
                                    onSessionContextSelected = { vm.setPendingContext(it) },
                                    visualEdgePulseEnabled = state.visualEdgePulseEnabled,
                                    oneHandedModeEnabled = state.oneHandedModeEnabled
                                )
                            } else if (showVault) {
                                SessionVaultScreen(
                                    isSpanish = isSpanish,
                                    sessions = state.sessions,
                                    calibrationRecords = state.calibrationRecords,
                                    onReplayStemSeed = { lab, seed -> vm.replayStemSeed(lab, seed) },
                                    onBack = { vm.closeVault() },
                                    onSaveSessionNote = { modId, ts, note -> vm.updateSessionPostMortem(modId, ts, note) },
                                    onSaveCalibrationNote = { recId, note -> vm.updateCalibrationPostMortem(recId, note) }
                                )
                            } else {
                                Crossfade(targetState = tab, label = "main_tab") { currentTab ->
                                    when (currentTab) {
                                        AppTab.DASHBOARD -> DashboardScreen(
                                            state = state,
                                            onStartModule = { vm.startSingleModule(it) },
                                            onStartDailyRoutine = { vm.startDailyRoutine() },
                                            onStartRoulette = { vm.startRoulette() },
                                            onOpenBlindSpot = { vm.openBlindSpotTarget(it) },
                                            onOpenVault = { vm.openVault() },
                                            selectedPreset = selectedPreset,
                                            onSelectPreset = { vm.selectPreset(it) },
                                            onStartPreset = { vm.startComposedPreset(it) }
                                        )
                                        AppTab.LABS -> StemLabsScreen(
                                            isSpanish = isSpanish,
                                            audioEngine = vm.audioEngine,
                                            readoutScale = state.stemReadoutScale,
                                            stemExamRecords = state.stemExamRecords,
                                            onExamCompleted = { vm.recordStemExamSession(it) },
                                            mutatorsEnabled = state.mutatorsEnabled,
                                            paradoxSandboxUnlocked = state.paradoxSandboxUnlocked,
                                            masteryStates = state.masteryStates,
                                            calibrationRecords = state.calibrationRecords,
                                            onStartRoulette = { vm.startRoulette() },
                                            onCalibrationRecorded = { vm.recordCalibration(it) },
                                            forcedLaunch = forcedStemLab,
                                            isRouletteRun = activeRoulette != null,
                                            onForcedExit = { vm.clearForcedStemLab() },
                                            onRouletteExamFinished = { vm.advanceRouletteFromStemExam() },
                                            preSessionCheckEnabled = state.preSessionCheckEnabled,
                                            onSessionContextSelected = { vm.setPendingContext(it) },
                                            activeReplaySeed = activeReplaySeed,
                                            capstoneRecords = state.capstoneRecords,
                                            onCapstoneCompleted = { vm.recordCapstoneCase(it) }
                                        )
                                        AppTab.FAQ -> FaqScienceScreen(isSpanish = isSpanish)
                                        AppTab.SETTINGS -> SettingsScreen(
                                            state = state,
                                            backupMessage = backupMessage,
                                            onLanguageChange = { vm.setLanguage(it) },
                                            onSoundToggle = { vm.setSoundEnabled(it) },
                                            onHapticsToggle = { vm.setHapticsEnabled(it) },
                                            onZeroDistractionToggle = { vm.setZeroDistractionEnabled(it) },
                                            onAmbientParticlesToggle = { vm.setAmbientParticlesEnabled(it) },
                                            onOledModeToggle = { vm.setOledModeEnabled(it) },
                                            onPrefer120HzToggle = { vm.setPrefer120HzEnabled(it) },
                                            onStemReadoutScaleChange = { vm.setStemReadoutScale(it) },
                                            onMutatorsToggle = { vm.setMutatorsEnabled(it) },
                                            onParadoxSandboxToggle = { vm.setParadoxSandboxUnlocked(it) },
                                            onDailyReminderChange = { enabled, hour, minute ->
                                                vm.setDailyReminder(enabled, hour, minute)
                                            },
                                            onTestSound = { vm.testAudio() },
                                            onDurationChange = { vm.setSessionDuration(it) },
                                            onTutorialDefaultChange = { vm.setShowTutorialByDefault(it) },
                                            onExportBackup = { vm.exportBackupToUri(it) },
                                            onImportBackup = { vm.importBackupFromUri(it) },
                                            onExportMonthlyReport = { vm.exportMonthlyReportToUri(it) },
                                            onResetProgress = { vm.resetProgress() },
                                            onPreSessionCheckToggle = { vm.setPreSessionCheckEnabled(it) },
                                            onOpenVault = { vm.openVault() },
                                            importPreview = importPreview,
                                            onConfirmImportBackup = { merge -> vm.confirmImportBackup(merge) },
                                            onDismissImportPreview = { vm.dismissImportPreview() },
                                            onExportAnkiTsv = { vm.exportAnkiTsvToUri(it) },
                                            onFrameMetricsDebugToggle = { vm.setFrameMetricsDebugEnabled(it) },
                                            onVisualEdgePulseToggle = { vm.setVisualEdgePulseEnabled(it) },
                                            onOneHandedModeToggle = { vm.setOneHandedModeEnabled(it) },
                                            audioDiagnostics = audioDiagnostics,
                                            onAudioBackendChange = { vm.setAudioBackend(it) },
                                            onAudioVolumeChange = { vm.setAudioMasterVolume(it) },
                                            onTestAudioBackend = { vm.testAudioBackend(it) },
                                            onRefreshAudioDiagnostics = { vm.refreshAudioDiagnostics() }
                                        )
                                    }
                                }
                            }
                            if (state.frameMetricsDebugEnabled) {
                                FrameMetricsOverlayPill(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeWidgetAction(intent)
    }

    private fun consumeWidgetAction(intent: Intent?) {
        val action = intent?.getStringExtra(AxonPulseWidgetProvider.EXTRA_LAUNCH_ACTION) ?: return
        intent.removeExtra(AxonPulseWidgetProvider.EXTRA_LAUNCH_ACTION)
        widgetLaunchAction.value = action
    }

    /**
     * Requests the highest refresh rate matching the current physical resolution only.
     * Falls back safely to system default (preferredDisplayModeId = 0) when disabled
     * or on unsupported devices.
     */
    private fun applyPreferredRefreshRate(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val dm = getSystemService(DisplayManager::class.java) ?: return
            val display = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return
            val attrs = window.attributes
            if (!enabled) {
                if (attrs.preferredDisplayModeId != 0) {
                    attrs.preferredDisplayModeId = 0
                    window.attributes = attrs
                }
                return
            }
            val currentMode = display.mode ?: return
            val bestMode = display.supportedModes
                .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (attrs.preferredDisplayModeId != bestMode.modeId) {
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
            }
        }
    }
}
