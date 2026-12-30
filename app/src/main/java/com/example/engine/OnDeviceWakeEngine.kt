package com.example.engine

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.data.db.WakePhraseEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class WakeEngineState(val label: String) {
    ZERO_MIC_ROLE("Zero-Mic System Role"),
    ARMED_ON_DEVICE("Armed (On-Device Offline)"),
    ARMED_LOW_POWER("Armed (Offline Preferred)"),
    TRIGGERED("Wake Detected"),
    PAUSED_SCREEN_OFF("Paused (Screen Off)"),
    PAUSED_POWER_SAVE("Paused (Battery Saver)"),
    PERMISSION_NEEDED("Mic Permission Required"),
    UNAVAILABLE("On-Device Engine Unavailable")
}

data class WakeEngineStatus(
    val active: Boolean = false,
    val state: WakeEngineState = WakeEngineState.ZERO_MIC_ROLE,
    val isOnDeviceSupported: Boolean = false,
    val hitsCount: Int = 0,
    val lastMatchedPhrase: String? = null,
    val backoffMs: Long = 1200L,
    val powerSaveGuarded: Boolean = true,
    val screenOffGuarded: Boolean = true
)

/**
 * Battery-efficient, privacy-first wake phrase engine:
 * - Prefers Android's true on-device offline recognizer (API 31+ createOnDeviceSpeechRecognizer)
 *   so audio never leaves the device or streams continuously to cloud servers.
 * - Duty-cycles with exponential backoff on silence/no-match to save battery.
 * - Automatically pauses on ACTION_SCREEN_OFF and Battery Saver mode.
 */
