# Arafat AI — Your Personal AI Agent (v3.0.0)

> **নতুন নাম: Arafat AI** (আগে AYRA)। Display name বদলেছে — Android package
> `com.ayra.assistant` একই আছে, তাই পুরনো project / Firebase config ভাঙবে না।

## v3 — এক নজরে (আগে এটা পড়ো)

- **Direct Gemini mode (main):** Firebase / google-services.json লাগে না। Settings >
  API Keys-এ নিজের 2টা Gemini key বসালেই chat, voice note, ছবি, Live call — সব
  চালু। Key শুধু তোমার ফোনে encrypted থাকে।
- **সুপার ফাস্ট:** streaming reply (token-by-token), ছোট সরাসরি উত্তর (৩-৪ লাইন),
  কোনো "thinking…" wait নেই। Live-এও দ্রুত ছোট উত্তর।
- **Offline + Online একই অ্যাপে:** Offline-এ chat only — অঙ্ক, সময়/তারিখ, unit
  convert, note/reminder, আর ফোন control (WhatsApp খোলা, কল করা, অ্যাপ খোলা)।
  Online-এ Live call, ছবি বোঝা, advanced skill। Offline-এ না পারা মেসেজ queue-তে
  থাকে, internet ফিরলে automatically পাঠানো হয়।
- **Voice:** WhatsApp-এর মতো hold-to-record voice note + Live call। Background
  call (minimise করলেও চলবে) + floating bubble (tap = mute, double-tap = app খোলো,
  long-press = call শেষ)।
- **Voice ২টা:** Aira (আইরা, Sulafat — Soft & Warm) আর Ahir (আহির, Algieba —
  Soft & Deep)। **Mood ৪টা:** Romantic, Study, Graphic Design, Cybersecurity
  (legal, educational only)।
- **নতুন look:** cute girl avatar (app icon + in-app), deep purple/pink + gold
  premium dark theme, glass cards, pulsing avatar, splash animation, WhatsApp-এর
  মতো chat bubbles।

## Install — একটা একটা করে করো

**ধাপ ১:** Android Studio-তে এই folder খোলো, Gradle sync হতে দাও।
**ধাপ ২:** Build > Build APK(s) > APK বানাও।
**ধাপ ৩:** APK ফোনে install করে খোলো।
**ধাপ ৪:** Settings > API Keys — Google AI Studio (aistudio.google.com) থেকে
Key 1 বসাও > Save > Test। চাইলে Key 2-ও বসাও (backup)।
**ধাপ ৫:** Chat করো। ব্যস — অ্যাপ সম্পূর্ণ active।

> সৎ সীমা (আগে জেনে রাখো): এই VM-এ APK বানানো হয়নি (এখানে JDK/Android SDK
> নেই) — Android Studio-তে বানাতে হবে, ফোনেও test করা হয়নি। WhatsApp-এ মেসেজ
> pre-filled হয়ে খোলে — Send তোমাকে চাপতে হবে (Android এটা silently করতে দেয়
> না)। Offline মানে শুধু local engine — full AI, Live, ছবি online লাগবে। Live-এ
> native interruption নেই — Stop + Reconnect-ই আসল control। বিস্তারিত SETUP.md-তে।

---

# Arafat AI — Your Personal AI Companion (v2.0.0)
Single-activity, single-module Kotlin + Jetpack Compose + Material 3 Android app.
Package: `com.ayra.assistant` • minSdk 24 • targetSdk 35 • Firebase BoM 35.1.0.

## What is inside (one app, not demos)
Home/Chat (text chat, image attachments via Photo Picker, copy/retry/stop,
history search/rename/delete via History screen; streaming API is implemented in
FirebaseGeminiService.generateTextStream, but chat v1 uses the full-response path so
Gemini function calls can be intercepted for user confirmation before execution), Live Voice (Firebase Gemini Live API),
Camera & Image Analysis (CameraX + OCR/document/scene via Gemini vision), Device Control
Center (allowlist-only, confirmation-first), Personal Memory (user-approved, editable,
deletable), Notes & Reminders (WorkManager notifications), Voice Preferences (2 soft voices in v2 — Soft & Warm and Soft & Deep, each with Preview), Settings, Privacy & Permissions, About, Auth (local mode until configured).

## Verified facts used (checked 2026-10-31)
- Firebase AI Logic: `firebase-ai` via Firebase BoM 35.1.0; backend `GenerativeBackend.googleAI()`.
- Text model in code: `gemini-3.5-flash` (model named in the Android Developer API snippet).
- Live model in code: `gemini-2.5-flash-native-audio-preview-12-2025`; default voice `Puck`.
- Voices: Firebase Live config docs list 30 Chirp 3 voices with tone words only — Google does
  NOT publish male/female labels for them. AYRA groups presets by tone and says so in-app.
- Live limit (official Android page): the Firebase Live SDK "doesn't handle interruptions".
  AYRA therefore offers real Stop / Disconnect / Reconnect, not fake interruption.
- Continuous Live video streaming is NOT claimed in v1. Camera screen does snapshot analysis
  via the text/vision model, which is verified. The Live screen's camera button opens that screen.
