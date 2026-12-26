package com.example.labs.signals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.audio.ProceduralAudioEngine
import com.example.core.engine.CalibrationRecord
import com.example.core.engine.ChaosMutator
import com.example.core.engine.MutatorEngine
import com.example.core.engine.StemExamSessionRecord
import com.example.core.engine.StemLabId
import com.example.core.engine.StemMode
import com.example.core.engine.StemProgressEngine
import com.example.core.engine.StemReadoutScale
import com.example.core.ui.ConfidenceSlider
import com.example.core.ui.LabSurfaceCard
import com.example.core.ui.MetricPill
import com.example.core.ui.MutatorBadge
import com.example.core.ui.StemExamSummaryCard
import com.example.core.ui.StemFormulaSheet
import com.example.core.ui.StemLabModeBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * SIGNALS-LAB: Fourier DFT, Nyquist-Shannon & Aliasing Lab (Dark/OLED Neuro-Lab, 120Hz Canvas).
 * Zero onDraw allocations; >=48dp touch targets; strictly isolated from Global AXON EMA%.
 */
@Composable
fun SignalsLabScreen(
    isSpanish: Boolean,
    audioEngine: ProceduralAudioEngine,
    readoutScale: StemReadoutScale,
    onExamCompleted: (StemExamSessionRecord) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onCalibrationRecorded: (CalibrationRecord) -> Unit = {},
    activeMutator: ChaosMutator = ChaosMutator.NONE,
    startInExamMode: Boolean = false,
    hideFormulasUntilSubmit: Boolean = false,
    replaySeed: Long? = null
) {
    BackHandler(onBack = onBack)

    val cyan = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val slate = MaterialTheme.colorScheme.onSurfaceVariant

    var mode by remember { mutableStateOf(if (startInExamMode) StemMode.EXAM else StemMode.SANDBOX) }
    var showFormulas by remember { mutableStateOf(false) }

    // --- Sandbox state ---
    var f1Hz by remember { mutableFloatStateOf(12f) }
    var f2Hz by remember { mutableFloatStateOf(38f) }
    var fsHz by remember { mutableFloatStateOf(64f) }
    var nSamples by remember { mutableIntStateOf(32) }
    var applyHann by remember { mutableStateOf(false) }

    val samples = remember(f1Hz, f2Hz, fsHz, nSamples, applyHann) {
        SignalsEngine.sampleDualTone(f1Hz.toDouble(), 1.0, f2Hz.toDouble(), 0.55, fsHz.toDouble(), nSamples, applyHann)
    }
    val spectrum = remember(samples, fsHz) { SignalsEngine.computeDft(samples, fsHz.toDouble()) }
    val aliasF2 = remember(f2Hz, fsHz) { SignalsEngine.aliasFrequency(f2Hz.toDouble(), fsHz.toDouble()) }
    val isF2Aliased = remember(f2Hz, fsHz) { SignalsEngine.isAliasing(f2Hz.toDouble(), fsHz.toDouble()) }

    // Pre-allocated Canvas objects outside onDraw
    val trueWavePath = remember { Path() }
    val aliasWavePath = remember { Path() }
    val aliasDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val trueWaveStroke = remember { Stroke(width = 2.4f) }
    val aliasWaveStroke = remember(aliasDashEffect) { Stroke(width = 2.4f, pathEffect = aliasDashEffect) }
    val barCornerRadius = remember { CornerRadius(4f, 4f) }
    val axisColor = remember(slate) { slate.copy(alpha = 0.3f) }
    val trueWaveColor = remember(cyan) { cyan.copy(alpha = 0.85f) }
    val aliasWaveColor = remember(coral) { coral.copy(alpha = 0.9f) }
    val barMutedColor = remember(emerald) { emerald.copy(alpha = 0.45f) }

    // --- Exam state ---
    val baseSeed = replaySeed ?: 2026_19L
    var examSeed by remember(baseSeed) { mutableLongStateOf(baseSeed) }
    var examQuestions by remember(examSeed) { mutableStateOf(SignalsEngine.generateExamSet(examSeed, StemProgressEngine.EXAM_QUESTION_COUNT)) }
    var qIndex by remember(examSeed) { mutableIntStateOf(0) }
    var selectedOpt by remember(examSeed, qIndex) { mutableStateOf<Int?>(null) }
    var submitted by remember(examSeed, qIndex) { mutableStateOf(false) }
    var correctCount by remember(examSeed) { mutableIntStateOf(0) }
    var streak by remember(examSeed) { mutableIntStateOf(0) }
    var bestStreak by remember(examSeed) { mutableIntStateOf(0) }
    var totalSolveMs by remember(examSeed) { mutableLongStateOf(0L) }
    var qStartMs by remember(examSeed, qIndex) { mutableLongStateOf(System.currentTimeMillis()) }
    var examDone by remember(examSeed) { mutableStateOf(false) }
    val missedHints = remember(examSeed) { mutableStateListOf<String>() }

    val baseTimerSec = if (activeMutator == ChaosMutator.SPEED_PRESSURE) {
        MutatorEngine.adjustedTimerSec(45, activeMutator)
    } else 45
    var remainingSec by remember(examSeed, qIndex, mode) { mutableIntStateOf(baseTimerSec) }

    LaunchedEffect(mode, submitted, examDone, qIndex) {
        if (mode == StemMode.EXAM && !submitted && !examDone) {
            while (remainingSec > 0) {
                delay(1_000L)
                remainingSec--
                if (remainingSec in 1..5) audioEngine.playExamTick()
            }
            if (!submitted) {
                submitted = true
                streak = 0
                val q = examQuestions[qIndex]
                missedHints.add(q.derivation(isSpanish))
                totalSolveMs += (System.currentTimeMillis() - qStartMs).coerceAtLeast(0L)
                audioEngine.playMiss()
            }
        }
    }

    fun restartExam() {
        examSeed = System.currentTimeMillis()
        examQuestions = SignalsEngine.generateExamSet(examSeed, StemProgressEngine.EXAM_QUESTION_COUNT)
        qIndex = 0
        correctCount = 0
        streak = 0
        bestStreak = 0
        totalSolveMs = 0L
        examDone = false
        missedHints.clear()
        selectedOpt = null
        submitted = false
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("signals_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isSpanish) "Volver" else "Back",
                            tint = cyan
                        )
                    }
                    Column {
                        Text(
                            text = "SIGNALS-LAB",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSpanish) "Fourier DFT, Nyquist y Aliasing" else "Fourier DFT, Nyquist & Aliasing",
                            style = MaterialTheme.typography.labelSmall,
                            color = slate
                        )
                    }
                }
                if (activeMutator.isActive) {
                    MutatorBadge(mutator = activeMutator, isSpanish = isSpanish)
                }
            }

            StemLabModeBar(
                labId = StemLabId.SIGNALS,
                mode = mode,
                accent = cyan,
                isSpanish = isSpanish,
                examRemainingSec = if (mode == StemMode.EXAM && !examDone) remainingSec else null,
                examProgressText = if (mode == StemMode.EXAM && !examDone) "${qIndex + 1}/${examQuestions.size}" else null,
                onModeChange = { next ->
                    mode = next
                    if (next == StemMode.EXAM) restartExam()
                },
                onOpenFormulaSheet = {
                    if (!hideFormulasUntilSubmit || submitted || mode == StemMode.SANDBOX) showFormulas = true
                }
            )

            if (mode == StemMode.SANDBOX) {
                // Dual-pane Canvas: Time Domain + Magnitude Spectrum
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.42f)) {
                    Text(
                        text = if (isSpanish) "DOMINIO DEL TIEMPO (continuo vs. muestras vs. alias)" else "TIME DOMAIN (continuous vs. samples vs. alias)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = slate
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                        val w = size.width
                        val h = size.height
                        val mid = h / 2f
                        val durationSec = nSamples.toDouble() / fsHz.toDouble()
                        val ampScale = h * 0.28f

                        drawLine(axisColor, Offset(0f, mid), Offset(w, mid), strokeWidth = 1.2f)

                        // Continuous tone f1
                        trueWavePath.reset()
                        val steps = 160
                        for (i in 0..steps) {
                            val frac = i.toFloat() / steps
                            val t = frac * durationSec
                            val v = sin(2.0 * PI * f1Hz * t) + 0.55 * sin(2.0 * PI * f2Hz * t)
                            val x = frac * w
                            val y = mid - (v.toFloat() * ampScale)
                            if (i == 0) trueWavePath.moveTo(x, y) else trueWavePath.lineTo(x, y)
                        }
                        drawPath(trueWavePath, color = trueWaveColor, style = trueWaveStroke)

                        // Dashed alias wave when f2 aliases
                        if (isF2Aliased) {
                            aliasWavePath.reset()
                            for (i in 0..steps) {
                                val frac = i.toFloat() / steps
                                val t = frac * durationSec
                                val v = 0.55 * sin(2.0 * PI * aliasF2 * t)
                                val x = frac * w
                                val y = mid - (v.toFloat() * ampScale)
                                if (i == 0) aliasWavePath.moveTo(x, y) else aliasWavePath.lineTo(x, y)
                            }
                            drawPath(aliasWavePath, color = aliasWaveColor, style = aliasWaveStroke)
                        }

                        // Discrete sample dots
                        for (i in 0 until nSamples) {
                            val x = (i.toFloat() / (nSamples - 1).coerceAtLeast(1)) * w
                            val y = mid - (samples[i].toFloat() * ampScale)
                            drawCircle(color = emerald, radius = 4.2f, center = Offset(x, y))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isSpanish) "ESPECTRO DE MAGNITUD DFT |X[k]| (línea ámbar = Nyquist fₛ/2)" else "DFT MAGNITUDE SPECTRUM |X[k]| (amber line = Nyquist fₛ/2)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = slate
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val maxMag = remember(spectrum) { (spectrum.singleSidedMag.maxOrNull() ?: 1.0).coerceAtLeast(0.5) }
                    Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                        val w = size.width
                        val h = size.height
                        val bins = spectrum.singleSidedMag.size
                        val barW = (w / bins.coerceAtLeast(1)).coerceAtLeast(3f)

                        for (k in 0 until bins) {
                            val fracH = (spectrum.singleSidedMag[k] / maxMag).toFloat().coerceIn(0f, 1f)
                            val bh = fracH * (h - 14f)
                            val bx = k * barW + barW * 0.15f
                            val isPeak = fracH > 0.35f
                            drawRoundRect(
                                color = if (isPeak) cyan else barMutedColor,
                                topLeft = Offset(bx, h - bh),
                                size = Size((barW * 0.7f).coerceAtLeast(2f), bh.coerceAtLeast(2f)),
                                cornerRadius = barCornerRadius
                            )
                        }
                        // Nyquist edge marker at right side (fs/2)
                        drawLine(amber, Offset(w - 2f, 0f), Offset(w - 2f, h), strokeWidth = 3f)
                    }
                }

                val binResLabel = remember(spectrum.binResolutionHz) { String.format(Locale.US, "%.2f Hz", spectrum.binResolutionHz) }
                val aliasLabel = remember(aliasF2) { String.format(Locale.US, "%.1f Hz", aliasF2) }
                val parsevalLabel = remember(spectrum.parsevalError) {
                    if (spectrum.parsevalError < 1e-6) "OK" else String.format(Locale.US, "%.1e", spectrum.parsevalError)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricPill(
                        label = "Δf = fₛ/N",
                        value = binResLabel,
                        accent = cyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = if (isF2Aliased) "f₂ ALIAS" else "f₂ OK",
                        value = aliasLabel,
                        accent = if (isF2Aliased) coral else emerald,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Parseval",
                        value = parsevalLabel,
                        accent = emerald,
                        modifier = Modifier.weight(1f)
                    )
                }

                LabSurfaceCard {
                    Text(
                        text = "f₁ = ${f1Hz.roundToInt()} Hz · f₂ = ${f2Hz.roundToInt()} Hz · fₛ = ${fsHz.roundToInt()} Hz",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = (12f * readoutScale.multiplier).sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Slider(value = f1Hz, onValueChange = { f1Hz = it }, valueRange = 2f..40f)
                    Slider(value = f2Hz, onValueChange = { f2Hz = it }, valueRange = 5f..90f)
                    Slider(value = fsHz, onValueChange = { fsHz = it }, valueRange = 24f..140f)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(24, 32, 48, 64).forEach { nOpt ->
                            FilterChip(
                                selected = nSamples == nOpt,
                                onClick = { nSamples = nOpt },
                                label = { Text("N=$nOpt", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FilterChip(
                        selected = applyHann,
                        onClick = { applyHann = !applyHann },
                        label = {
                            Text(
                                text = if (isSpanish) "Ventana Hann (${if (applyHann) "ON" else "OFF"})" else "Hann Window (${if (applyHann) "ON" else "OFF"})"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("signals_hann_toggle"),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = amber.copy(alpha = 0.22f), selectedLabelColor = amber)
                    )
                }
            } else if (examDone) {
                val avgMs = if (examQuestions.isNotEmpty()) totalSolveMs / examQuestions.size else 0L
                StemExamSummaryCard(
                    labCode = "SIGNALS-LAB",
                    correctCount = correctCount,
                    totalCount = examQuestions.size,
                    avgSolveMs = avgMs,
                    missedHints = missedHints,
                    accent = cyan,
                    isSpanish = isSpanish,
                    onRetryExam = { restartExam() },
                    onBackToSandbox = { mode = StemMode.SANDBOX }
                )
            } else {
                val q = examQuestions[qIndex]
                LabSurfaceCard(borderColor = cyan.copy(alpha = 0.45f)) {
                    Text(
                        text = q.prompt(isSpanish),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                q.options(isSpanish).forEachIndexed { idx, opt ->
                    val isSel = selectedOpt == idx
                    val isOk = idx == q.correctOptionIndex
                    val border = when {
                        submitted && isOk -> emerald
                        submitted && isSel && !isOk -> coral
                        isSel -> cyan
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    }
                    Surface(
                        onClick = { if (!submitted) selectedOpt = idx },
                        enabled = !submitted,
                        shape = RoundedCornerShape(12.dp),
                        color = border.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, border),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("signals_exam_opt_$idx")
                    ) {
                        Text(
                            text = opt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }

                if (selectedOpt != null && !submitted) {
                    ConfidenceSlider(
                        accent = cyan,
                        isSpanish = isSpanish,
                        onConfirm = { conf ->
                            val ok = selectedOpt == q.correctOptionIndex
                            submitted = true
                            totalSolveMs += (System.currentTimeMillis() - qStartMs).coerceAtLeast(0L)
                            if (ok) {
                                correctCount++
                                streak++
                                if (streak > bestStreak) bestStreak = streak
                                audioEngine.playStemExactMatch()
                            } else {
                                streak = 0
                                missedHints.add(q.derivation(isSpanish))
                                audioEngine.playMiss()
                            }
                            onCalibrationRecorded(
                                CalibrationRecord(
                                    id = "sig_${examSeed}_$qIndex",
                                    moduleId = StemLabId.SIGNALS.registryId,
                                    conceptTag = q.conceptTag,
                                    confidence = conf,
                                    correct = ok,
                                    timestampMs = System.currentTimeMillis(),
                                    replaySeed = if (ok) null else q.replaySeed
                                )
                            )
                        },
                        onCancel = { selectedOpt = null }
                    )
                }

                if (submitted) {
                    val ok = selectedOpt == q.correctOptionIndex
                    LabSurfaceCard(borderColor = (if (ok) emerald else coral).copy(alpha = 0.55f)) {
                        Text(
                            text = if (ok) (if (isSpanish) "Exacto" else "Exact") else (if (isSpanish) "Derivación:" else "Derivation:"),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (ok) emerald else coral,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = q.derivation(isSpanish),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Button(
                        onClick = {
                            if (qIndex < examQuestions.lastIndex) {
                                qIndex++
                                selectedOpt = null
                                submitted = false
                                remainingSec = baseTimerSec
                                qStartMs = System.currentTimeMillis()
                            } else {
                                examDone = true
                                val avgMs = if (examQuestions.isNotEmpty()) totalSolveMs / examQuestions.size else 0L
                                onExamCompleted(
                                    StemExamSessionRecord(
                                        labId = StemLabId.SIGNALS,
                                        timestampMs = System.currentTimeMillis(),
                                        totalQuestions = examQuestions.size,
                                        correctAnswers = correctCount,
                                        bestStreak = bestStreak,
                                        avgSolveMs = avgMs
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (qIndex < examQuestions.lastIndex) (if (isSpanish) "Siguiente" else "Next") else (if (isSpanish) "Ver resumen" else "View summary"))
                    }
                }
            }
        }
    }

    if (showFormulas) {
        StemFormulaSheet(
            labId = StemLabId.SIGNALS,
            isSpanish = isSpanish,
            onDismiss = { showFormulas = false },
            onCalibrationRecorded = onCalibrationRecorded
        )
    }
}
