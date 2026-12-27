package com.example.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class AudioDiagnostics(
    val streamMusicVol: Int = 0,
    val streamMusicMax: Int = 15,
    val ringerModeLabel: String = "UNKNOWN",
    val audioModeLabel: String = "UNKNOWN",
    val isMusicActive: Boolean = false,
    val outputDevices: List<String> = emptyList(),
    val audioFocusStatus: String = "NOT_REQUESTED",
    val soundPoolLoadedCount: Int = 0,
    val soundPoolTotalCount: Int = SoundCue.entries.size,
    val wavCacheBytes: Long = 0L,
    val lastTestBackend: String = "—",
    val lastTestStatus: String = "Idle",
    val lastTimestamp: Long = 0L
) {
    fun formatReport(
        activeBackend: AudioBackend,
        enabled: Boolean,
        masterVolume: Float,
        isSpanish: Boolean
    ): String {
        val ts = if (lastTimestamp > 0L) {
            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(lastTimestamp))
        } else "—"
        val volPct = (masterVolume * 100f).toInt().coerceIn(0, 100)
        val devices = if (outputDevices.isEmpty()) (if (isSpanish) "Ninguno" else "None") else outputDevices.joinToString(", ")
        return buildString {
            appendLine("AXON-LAB Audio Diagnostic ($ts)")
            appendLine("Enabled: $enabled | Backend: ${activeBackend.label} | Gain: $volPct%")
            appendLine("STREAM_MUSIC: $streamMusicVol/$streamMusicMax | Ringer: $ringerModeLabel | Mode: $audioModeLabel")
            appendLine("MusicActive: $isMusicActive | Focus: $audioFocusStatus")
            appendLine("Outputs: $devices")
            appendLine("SoundPool: $soundPoolLoadedCount/$soundPoolTotalCount | WAV cache: ${wavCacheBytes}B")
            append("LastTest [$lastTestBackend]: $lastTestStatus")
        }
    }
}

val LocalAxonSound = staticCompositionLocalOf<AxonSoundEngine?> { null }

/**
 * 3-Backend Ornamental Global Audio Bus for AXON-LAB.
 * Supports SoundPool (WAV cache, default), ToneGenerator, and AudioTrack (MODE_STATIC)
 * with live AudioManager telemetry and zero silent exception swallowing.
 * Never blocks the UI thread and never affects scoring, timers, or EMA.
 */
