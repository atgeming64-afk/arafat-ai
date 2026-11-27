# AYRA — Play Store release guide
- App name: AYRA — Your Personal AI Companion. Package: com.ayra.assistant. Version 1.0.0 (1).
- Icon: adaptive icon in res/mipmap-anydpi-v26 (original violet/cyan "A" mark, no third-party logo).
- Short description (draft): "AYRA is your multilingual AI companion — chat in Bengali, English or Banglish, talk live by voice, understand photos and documents, and organise notes and reminders, safely on your phone."
- Permissions to declare (and why): CAMERA (photo analysis only when you start it), RECORD_AUDIO (Live voice only), POST_NOTIFICATIONS (reminders only), FLASHLIGHT, MODIFY_AUDIO_SETTINGS (volume/mute). No contacts/SMS/location/storage permission is declared.
- Data safety: declare cloud AI processing (Firebase/Gemini), Firestore storage when signed in, no ads, no sale of data. Complete the Play data-safety form from PRIVACY_POLICY.md.
- Signed release: Android Studio > Build > Generate Signed App Bundle / APK > create a new upload keystore, keep the .jks file and passwords OUT of git (they are gitignored) and in a safe place. Upload the .aab to Play Console > Internal testing first, test on a real phone, then promote.
- Do NOT claim AYRA is published until it is actually in Play Console internal testing.
- Screenshots guidance: Home chat (dark), Live orb, Camera analysis, Device Center confirmation dialog, Notes/Reminders, Voice preferences — capture on a real phone, in dark mode, with no private data visible.
