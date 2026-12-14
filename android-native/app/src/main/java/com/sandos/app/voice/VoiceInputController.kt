package com.sandos.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface VoiceInputState {
    data object Idle : VoiceInputState

    /** No recognition service on this device (typical for emulators). */
    data object Unavailable : VoiceInputState

    /** [rmsLevel] is the input loudness normalised to 0..1. */
    data class Listening(val rmsLevel: Float = 0f) : VoiceInputState
    data class Partial(val text: String) : VoiceInputState
    data class Final(val text: String) : VoiceInputState

    /** A [SpeechRecognizer] `ERROR_*` code, or [ERROR_START] when it could not start. */
    data class Error(val code: Int) : VoiceInputState

    companion object {
        const val ERROR_START = -1
    }
}

/**
 * Thin wrapper over [SpeechRecognizer]. Create it, call [start] and [destroy] on the main thread.
 * It never throws: a device without a recognition service reports [VoiceInputState.Unavailable].
 */
class VoiceInputController(context: Context) {
    private val appContext = context.applicationContext
    private val mutable = MutableStateFlow<VoiceInputState>(VoiceInputState.Idle)
    private var recognizer: SpeechRecognizer? = null

    val state: StateFlow<VoiceInputState> = mutable.asStateFlow()

    val isAvailable: Boolean
        get() = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { mutable.value = VoiceInputState.Listening() }
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) {
            // rmsdB is roughly -2..10; keep the latest level while listening.
            if (mutable.value is VoiceInputState.Listening) mutable.value = VoiceInputState.Listening(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onError(error: Int) { mutable.value = VoiceInputState.Error(error) }
        override fun onResults(results: Bundle?) {
            val text = results.firstText()
            mutable.value = if (text.isBlank()) VoiceInputState.Error(SpeechRecognizer.ERROR_NO_MATCH) else VoiceInputState.Final(text)
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults.firstText()
            if (text.isNotBlank()) mutable.value = VoiceInputState.Partial(text)
        }
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    /** Starts listening; [languageTag] is e.g. "ta-IN" or "en-IN" (see [voiceLanguageTag]). */
    fun start(languageTag: String) {
        if (!isAvailable) {
            mutable.value = VoiceInputState.Unavailable
            return
        }
        try {
            val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
                it.setRecognitionListener(listener)
                recognizer = it
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            }
            mutable.value = VoiceInputState.Listening()
            r.startListening(intent)
        } catch (_: Exception) {
            release()
            mutable.value = VoiceInputState.Error(VoiceInputState.ERROR_START)
        }
    }

    /** Ends the current utterance; the recogniser still delivers a final result. */
    fun stop() {
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
            mutable.value = VoiceInputState.Idle
        }
    }

    fun reset() {
        if (mutable.value != VoiceInputState.Unavailable) mutable.value = VoiceInputState.Idle
    }

    fun destroy() {
        release()
        mutable.value = VoiceInputState.Idle
    }

    private fun release() {
        val r = recognizer ?: return
        recognizer = null
        runCatching { r.cancel() }
        runCatching { r.destroy() }
    }

    private fun Bundle?.firstText(): String =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
}
