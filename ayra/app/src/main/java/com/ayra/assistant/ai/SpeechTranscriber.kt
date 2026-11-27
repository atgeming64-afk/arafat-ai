package com.ayra.assistant.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Arafat AI v3 — on-device speech recognition fallback for voice notes.
 *
 * Used when Gemini audio transcription (online) is unavailable. Android's
 * SpeechRecognizer usually still needs internet (cloud recogniser), but on
 * some devices it works offline with a downloaded language pack — so this is
 * a best-effort fallback, never presented as "offline transcription".
 * The UI says honestly which path produced the transcript.
 */
object SpeechTranscriber {
    suspend fun transcribe(context: Context, languageTag: String = "bn-BD"): String? {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return null
        return suspendCancellableCoroutine { cont ->
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    runCatching { recognizer.destroy() }
                    if (cont.isActive) cont.resume(null)
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    runCatching { recognizer.destroy() }
                    if (cont.isActive) cont.resume(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            cont.invokeOnCancellation { runCatching { recognizer.destroy() } }
            try {
                recognizer.startListening(intent)
            } catch (e: Exception) {
                runCatching { recognizer.destroy() }
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    /** Locale tag matching the user's current chat language. */
    fun localeTagFor(text: String): String {
        val hasBengali = text.any { it in 'ঀ'..'৿' }
        return if (hasBengali) "bn-BD" else Locale.getDefault().toLanguageTag()
    }
}
