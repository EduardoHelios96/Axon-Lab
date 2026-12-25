package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.ui.NeuroBackground
import com.example.core.widget.AxonPulseWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.ui.AppTab
import com.example.ui.LabViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FaqScienceScreen
import com.example.ui.screens.SessionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StemLabsScreen
import com.example.ui.theme.AxonLabTheme
import java.util.Locale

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

            AxonLabTheme(oledMode = state.oledModeEnabled) {
                val tab by vm.selectedTab.collectAsStateWithLifecycle()
                val activeSession by vm.activeSession.collectAsStateWithLifecycle()
                val activeRoulette by vm.activeRoulette.collectAsStateWithLifecycle()
                val rouletteSummary by vm.rouletteSummary.collectAsStateWithLifecycle()
                val forcedStemLab by vm.forcedStemLab.collectAsStateWithLifecycle()
                val backupMessage by vm.backupMessage.collectAsStateWithLifecycle()
                val pendingWidgetAction by widgetLaunchAction.collectAsStateWithLifecycle()
                val isSpanish = state.language.isSpanish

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
                    AlertDialog(
                        onDismissRequest = { vm.dismissRouletteSummary() },
                        title = { Text(if (isSpanish) "Ruleta Anti-Autopiloto completada" else "Anti-Autopilot Roulette Complete") },
                        text = {
                            Text(
                                if (isSpanish) {
                                    "Pasos: ${summary.stepsCompleted}/3\nBrier: $bBefore → $bAfter (Δ $deltaText)\nRetirados (7/21/60d): ${summary.retiredCount}\nPuntos ciegos activos: ${summary.blindSpotsCount}"
                                } else {
                                    "Steps: ${summary.stepsCompleted}/3\nBrier: $bBefore → $bAfter (Δ $deltaText)\nRetired (7/21/60d): ${summary.retiredCount}\nActive blind spots: ${summary.blindSpotsCount}"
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

                BackHandler(enabled = activeSession == null && tab != AppTab.DASHBOARD) {
                    vm.selectTab(AppTab.DASHBOARD)
                }

                val navColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )

                NeuroBackground(
                    ambientParticlesEnabled = state.ambientParticlesEnabled,
                    oledModeEnabled = state.oledModeEnabled
                ) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            if (activeSession == null) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    NavigationBarItem(
                                        selected = tab == AppTab.DASHBOARD,
                                        onClick = { vm.selectTab(AppTab.DASHBOARD) },
                                        modifier = Modifier.testTag("nav_dashboard"),
                                        icon = { Icon(if (tab == AppTab.DASHBOARD) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard, null) },
                                        label = { Text(if (isSpanish) "Panel" else "Lab") },
                                        colors = navColors
                                    )
                                    NavigationBarItem(
                                        selected = tab == AppTab.LABS,
                                        onClick = { vm.selectTab(AppTab.LABS) },
                                        modifier = Modifier.testTag("nav_labs"),
                                        icon = { Icon(if (tab == AppTab.LABS) Icons.Rounded.Biotech else Icons.Outlined.Biotech, null) },
                                        label = { Text("Labs") },
                                        colors = navColors
                                    )
                                    NavigationBarItem(
                                        selected = tab == AppTab.FAQ,
                                        onClick = { vm.selectTab(AppTab.FAQ) },
                                        modifier = Modifier.testTag("nav_faq"),
                                        icon = { Icon(if (tab == AppTab.FAQ) Icons.Rounded.Science else Icons.Outlined.Science, null) },
                                        label = { Text(if (isSpanish) "Ciencia" else "Science") },
                                        colors = navColors
                                    )
                                    NavigationBarItem(
                                        selected = tab == AppTab.SETTINGS,
                                        onClick = { vm.selectTab(AppTab.SETTINGS) },
                                        modifier = Modifier.testTag("nav_settings"),
                                        icon = { Icon(if (tab == AppTab.SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings, null) },
                                        label = { Text(if (isSpanish) "Ajustes" else "Settings") },
                                        colors = navColors
                                    )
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
                                    onExit = { vm.exitSession() }
                                )
                            } else {
                                Crossfade(targetState = tab, label = "main_tab") { currentTab ->
                                    when (currentTab) {
                                        AppTab.DASHBOARD -> DashboardScreen(
                                            state = state,
                                            onStartModule = { vm.startSingleModule(it) },
                                            onStartDailyRoutine = { vm.startDailyRoutine() },
                                            onStartRoulette = { vm.startRoulette() },
                                            onOpenBlindSpot = { vm.openBlindSpotTarget(it) }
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
                                            onRouletteExamFinished = { vm.advanceRouletteFromStemExam() }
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
                                            onResetProgress = { vm.resetProgress() }
                                        )
                                    }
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
}
