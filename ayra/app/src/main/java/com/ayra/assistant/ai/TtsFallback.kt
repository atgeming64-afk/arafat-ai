package com.ayra.assistant.ai
import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
/** Turn-based TTS fallback — CLEARLY NOT Live, and CLEARLY NOT the Gemini Live voice.
 *  This uses the phone's built-in TextToSpeech engine and whatever voice it has installed.
 *  It exists only so a user can still hear a reply when Live native audio is unavailable.
 *  The UI must label it "Device TTS fallback (not Arafat AI Live voice)" — never present it
 *  as Sulafat or as real-time conversation. Bengali TTS depends on the device; if the
 *  device has no Bengali voice, TextToSpeech falls back to its default and the UI says so. */
class TtsFallback(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    init {
        tts = TextToSpeech(context.applicationContext) { status -> ready = status == TextToSpeech.SUCCESS }
    }
    fun speak(text: String, isBengali: Boolean) {
        if (!ready) return
        val locale = if (isBengali) Locale("bn") else Locale.ENGLISH
        val available = tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        if (available >= TextToSpeech.LANG_AVAILABLE) tts?.language = locale
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ayra-tts")
    }
    fun stop() { tts?.stop() }
    fun shutdown() { tts?.shutdown() }
}
