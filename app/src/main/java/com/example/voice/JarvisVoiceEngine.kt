package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.VoiceLanguageMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisVoiceEngine"

class JarvisVoiceEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onCommandCaptured: (String) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var wakeWordModeActive = false
    private var awaitingCommandAfterWakeWord = false
    private var currentLanguageMode = VoiceLanguageMode.AUTO
    private var femaleVoicePreferred = true
    private var restartJob: Job? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeWordListening = MutableStateFlow(false)
    val isWakeWordListening: StateFlow<Boolean> = _isWakeWordListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _voiceStatusMessage = MutableStateFlow<String?>(null)
    val voiceStatusMessage: StateFlow<String?> = _voiceStatusMessage.asStateFlow()

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    configureTtsVoice(Locale("en", "IN"))
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            if (wakeWordModeActive) {
                                scheduleWakeWordRestart(450L)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }
                    })
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun updatePreferences(languageMode: VoiceLanguageMode, femaleVoice: Boolean, wakeWord: Boolean) {
        currentLanguageMode = languageMode
        femaleVoicePreferred = femaleVoice
        if (wakeWord != wakeWordModeActive) {
            setWakeWordEnabled(wakeWord)
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        wakeWordModeActive = enabled
        _isWakeWordListening.value = enabled
        if (enabled) {
            if (hasRecordAudioPermission()) {
                startListeningInternal(isWakeLoop = true)
            } else {
                _voiceStatusMessage.value = "Microphone permission needed for 'Hey JARVIS' wake word."
                wakeWordModeActive = false
                _isWakeWordListening.value = false
            }
        } else {
            restartJob?.cancel()
            awaitingCommandAfterWakeWord = false
            if (!_isListening.value) {
                stopListening()
            }
        }
    }

    fun startPushToTalk() {
        if (!hasRecordAudioPermission()) {
            _voiceStatusMessage.value = "Grant Microphone permission to use voice commands."
            return
        }
        awaitingCommandAfterWakeWord = true
        stopSpeaking()
        startListeningInternal(isWakeLoop = false)
    }

    fun stopListening() {
        scope.launch(Dispatchers.Main) {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping SpeechRecognizer", e)
            }
            _isListening.value = false
            _audioLevel.value = 0f
            _partialText.value = ""
        }
    }

    fun speak(text: String, forceHindi: Boolean? = null) {
        if (!ttsReady || text.isBlank()) return
        val cleanText = text.replace(Regex("[*_`#]+"), " ").trim()
        val hasDevanagari = cleanText.any { it in '\u0900'..'\u097F' }
        val targetLocale = when {
            forceHindi == true || hasDevanagari -> Locale("hi", "IN")
            currentLanguageMode == VoiceLanguageMode.HINDI -> Locale("hi", "IN")
            else -> Locale("en", "IN")
        }

        configureTtsVoice(targetLocale)
        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        _isSpeaking.value = false
    }

    private fun configureTtsVoice(locale: Locale) {
        val engine = tts ?: return
        try {
            engine.language = locale
            if (femaleVoicePreferred) {
                engine.setPitch(1.08f)
                engine.setSpeechRate(1.0f)
                val voices = engine.voices.orEmpty()
                val femaleHints = listOf(
                    "female", "hia", "hid", "ena", "enc", "sfg", "tpf", "lekha", "neerja", "samantha", "karen"
                )
                val matchedFemale = voices
                    .filter { it.locale.language == locale.language }
                    .firstOrNull { voice ->
                        val lowerName = voice.name.lowercase()
                        femaleHints.any { hint -> lowerName.contains(hint) }
                    }
                if (matchedFemale != null) {
                    engine.voice = matchedFemale
                }
            } else {
                engine.setPitch(1.0f)
                engine.setSpeechRate(1.0f)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voice selection fallback used", e)
        }
    }

    private fun startListeningInternal(isWakeLoop: Boolean) {
        scope.launch(Dispatchers.Main) {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _voiceStatusMessage.value = "Speech recognition service is unavailable on this device."
                _isListening.value = false
                _isWakeWordListening.value = false
                return@launch
            }

            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(createListener(isWakeLoop))
                }

                val localeTag = when (currentLanguageMode) {
                    VoiceLanguageMode.HINDI -> "hi-IN"
                    VoiceLanguageMode.ENGLISH -> "en-IN"
                    VoiceLanguageMode.AUTO -> "en-IN"
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }

                _isListening.value = true
                _voiceStatusMessage.value = if (isWakeLoop && !awaitingCommandAfterWakeWord) {
                    "Listening for 'Hey JARVIS'..."
                } else {
                    "Listening (${localeTag})..."
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                _isListening.value = false
                _voiceStatusMessage.value = "Could not start microphone listener."
            }
        }
    }

    private fun createListener(isWakeLoop: Boolean) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _audioLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _isListening.value = false
            _audioLevel.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _audioLevel.value = 0f
            _partialText.value = ""
            if (wakeWordModeActive && !_isSpeaking.value) {
                scheduleWakeWordRestart(700L)
            } else if (!isWakeLoop) {
                _voiceStatusMessage.value = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "Did not catch any speech. Tap mic and try again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone permission required."
                    else -> "Voice input paused (code $error)."
                }
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _audioLevel.value = 0f
            _partialText.value = ""

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val transcript = matches.firstOrNull()?.trim().orEmpty()
            if (transcript.isEmpty()) {
                if (wakeWordModeActive) scheduleWakeWordRestart(500L)
                return
            }

            if (isWakeLoop && !awaitingCommandAfterWakeWord) {
                val lower = transcript.lowercase()
                val wakeTriggers = listOf("hey jarvis", "hi jarvis", "ok jarvis", "jarvis", "हे जार्विस", "जार्विस")
                val matchedWake = wakeTriggers.firstOrNull { lower.contains(it) }
                if (matchedWake != null) {
                    val remainder = transcript.substringAfter(matchedWake, "").trim()
                        .removePrefix(",").trim()
                    if (remainder.length >= 2) {
                        onCommandCaptured(remainder)
                    } else {
                        awaitingCommandAfterWakeWord = true
                        _voiceStatusMessage.value = "Wake word detected! Listening for command..."
                        speak(
                            if (currentLanguageMode == VoiceLanguageMode.HINDI) {
                                "जी, बताइए मैं आपकी क्या मदद कर सकती हूँ?"
                            } else {
                                "Yes, I am listening."
                            }
                        )
                        scheduleWakeWordRestart(1400L)
                    }
                } else if (wakeWordModeActive) {
                    scheduleWakeWordRestart(350L)
                }
            } else {
                awaitingCommandAfterWakeWord = false
                _voiceStatusMessage.value = null
                onCommandCaptured(transcript)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            _partialText.value = partial
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun scheduleWakeWordRestart(delayMs: Long) {
        if (!wakeWordModeActive) return
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(delayMs)
            if (wakeWordModeActive && !_isSpeaking.value && !_isListening.value) {
                startListeningInternal(isWakeLoop = true)
            }
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun release() {
        restartJob?.cancel()
        try {
            speechRecognizer?.destroy()
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing voice engine", e)
        }
    }
}
