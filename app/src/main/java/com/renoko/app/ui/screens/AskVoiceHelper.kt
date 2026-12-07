package com.renoko.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.renoko.app.data.AppLanguage
import java.util.Locale

@Stable
class AskVoiceController internal constructor(
    private val startListeningAction: () -> Unit,
    private val stopListeningAction: () -> Unit,
    private val speakAction: (String, String) -> Unit,
    private val stopSpeakingAction: () -> Unit
) {
    var isListening by mutableStateOf(false)
        internal set

    var partialTranscript by mutableStateOf("")
        internal set

    var voiceError by mutableStateOf<String?>(null)
        internal set

    var speakingMessageId by mutableStateOf<String?>(null)
        internal set

    fun toggleListening() {
        if (isListening) {
            stopListeningAction()
        } else {
            startListeningAction()
        }
    }

    fun stopListening() {
        stopListeningAction()
    }

    fun dismissError() {
        voiceError = null
    }

    fun toggleSpeak(messageId: String, text: String) {
        if (speakingMessageId == messageId) {
            stopSpeakingAction()
        } else {
            speakAction(messageId, text)
        }
    }

    fun stopSpeaking() {
        stopSpeakingAction()
    }
}

@Composable
fun rememberAskVoiceController(
    language: AppLanguage,
    onSpokenQuestion: (String) -> Unit
): AskVoiceController {
    val context = LocalContext.current
    val currentOnSpoken by rememberUpdatedState(onSpokenQuestion)
    val currentLanguage by rememberUpdatedState(language)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val recognizerHolder = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    val ttsReadyHolder = remember { booleanArrayOf(false) }
    val controllerRef = remember { arrayOfNulls<AskVoiceController>(1) }

    LaunchedEffect(language) {
        if (ttsReadyHolder[0]) {
            ttsHolder[0]?.language = Locale.forLanguageTag(language.bcp47Tag)
        }
    }

    fun createSpeechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        val tag = currentLanguage.bcp47Tag
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Renoko")
    }

    val intentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val ctrl = controllerRef[0] ?: return@rememberLauncherForActivityResult
        ctrl.isListening = false
        ctrl.partialTranscript = ""
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                ctrl.voiceError = null
                currentOnSpoken(spoken)
            } else {
                ctrl.voiceError = "I didn't catch that. Tap the mic to try again."
            }
        }
    }

    fun stopTtsInternal() {
        ttsHolder[0]?.stop()
        controllerRef[0]?.speakingMessageId = null
    }

    fun stopInlineListening() {
        try {
            recognizerHolder[0]?.stopListening()
            recognizerHolder[0]?.cancel()
        } catch (_: Exception) {
            // Safe cleanup if recognizer is already idle.
        }
        controllerRef[0]?.let {
            it.isListening = false
            it.partialTranscript = ""
        }
    }

    fun beginListeningAfterPermission() {
        val ctrl = controllerRef[0] ?: return
        stopTtsInternal()
        ctrl.voiceError = null
        ctrl.partialTranscript = ""

        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            try {
                recognizerHolder[0]?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                recognizerHolder[0] = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        ctrl.isListening = true
                    }

                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit

                    override fun onError(error: Int) {
                        ctrl.isListening = false
                        ctrl.partialTranscript = ""
                        ctrl.voiceError = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Could not hear audio from your microphone."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed to ask by voice."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice recognition needs an internet connection."
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that. Tap the mic and speak clearly."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microphone is busy. Please try again in a moment."
                            SpeechRecognizer.ERROR_CLIENT -> null
                            else -> "Voice input is unavailable right now. You can still type your question."
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        ctrl.isListening = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        ctrl.partialTranscript = ""
                        if (spoken.isNotEmpty()) {
                            ctrl.voiceError = null
                            currentOnSpoken(spoken)
                        } else {
                            ctrl.voiceError = "I didn't catch that. Tap the mic to try again."
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            ctrl.partialTranscript = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                ctrl.isListening = true
                recognizer.startListening(createSpeechIntent())
                return
            } catch (_: Exception) {
                ctrl.isListening = false
            }
        }

        // Fallback to system speech activity when inline SpeechRecognizer is unavailable.
        try {
            ctrl.isListening = true
            intentFallbackLauncher.launch(createSpeechIntent())
        } catch (_: ActivityNotFoundException) {
            ctrl.isListening = false
            ctrl.voiceError = "Voice input is not available on this device. You can type your question below."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginListeningAfterPermission()
        } else {
            controllerRef[0]?.voiceError =
                "Microphone permission was turned off. Allow microphone access in Settings to ask by voice."
        }
    }

    val controller = remember {
        AskVoiceController(
            startListeningAction = {
                val hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMicPermission) {
                    beginListeningAfterPermission()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            stopListeningAction = { stopInlineListening() },
            speakAction = { messageId, text ->
                val ctrl = controllerRef[0] ?: return@AskVoiceController
                stopInlineListening()
                val cleanText = text.replace("•", "").trim()
                if (cleanText.isEmpty()) return@AskVoiceController
                val tts = ttsHolder[0]
                if (tts == null || !ttsReadyHolder[0]) {
                    ctrl.voiceError = "Read-aloud voice is not ready on this device yet."
                    return@AskVoiceController
                }
                ctrl.voiceError = null
                ctrl.speakingMessageId = messageId
                tts.language = Locale.forLanguageTag(currentLanguage.bcp47Tag)
                tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
            },
            stopSpeakingAction = { stopTtsInternal() }
        ).also { controllerRef[0] = it }
    }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.forLanguageTag(currentLanguage.bcp47Tag)
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { controller.speakingMessageId = utteranceId }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (controller.speakingMessageId == utteranceId) {
                                controller.speakingMessageId = null
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (controller.speakingMessageId == utteranceId) {
                                controller.speakingMessageId = null
                            }
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post {
                            if (controller.speakingMessageId == utteranceId) {
                                controller.speakingMessageId = null
                            }
                        }
                    }
                })
                ttsReadyHolder[0] = true
            }
        }
        ttsHolder[0] = engine

        onDispose {
            try {
                recognizerHolder[0]?.cancel()
                recognizerHolder[0]?.destroy()
            } catch (_: Exception) {
                // Ignore teardown error.
            }
            recognizerHolder[0] = null
            ttsReadyHolder[0] = false
            ttsHolder[0]?.stop()
            ttsHolder[0]?.shutdown()
            ttsHolder[0] = null
        }
    }

    return controller
}
