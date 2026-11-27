package com.ayra.assistant.core

/** Single source of truth for model names + app identity.
 *
 *  v3 (2026-11-27): DIRECT Gemini mode is primary — no Firebase needed.
 *  Text: gemini-2.5-flash (fast) primary, gemini-3.5-flash fallback if the
 *  primary model name returns 404 for this key/project.
 *  Live: gemini-2.5-flash-native-audio-preview-12-2025 (official Gemini Live
 *  API for Android page). Models rotate: if Google lists a newer Live model,
 *  change ONLY these constants and re-test.
 *
 *  Display name is "Arafat AI" (tagline "Arafat AI Agent"). The Android
 *  package stays com.ayra.assistant so the existing project / Firebase
 *  config keeps working — only the display name changed. */
object AyraConfig {
    const val APP_NAME = "Arafat AI"
    const val APP_TAGLINE = "Arafat AI Agent"
    const val TEXT_MODEL_PRIMARY = "gemini-2.5-flash"
    const val TEXT_MODEL_FALLBACK = "gemini-3.5-flash"
    const val TEXT_MODEL = TEXT_MODEL_PRIMARY
    const val LIVE_MODEL = "gemini-2.5-flash-native-audio-preview-12-2025"
    const val PACKAGE_ID = "com.ayra.assistant"
    const val LIVE_SESSION_TIMEOUT_MS = 10 * 60 * 1000L // Live sessions are time-limited server-side; the app also caps locally.
    const val MAX_IMAGES_PER_MESSAGE = 4
    const val MAX_IMAGE_DIMENSION_PX = 1568
    const val MAX_IMAGE_BYTES = 10 * 1024 * 1024
}