- Voice speed: no speed parameter in the documented Live speechConfig, so no fake slider.

## Build (Android Studio, NOT in this chat VM — no JDK/Android SDK here)
1. Open this folder in Android Studio (Ladybug or newer), let Gradle sync.
2. Follow SETUP.md to add `app/google-services.json` (never commit it; it is gitignored).
3. Run on a real phone for camera/mic/device actions. Emulator is fine for UI/chat only.
4. Debug APK: Build > Build App Bundle(s) / APK(s) > Build APK(s). Signed release: see PLAY_STORE.md.

## Tests
Unit tests in `app/src/test`: language detection (Bengali/English/Banglish/Mixed) and
device-action allowlist refusals. Run: `./gradlew :app:testDebugUnitTest`.
They were NOT run in this delivery VM (no Java/Android SDK installed there) — run them in
Android Studio and do not claim a pass until they pass there. Device tests (camera, mic,
Live, flashlight, reminders, logout) must be run on a real phone; see SETUP.md checklist.

## Update 2026-10-31 — API Key Manager + single AYRA voice (v1.1) — SUPERSEDED by v2 below (2026-11-26): v2 restores two selectable voices
- Voice: ONLY Sulafat (Warm) now. All male/deeper presets removed from the UI; any old
  stored voice migrates to Sulafat. Google publishes tone words only, not gender labels —
  the app says so and offers a Preview in Voice settings. Persona text is in
  SystemPrompt.AYRA_VOICE_PERSONA and is identical for text, Live, spoken replies and reminders.
- API Key Manager: Settings > API Key Manager (owner only, server-side OWNER_UID or
  ayra_owner claim). Three slots, priority reorder, enable/disable, Test, Delete, masked
  ids only, dashboard (active slot, failover count, model, voice, Live status). Raw keys
  are NEVER stored on the phone, in DataStore/Firestore/files/APK/BuildConfig/logs.
  Keys live only in Secret Manager via the Cloud Run backend in backend/.
- Backend: backend/server.js (Express + firebase-admin + Secret Manager + Firestore metadata
  only) with real failover for /generate (429/503/5xx/network + confirmed invalid keys
  fail over; 400/403/404 do NOT), 300/600/1200ms backoff, 60s rate-limit cooldown,
  circuit-breaker via consecutive failures, Live relay + 5-minute single-use tickets.
  Backend is NOT deployed by this delivery — follow backend/DEPLOY.md.
- Live failover (Android): LiveFailoverManager cleans up and creates a NEW session with
  the same Sulafat voice (a WebSocket cannot change its key mid-session), 3 attempts.
- TTS fallback: Chat > "Device TTS fallback" speaks replies with the phone's own TTS voice.
  It is labelled as NOT Live and NOT Sulafat. Backend text proxy is text-only in v1;
  image analysis still uses Firebase when a backend URL is set.
- Tests actually run in this VM: backend failover unit tests (node --test) — 3 passed.
  Android build, phone tests, GCP deploy and Live audio tests were NOT run here and must
  be run per backend/DEPLOY.md §9 before claiming success.

## Update 2026-11-26 — AYRA v2: sweet companion persona + two soft voices (v2.0.0)
- Persona: AYRA's system prompt (SystemPrompt.AYRA_VOICE_PERSONA, used identically for
  text chat, Live voice, spoken replies and reminders) is now a sweet, soft, gentle,
  caring companion — warm, loving way of talking, realistic and human-like, Bengali +
  English. NON-SEXUAL by design: caring affection only, never sexual or romantic-explicit
  content, and AYRA never claims to be a real human — if asked who she is, she says
  honestly she is AYRA, his AI companion.
- Voices: TWO selectable soft voices again — Soft & Warm (Sulafat, kept from v1.1) and
  Soft & Deep (Fenrir, restored in v2). Settings > Voice preferences shows both with
  radio selection + Preview (short Live session in the selected voice). Live, reconnects
  and failover all use the selected voice (LiveViewModel now resolves it via
  VoicePresets.byId()). Old stored voice ids (Puck, Charon, etc.) migrate to Sulafat.
  Google/Firebase publish tone words only, not gender labels — the app says so in the
  Voice screen and does not claim Google guarantees a gender for either voice.
- API key: unchanged and still secure — Settings > API Key Manager (owner only, 3 slots,
  masked ids only, keys live only in Secret Manager via the backend, never on the phone
  or in source). The owner adds his own key from Google AI Studio in the app's own key
  slot on his phone — never in chat, never pasted anywhere else. Firebase mode needs no
  pasted key at all (it uses google-services.json). Backend Live tickets now accept the
  selected voice (Sulafat/Fenrir, validated allowlist, default Sulafat).
- Everything else from v1/v1.1 still works: Live voice, camera/gallery image understanding,
  allowlist device control, memory, notes & reminders.
- NOT tested here: no Android build, no APK, no phone test, no Live audio test was run in
  this VM (no JDK/Android SDK here). The owner must still do SETUP.md (Firebase config,
  APK build in Android Studio, real-phone test) — see the v2 checklist in SETUP.md §5.
