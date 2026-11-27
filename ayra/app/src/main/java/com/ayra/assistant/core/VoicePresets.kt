package com.ayra.assistant.core

/** Arafat AI v3 VOICES — two selectable soft voices (same mapping as Arafat AI PC v2.1).
 *
 *  - Aira (আইরা) — soft & warm -> Gemini voice "Sulafat".
 *  - Ahir (আহির) — soft & deep -> Gemini voice "Algieba".
 *
 *  HONEST LABEL NOTE (unchanged, still strict): Google/Firebase publish Chirp 3
 *  voices with tone words only (Soft, Gentle, Warm, Deep...) and do NOT publish an
 *  official biological-gender label for any voice name. Arafat AI therefore does NOT
 *  claim that Google guarantees Sulafat is female or Algieba is male. What the app
 *  does: (1) offers the two soft voices the owner chose — Aira (Sulafat, Warm) and
 *  Ahir (Algieba, Deep) — (2) labels them in the UI as "Soft & Warm" and
 *  "Soft & Deep" with this exact honesty note shown next to them, and (3) offers
 *  a Preview for each, so the owner hears them and confirms which one sounds
 *  right to him. The persona text in SystemPrompt is identical for both voices —
 *  only the audio timbre changes, never her personality.
 *  A synthetic voice cannot be guaranteed indistinguishable from a real human —
 *  Arafat AI optimises for natural-sounding speech and never claims otherwise.
 *  CUSTOM VOICE DESIGN: no Live speechConfig parameter for custom Voice Design was
 *  found in the Firebase Live docs checked (2026-10-31). The app therefore does NOT
 *  invent one. The persona description lives in SystemPrompt and is sent as system
 *  instruction. If a future Live/TTS model officially supports custom voice design,
 *  add it as a named parameter there — do not fake it.
 *  MIGRATION: stored ids "sulafat" -> Aira (same voice), "fenrir" -> Ahir, and any
 *  other old id (Puck, Charon, Zephyr, Aoede, Kore, Leda...) -> Aira, the default. */
data class VoicePreset(val id: String, val label: String, val tone: String, val firebaseVoiceName: String)

object VoicePresets {
    /** Aira (আইরা) — soft & warm, the default voice. */
    val AIRA = VoicePreset("aira", "Aira (আইরা) — Soft & Warm", "Warm", "Sulafat")
    /** Ahir (আহির) — soft & deep. */
    val AHIR = VoicePreset("ahir", "Ahir (আহির) — Soft & Deep", "Deep, warm", "Algieba")
    /** Legacy aliases (same voices, old ids). */
    val SULAFAT = AIRA
    val FENRIR = AHIR
    /** Kept for backward compatibility: code that used the single signature voice
     *  now resolves to the default (Aira). New code should use byId(). */
    val SIGNATURE = AIRA
    val AUDITION_CANDIDATES = listOf(
        VoicePreset("achernar", "Achernar (Soft) — audition only", "Soft", "Achernar"),
        VoicePreset("vindemiatrix", "Vindemiatrix (Gentle) — audition only", "Gentle", "Vindemiatrix"),
        AIRA,
        AHIR,
    )
    /** The two voices the user can choose between in Voice settings. */
    val ALL = listOf(AIRA, AHIR)
    val DEFAULT = AIRA
    /** Resolve a stored id. Unknown ids migrate to the default (Aira). */
    fun byId(id: String): VoicePreset = when (id.lowercase()) {
        "aira", "sulafat" -> AIRA
        "ahir", "fenrir", "algieba" -> AHIR
        else -> ALL.firstOrNull { it.id == id } ?: DEFAULT
    }
    fun isSignature(id: String) = byId(id) == SIGNATURE
}