class OnDeviceWakeEngine(
    private val context: Context,
    private val phrasesProvider: () -> List<WakePhraseEntity>,
    private val allowWithoutEminiProvider: () -> Boolean,
    private val onWakeTriggered: (matchedPhrase: String, trailingCommand: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private var recognizer: SpeechRecognizer? = null
    private var receiverRegistered = false
    private var userEnabled = false
    private var pauseOnScreenOff = true
    private var pauseOnBatterySaver = true
    private var screenInteractive = true
    private var currentBackoffMs = 1200L
    private var cycleRunning = false

    val isOnDeviceAvailable: Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
    } else false

    private val _status = MutableStateFlow(
        WakeEngineStatus(
            active = false,
            state = WakeEngineState.ZERO_MIC_ROLE,
            isOnDeviceSupported = isOnDeviceAvailable
        )
    )
    val status: StateFlow<WakeEngineStatus> = _status.asStateFlow()

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    if (userEnabled && pauseOnScreenOff) {
                        stopRecognizerOnly()
                        _status.value = _status.value.copy(state = WakeEngineState.PAUSED_SCREEN_OFF)
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenInteractive = true
                    if (userEnabled && !shouldPauseForPower()) {
                        scheduleNextCycle(600L)
                    }
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    if (userEnabled) {
                        if (shouldPauseForPower()) {
                            stopRecognizerOnly()
                            _status.value = _status.value.copy(state = WakeEngineState.PAUSED_POWER_SAVE)
                        } else {
                            scheduleNextCycle(800L)
                        }
                    }
                }
            }
        }
    }

    fun start(pauseScreenOff: Boolean = true, pauseBatterySaver: Boolean = true) {
        pauseOnScreenOff = pauseScreenOff
        pauseOnBatterySaver = pauseBatterySaver
        userEnabled = true
        registerReceiverIfNeeded()

        val hasMic = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _status.value = _status.value.copy(active = false, state = WakeEngineState.PERMISSION_NEEDED)
            return
        }

        if (!isOnDeviceAvailable && !SpeechRecognizer.isRecognitionAvailable(context)) {
            _status.value = _status.value.copy(active = false, state = WakeEngineState.UNAVAILABLE)
            return
        }

        screenInteractive = powerManager?.isInteractive ?: true
        currentBackoffMs = 1200L
        _status.value = _status.value.copy(
            active = true,
            isOnDeviceSupported = isOnDeviceAvailable,
            powerSaveGuarded = pauseBatterySaver,
            screenOffGuarded = pauseScreenOff,
            backoffMs = currentBackoffMs
        )

        if (shouldPauseForPower()) {
            val state = if (!screenInteractive) WakeEngineState.PAUSED_SCREEN_OFF else WakeEngineState.PAUSED_POWER_SAVE
            _status.value = _status.value.copy(state = state)
            return
        }
        scheduleNextCycle(250L)
    }

    fun stop() {
        userEnabled = false
        mainHandler.removeCallbacksAndMessages(null)
        stopRecognizerOnly()
        unregisterReceiverIfNeeded()
        _status.value = _status.value.copy(
            active = false,
            state = WakeEngineState.ZERO_MIC_ROLE
        )
    }

    /** Temporarily pause during active command dictation or TTS playback so recognizers never collide. */
    fun suspendForForegroundVoice() {
        mainHandler.removeCallbacksAndMessages(null)
        stopRecognizerOnly()
    }

    fun resumeIfArmed() {
        if (userEnabled && !shouldPauseForPower()) {
            scheduleNextCycle(1000L)
        }
    }

    private fun shouldPauseForPower(): Boolean {
        if (pauseOnScreenOff && !screenInteractive) return true
        if (pauseOnBatterySaver && powerManager?.isPowerSaveMode == true) return true
        return false
    }

    private fun scheduleNextCycle(delayMs: Long) {
        if (!userEnabled) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (userEnabled && !cycleRunning && !shouldPauseForPower()) {
                startSingleWindow()
            }
        }, delayMs)
    }

    private fun startSingleWindow() {
        stopRecognizerOnly()
        val sr = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isOnDeviceAvailable) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            }
        }.getOrNull() ?: return

        cycleRunning = true
        recognizer = sr
        _status.value = _status.value.copy(
            state = if (isOnDeviceAvailable) WakeEngineState.ARMED_ON_DEVICE else WakeEngineState.ARMED_LOW_POWER,
            backoffMs = currentBackoffMs
        )

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                cycleRunning = false
                // Smart battery backoff on silence/no match (caps at 6s)
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    currentBackoffMs = (currentBackoffMs * 1.4).toLong().coerceAtMost(6000L)
                } else {
                    currentBackoffMs = 3500L
                }
                _status.value = _status.value.copy(backoffMs = currentBackoffMs)
                if (userEnabled && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    scheduleNextCycle(currentBackoffMs)
                }
            }

            override fun onResults(results: Bundle?) {
                cycleRunning = false
                val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                handleTranscriptCandidates(candidates)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partials = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val hit = partials.firstNotNullOfOrNull { text ->
                    val m = WakePhraseMatcher.match(text, phrasesProvider(), allowWithoutEminiProvider())
                    if (m.matched) m else null
                }
                if (hit != null && hit.strippedCommand.isBlank()) {
                    // Instant wake on short partial match like "Hey" or "Hello"
                    triggerAndCooldown(hit.matchedPhrase ?: "wake", "")
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 400L)
        }
        runCatching { sr.startListening(intent) }.onFailure {
            cycleRunning = false
            scheduleNextCycle(4000L)
        }
    }

    private fun handleTranscriptCandidates(candidates: List<String>) {
        for (text in candidates) {
            val match = WakePhraseMatcher.match(text, phrasesProvider(), allowWithoutEminiProvider())
            if (match.matched) {
                triggerAndCooldown(match.matchedPhrase ?: "wake", match.strippedCommand)
                return
            }
        }
        // Reset backoff gently when speech occurred without wake phrase
        currentBackoffMs = 2000L
        _status.value = _status.value.copy(backoffMs = currentBackoffMs)
        scheduleNextCycle(currentBackoffMs)
    }

    private fun triggerAndCooldown(phrase: String, trailingCommand: String) {
        mainHandler.removeCallbacksAndMessages(null)
        stopRecognizerOnly()
        currentBackoffMs = 1200L
        _status.value = _status.value.copy(
            state = WakeEngineState.TRIGGERED,
            hitsCount = _status.value.hitsCount + 1,
            lastMatchedPhrase = phrase,
            backoffMs = currentBackoffMs
        )
        onWakeTriggered(phrase, trailingCommand)
    }

    private fun stopRecognizerOnly() {
        cycleRunning = false
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(powerReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    private fun unregisterReceiverIfNeeded() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(powerReceiver) }
        receiverRegistered = false
    }

    fun release() {
        stop()
    }
}