class AxonSoundEngine(context: Context) {

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? = runCatching {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.onFailure { recordError("INIT", "AudioManager unavailable", it) }.getOrNull()

    private val cacheDir: File = File(appContext.cacheDir, "axon_sfx")
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "axon-audio-bus").apply { isDaemon = true }
    }
    private val released = AtomicBoolean(false)

    @Volatile
    var isEnabled: Boolean = true

    @Volatile
    var backend: AudioBackend = AudioBackend.SOUND_POOL

    @Volatile
    var masterVolume: Float = DEFAULT_MASTER_VOLUME

    private val lastPlayMs = ConcurrentHashMap<SoundCue, Long>()
    private val sampleIds = ConcurrentHashMap<SoundCue, Int>()
    private val sampleToCue = ConcurrentHashMap<Int, SoundCue>()
    private val loadedSamples = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var soundPool: SoundPool? = null

    @Volatile
    private var activeFocusRequest: AudioFocusRequest? = null

    @Volatile
    private var lastFocusStatus: String = "NOT_REQUESTED"

    @Volatile
    private var lastTestBackend: String = "—"

    @Volatile
    private var lastTestStatus: String = "Idle"

    @Volatile
    private var lastTimestamp: Long = 0L

    private val _diagnostics = MutableStateFlow(AudioDiagnostics())
    val diagnostics: StateFlow<AudioDiagnostics> = _diagnostics.asStateFlow()

    init {
        executor.execute {
            initSoundPoolLocked()
            refreshDiagnosticsInternal()
        }
    }

    fun play(cue: SoundCue) {
        if (!isEnabled || released.get()) return
        val now = SystemClock.elapsedRealtime()
        val prev = lastPlayMs[cue] ?: 0L
        if (now - prev < DEBOUNCE_MS) return
        lastPlayMs[cue] = now

        val chosen = backend
        val vol = masterVolume.coerceIn(0f, 1f)
        if (vol <= 0.001f) return

        executor.execute {
            if (released.get()) return@execute
            when (chosen) {
                AudioBackend.SOUND_POOL -> playViaSoundPool(cue, vol, isExplicitTest = false)
                AudioBackend.TONE_GEN -> playViaToneGenerator(cue, vol, isExplicitTest = false)
                AudioBackend.AUDIO_TRACK -> playViaAudioTrack(cue, vol, isExplicitTest = false)
            }
        }
    }

    /**
     * Forces playback of the unmistakable 600ms TEST_CHIME through the requested backend
     * regardless of active preference or mute toggle, updating live diagnostics.
     */
    fun testBackend(target: AudioBackend) {
        if (released.get()) return
        val vol = masterVolume.coerceIn(0.15f, 1f)
        executor.execute {
            if (released.get()) return@execute
            when (target) {
                AudioBackend.SOUND_POOL -> playViaSoundPool(SoundCue.TEST_CHIME, vol, isExplicitTest = true)
                AudioBackend.TONE_GEN -> playViaToneGenerator(SoundCue.TEST_CHIME, vol, isExplicitTest = true)
                AudioBackend.AUDIO_TRACK -> playViaAudioTrack(SoundCue.TEST_CHIME, vol, isExplicitTest = true)
            }
        }
    }

    fun refreshDiagnostics() {
        if (released.get()) return
        executor.execute {
            if (!released.get()) {
                refreshDiagnosticsInternal()
            }
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        executor.execute {
            runCatching {
                soundPool?.release()
                soundPool = null
                loadedSamples.clear()
                sampleIds.clear()
                sampleToCue.clear()
            }.onFailure {
                Log.w(TAG, "SoundPool release failed: ${it.javaClass.simpleName}: ${it.message}")
            }
            abandonFocusQuietly()
        }
        executor.shutdown()
    }

    private fun initSoundPoolLocked() {
        try {
            if (!cacheDir.exists() && !cacheDir.mkdirs()) {
                val msg = "Failed to create cache dir: ${cacheDir.absolutePath}"
                Log.w(TAG, msg)
                lastTestBackend = AudioBackend.SOUND_POOL.label
                lastTestStatus = "ERR: $msg"
                lastTimestamp = System.currentTimeMillis()
                return
            }

            soundPool?.let { old ->
                runCatching { old.release() }.onFailure {
                    Log.w(TAG, "Old SoundPool release failed: ${it.javaClass.simpleName}: ${it.message}")
                }
            }
            loadedSamples.clear()
            sampleIds.clear()
            sampleToCue.clear()

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val pool = SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(attrs)
                .build()

            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    loadedSamples.add(sampleId)
                } else {
                    val cueName = sampleToCue[sampleId]?.name ?: "id=$sampleId"
                    val msg = "SoundPool load failed ($cueName, status=$status)"
                    Log.w(TAG, msg)
                    lastTestBackend = AudioBackend.SOUND_POOL.label
                    lastTestStatus = "ERR: $msg"
                    lastTimestamp = System.currentTimeMillis()
                }
                refreshDiagnosticsInternal()
            }

            soundPool = pool

            for (cue in SoundCue.entries) {
                val wavFile = File(cacheDir, cue.fileName)
                if (!wavFile.exists() || wavFile.length() <= PcmWavBuilder.HEADER_SIZE_BYTES) {
                    val bytes = PcmWavBuilder.buildWav(cue)
                    wavFile.writeBytes(bytes)
                }
                val id = pool.load(wavFile.absolutePath, 1)
                sampleIds[cue] = id
                sampleToCue[id] = cue
            }
        } catch (t: Throwable) {
            recordError(AudioBackend.SOUND_POOL.label, "initSoundPool", t)
        }
    }

    private fun playViaSoundPool(cue: SoundCue, volume: Float, isExplicitTest: Boolean) {
        val label = AudioBackend.SOUND_POOL.label
        try {
            val wavFile = File(cacheDir, cue.fileName)
            var pool = soundPool
            if (pool == null || !wavFile.exists() || wavFile.length() <= PcmWavBuilder.HEADER_SIZE_BYTES) {
                initSoundPoolLocked()
                pool = soundPool
            }
            if (pool == null) {
                recordStatus(label, "ERR: SoundPool null after re-init", isExplicitTest)
                return
            }

            val sampleId = sampleIds[cue]
            if (sampleId == null || !loadedSamples.contains(sampleId)) {
                val pendingMsg = "PENDING: SoundPool sample ${cue.name} still loading (${loadedSamples.size}/${SoundCue.entries.size})"
                Log.w(TAG, pendingMsg)
                recordStatus(label, pendingMsg, isExplicitTest)
                return
            }

            val focus = if (isExplicitTest) requestTransientFocus() else lastFocusStatus
            val streamId = pool.play(sampleId, volume, volume, 1, 0, 1.0f)
            val volStr = musicVolumeRatio()
            if (streamId > 0) {
                recordStatus(label, "OK: playId=$streamId, focus=$focus, vol=$volStr", isExplicitTest)
            } else {
                val err = "ERR: SoundPool.play returned 0 (cue=${cue.name}, focus=$focus, vol=$volStr)"
                Log.w(TAG, err)
                recordStatus(label, err, isExplicitTest)
            }
        } catch (t: Throwable) {
            recordError(label, cue.name, t, forceUpdate = isExplicitTest)
        }
    }

    private fun playViaToneGenerator(cue: SoundCue, volume: Float, isExplicitTest: Boolean) {
        val label = AudioBackend.TONE_GEN.label
        var tg: ToneGenerator? = null
        try {
            val focus = if (isExplicitTest) requestTransientFocus() else lastFocusStatus
            val gainInt = (volume * 100f).toInt().coerceIn(10, 100)
            tg = ToneGenerator(AudioManager.STREAM_MUSIC, gainInt)
            val volStr = musicVolumeRatio()

            if (cue == SoundCue.TEST_CHIME) {
                val ok1 = tg.startTone(ToneGenerator.TONE_PROP_ACK, 260)
                Thread.sleep(290L)
                val ok2 = tg.startTone(ToneGenerator.TONE_CDMA_CONFIRM, 300)
                Thread.sleep(360L)
                recordStatus(label, "OK: start1=$ok1, start2=$ok2, focus=$focus, vol=$volStr", isExplicitTest)
            } else {
                val (toneType, durMs) = mapToneCue(cue)
                val started = tg.startTone(toneType, durMs)
                Thread.sleep(durMs.toLong() + 50L)
                if (started) {
                    recordStatus(label, "OK: tone=$toneType, focus=$focus, vol=$volStr", isExplicitTest)
                } else {
                    recordStatus(label, "ERR: ToneGenerator.startTone false (tone=$toneType)", isExplicitTest)
                }
            }
        } catch (t: Throwable) {
            recordError(label, cue.name, t, forceUpdate = isExplicitTest)
        } finally {
            runCatching { tg?.release() }.onFailure {
                Log.w(TAG, "ToneGenerator release failed: ${it.javaClass.simpleName}: ${it.message}")
            }
        }
    }

    private fun playViaAudioTrack(cue: SoundCue, volume: Float, isExplicitTest: Boolean) {
        val label = AudioBackend.AUDIO_TRACK.label
        var track: AudioTrack? = null
        try {
            val focus = if (isExplicitTest) requestTransientFocus() else lastFocusStatus
            val raw = PcmWavBuilder.synthesizeCue(cue)
            val minBufBytes = AudioTrack.getMinBufferSize(
                PcmWavBuilder.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufBytes <= 0) {
                recordStatus(label, "ERR: getMinBufferSize=$minBufBytes", isExplicitTest)
                return
            }

            val minSamples = (minBufBytes + 1) / 2
            val paddedSize = maxOf(raw.size, minSamples)
            val padded = if (paddedSize > raw.size) raw.copyOf(paddedSize) else raw
            val bufferBytes = padded.size * 2

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val format = AudioFormat.Builder()
                .setSampleRate(PcmWavBuilder.SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufferBytes)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                recordStatus(label, "ERR: AudioTrack state=${track.state} (minBuf=$minBufBytes)", isExplicitTest)
                return
            }

            val written = track.write(padded, 0, padded.size)
            if (written <= 0) {
                recordStatus(label, "ERR: AudioTrack.write=$written (buf=$bufferBytes)", isExplicitTest)
                return
            }

            track.setVolume(volume)
            track.play()
            val sleepMs = (padded.size * 1000L) / PcmWavBuilder.SAMPLE_RATE + 180L
            Thread.sleep(sleepMs)

            val volStr = musicVolumeRatio()
            recordStatus(
                label,
                "OK: written=$written, minBuf=$minBufBytes, focus=$focus, vol=$volStr",
                isExplicitTest
            )
        } catch (t: Throwable) {
            recordError(label, cue.name, t, forceUpdate = isExplicitTest)
        } finally {
            runCatching {
                track?.let { tr ->
                    if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        tr.stop()
                    }
                    tr.release()
                }
            }.onFailure {
                Log.w(TAG, "AudioTrack release failed: ${it.javaClass.simpleName}: ${it.message}")
            }
        }
    }

    private fun mapToneCue(cue: SoundCue): Pair<Int, Int> = when (cue) {
        SoundCue.UI_TAP -> ToneGenerator.TONE_PROP_BEEP to 70
        SoundCue.NAV_TAB -> ToneGenerator.TONE_PROP_BEEP2 to 85
        SoundCue.TOGGLE_ON -> ToneGenerator.TONE_PROP_ACK to 90
        SoundCue.TOGGLE_OFF -> ToneGenerator.TONE_PROP_NACK to 90
        SoundCue.STIMULUS -> ToneGenerator.TONE_PROP_BEEP to 65
        SoundCue.HIT -> ToneGenerator.TONE_PROP_ACK to 150
        SoundCue.MISS -> ToneGenerator.TONE_PROP_NACK to 190
        SoundCue.SNAP -> ToneGenerator.TONE_SUP_PIP to 85
        SoundCue.LEVEL_UP -> ToneGenerator.TONE_CDMA_CONFIRM to 260
        SoundCue.TEST_CHIME -> ToneGenerator.TONE_CDMA_CONFIRM to 500
    }

    private fun requestTransientFocus(): String {
        val am = audioManager ?: return "FAILED".also { lastFocusStatus = it }
        return try {
            val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setOnAudioFocusChangeListener { }
                    .build()
                activeFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
            val label = when (res) {
                AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "GRANTED"
                AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> "DELAYED"
                else -> "FAILED"
            }
            lastFocusStatus = label
            label
        } catch (t: Throwable) {
            Log.w(TAG, "requestAudioFocus failed: ${t.javaClass.simpleName}: ${t.message}")
            lastFocusStatus = "ERR"
            "ERR"
        }
    }

    private fun abandonFocusQuietly() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }.onFailure {
            Log.w(TAG, "abandonAudioFocus failed: ${it.javaClass.simpleName}: ${it.message}")
        }
    }

    private fun recordStatus(backendLabel: String, status: String, forceUpdate: Boolean) {
        if (forceUpdate || lastTestStatus == "Idle" || status.startsWith("ERR")) {
            lastTestBackend = backendLabel
            lastTestStatus = status
            lastTimestamp = System.currentTimeMillis()
            refreshDiagnosticsInternal()
        }
    }

    private fun recordError(backendLabel: String, contextTag: String, throwable: Throwable, forceUpdate: Boolean = true) {
        val msg = "ERR: ${throwable.javaClass.simpleName} ($contextTag) ${throwable.message.orEmpty().trim()}"
        Log.w(TAG, "[$backendLabel] $msg", throwable)
        if (forceUpdate || lastTestStatus == "Idle") {
            lastTestBackend = backendLabel
            lastTestStatus = msg
            lastTimestamp = System.currentTimeMillis()
            refreshDiagnosticsInternal()
        }
    }

    private fun musicVolumeRatio(): String {
        val am = audioManager ?: return "?/?"
        return runCatching {
            val v = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val m = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            "$v/$m"
        }.getOrDefault("?/?")
    }

    private fun refreshDiagnosticsInternal() {
        val am = audioManager
        val vol = runCatching { am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0 }.getOrDefault(0)
        val maxVol = runCatching { am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15 }.getOrDefault(15)
        val ringer = when (runCatching { am?.ringerMode }.getOrNull()) {
            AudioManager.RINGER_MODE_NORMAL -> "NORMAL"
            AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
            AudioManager.RINGER_MODE_SILENT -> "SILENT"
            else -> "UNKNOWN"
        }
        val mode = when (runCatching { am?.mode }.getOrNull()) {
            AudioManager.MODE_NORMAL -> "NORMAL"
            AudioManager.MODE_RINGTONE -> "RINGTONE"
            AudioManager.MODE_IN_CALL -> "IN_CALL"
            AudioManager.MODE_IN_COMMUNICATION -> "IN_COMM"
            AudioManager.MODE_CALL_SCREENING -> "SCREENING"
            else -> "OTHER"
        }
        val musicActive = runCatching { am?.isMusicActive ?: false }.getOrDefault(false)
        val outputs = if (am != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    .map { readableDeviceName(it) }
                    .distinct()
            }.getOrDefault(emptyList())
        } else emptyList()

        val cacheBytes = runCatching {
            cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
        }.getOrDefault(0L)

        _diagnostics.value = AudioDiagnostics(
            streamMusicVol = vol,
            streamMusicMax = maxVol,
            ringerModeLabel = ringer,
            audioModeLabel = mode,
            isMusicActive = musicActive,
            outputDevices = outputs,
            audioFocusStatus = lastFocusStatus,
            soundPoolLoadedCount = loadedSamples.size,
            soundPoolTotalCount = SoundCue.entries.size,
            wavCacheBytes = cacheBytes,
            lastTestBackend = lastTestBackend,
            lastTestStatus = lastTestStatus,
            lastTimestamp = lastTimestamp
        )
    }

    private fun readableDeviceName(info: AudioDeviceInfo): String {
        val typeLabel = when (info.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "BT A2DP"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "BT SCO"
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio"
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> "BLE Audio"
            AudioDeviceInfo.TYPE_HDMI -> "HDMI"
            else -> "Out#${info.type}"
        }
        val prod = info.productName?.toString()?.trim().orEmpty()
        return if (prod.isNotEmpty() && !prod.equals(typeLabel, ignoreCase = true)) {
            "$typeLabel ($prod)"
        } else typeLabel
    }

    companion object {
        private const val TAG = "AxonAudio"
        private const val MAX_STREAMS = 6
        private const val DEBOUNCE_MS = 40L
        const val DEFAULT_MASTER_VOLUME: Float = 0.85f
    }
}
