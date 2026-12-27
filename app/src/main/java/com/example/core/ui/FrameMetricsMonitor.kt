package com.example.core.ui

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.util.Locale

data class FrameMetricsSnapshot(
    val sampleCount: Int = 0,
    val p50Ms: Double = 0.0,
    val p95Ms: Double = 0.0,
    val p99Ms: Double = 0.0,
    val overBudgetPct: Double = 0.0
)

/**
 * Zero-allocation 120Hz frame-timing ring buffer (240 samples).
 * Writes raw TOTAL_DURATION ms directly inside OnFrameMetricsAvailableListener
 * without allocating objects on the frame callback thread.
 */
class FrameMetricsRingBuffer(private val capacity: Int = 240) {
    private val samples = DoubleArray(capacity)
    private val scratch = DoubleArray(capacity)
    private var writeIndex = 0
    private var count = 0
    private val lock = Any()

    fun recordMs(durationMs: Double) {
        if (!durationMs.isFinite() || durationMs <= 0.0) return
        synchronized(lock) {
            samples[writeIndex] = durationMs
            writeIndex = (writeIndex + 1) % capacity
            if (count < capacity) count++
        }
    }

    fun snapshot(budgetMs: Double = 8.333): FrameMetricsSnapshot {
        val n: Int
        synchronized(lock) {
            n = count
            if (n == 0) return FrameMetricsSnapshot()
            for (i in 0 until n) {
                scratch[i] = samples[i]
            }
        }
        // In-place insertion sort on scratch slice avoids boxed List allocations.
        var overBudget = 0
        for (i in 0 until n) {
            if (scratch[i] > budgetMs) overBudget++
        }
        scratch.sort(0, n)
        return FrameMetricsSnapshot(
            sampleCount = n,
            p50Ms = percentileSorted(scratch, n, 0.50),
            p95Ms = percentileSorted(scratch, n, 0.95),
            p99Ms = percentileSorted(scratch, n, 0.99),
            overBudgetPct = (overBudget.toDouble() / n.toDouble()) * 100.0
        )
    }

    private fun percentileSorted(sorted: DoubleArray, size: Int, p: Double): Double {
        if (size <= 0) return 0.0
        val idx = ((size - 1) * p).toInt().coerceIn(0, size - 1)
        return sorted[idx]
    }
}

/**
 * Compact translucent debug corner pill showing real Window FrameMetrics (p95 | p99 | >8.3ms%).
 * Automatically attaches on ON_RESUME and detaches/cleans HandlerThread on ON_STOP or dispose.
 */
@Composable
fun FrameMetricsOverlayPill(
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return

    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ringBuffer = remember { FrameMetricsRingBuffer(capacity = 240) }
    var snapshot by remember { mutableStateOf(FrameMetricsSnapshot()) }

    DisposableEffect(view, lifecycleOwner) {
        val window: Window? = (view.context as? Activity)?.window
        var handlerThread: HandlerThread? = null
        var handler: Handler? = null
        var attached = false

        val listener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
            val durationNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
            if (durationNs > 0L) {
                ringBuffer.recordMs(durationNs / 1_000_000.0)
            }
        }

        fun startMonitoring() {
            if (attached || window == null) return
            val thread = HandlerThread("axon-frame-metrics")
            thread.start()
            val h = Handler(thread.looper)
            runCatching {
                window.addOnFrameMetricsAvailableListener(listener, h)
                handlerThread = thread
                handler = h
                attached = true
            }.onFailure {
                thread.quitSafely()
            }
        }

        fun stopMonitoring() {
            if (!attached) return
            attached = false
            runCatching {
                window?.removeOnFrameMetricsAvailableListener(listener)
            }
            handler?.removeCallbacksAndMessages(null)
            handlerThread?.quitSafely()
            handler = null
            handlerThread = null
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> startMonitoring()
                Lifecycle.Event.ON_STOP -> stopMonitoring()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startMonitoring()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopMonitoring()
        }
    }

    LaunchedEffect(ringBuffer) {
        while (true) {
            delay(500L)
            snapshot = ringBuffer.snapshot(budgetMs = 8.333)
        }
    }

    val cyan = MaterialTheme.colorScheme.primary
    val amber = MaterialTheme.colorScheme.tertiary
    val coral = MaterialTheme.colorScheme.error
    val pillColor = when {
        snapshot.overBudgetPct > 15.0 -> coral
        snapshot.overBudgetPct > 5.0 -> amber
        else -> cyan
    }
    val text = remember(snapshot) {
        if (snapshot.sampleCount == 0) {
            "120Hz | — | — | —"
        } else {
            String.format(
                Locale.US,
                "p95 %.1f | p99 %.1f | >8.3ms %.0f%%",
                snapshot.p95Ms,
                snapshot.p99Ms,
                snapshot.overBudgetPct
            )
        }
    }

    Surface(
        modifier = modifier.testTag("frame_metrics_debug_pill"),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = pillColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
