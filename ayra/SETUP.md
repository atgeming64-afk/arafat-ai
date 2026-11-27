# Arafat AI — Beginner setup (step by step, no code to write)
Firebase লাগবে না — শুধু Gemini API key লাগবে (নিচে ধাপ ১ দেখো)।

## 0. Arafat AI v3 — নতুন কী আছে (আগে এটা পড়ো)
- **নতুন নাম:** Arafat AI (tagline: "Arafat AI Agent")। Package `com.ayra.assistant` একই আছে।
- **API key (সবচেয়ে জরুরি):** Google AI Studio থেকে নিজের key নিয়ে অ্যাপের ভেতরে
  Settings > API Keys-এ বসাবে — Key 1 (main) আর Key 2 (backup)। চ্যাটে key লিখবে
  না, কোথাও paste করবে না। **google-services.json আর লাগে না।**
- **APK বানানো:** Android Studio-তে Build > Build APK(s) > ফোনে install করো।
  এই ফোল্ডার থেকে সরাসরি APK হয় না (এই VM-এ JDK/Android SDK নেই)।
- **Offline:** internet না থাকলেও chat চলবে — অঙ্ক, সময়, note, আর ফোন control
  (WhatsApp খোলা, কল করা)। Live call আর ছবি বোঝার জন্য online লাগবে।
- **Voice:** Aira (আইরা) আর Ahir (আহির) — Settings > Voice preferences থেকে বদলাও,
  Preview শুনে নাও। Mood ৪টা — Settings থেকে বদলাও।
- **WhatsApp মেসেজ:** Arafat AI chat খুলে মেসেজ লিখে দেবে — Send তোমাকে
  WhatsApp-এর ভেতরে চাপতে হবে। এটা Android-এর নিয়ম, Arafat AI silently পাঠাতে পারে না।

## 1. Gemini API key নাও (মাত্র ২ মিনিট)
1. ফোন বা PC-তে যাও: aistudio.google.com > Sign in (তোমার Google account)।
2. উপরে "Get API key" > "Create API key" > key-টা copy করো।
3. চাইলে দ্বিতীয় key-ও বানাও — অন্য Google Cloud project থেকে বানালে quota আলাদা থাকে।
4. অ্যাপ খুলে Settings > API Keys > Key 1-এ paste করো > Save > Test।
   "ঠিক আছে" দেখালে done। Key 2-তেও একইভাবে বসাতে পারো।

## 2. APK বানাও আর install করো
1. Android Studio-তে এই folder খোলো (Ladybug বা নতুন version)।
2. Gradle sync শেষ হলে Build > Build App Bundle(s) / APK(s) > Build APK(s)।
3. `app/build/outputs/apk/debug/app-debug.apk` ফোনে copy করে install করো।
4. খুলে দেখো: splash আসবে, তারপর Chat। প্রথমবার microphone, contacts, phone
   permission চাইবে — ফোন control (কল/WhatsApp) ব্যবহার করতে চাইলে Allow করো।

## 3. Firebase (OPTIONAL — শুধু চাইলে)
Direct mode-এ Firebase লাগে না। শুধু যদি Firebase Live বা cloud sync চাও, তবেই
নিচের পুরনো ধাপগুলো করো — না করলেও অ্যাপ পুরোপুরি চলবে।

## 1. Create the Firebase project
1. Go to console.firebase.google.com > Add project > name it e.g. `ayra-assistant`.
2. In the project, open Build > AI Logic (or "Firebase AI Logic") > Get started > enable the
   Gemini Developer API. This is the free-tier path; no credit card is required to start.
3. Open Build > Authentication > Sign-in method > enable Google.
4. Open Build > Firestore Database > Create database > Production mode > choose a region
   close to you (e.g. asia-south1). Then go to Rules and paste the contents of `firestore.rules`
   from this project, then Publish. Never use the default "allow read, write: if true" rules.
5. Open Build > App Check > register your app > choose Play Integrity for production.
   For local testing only, register a Debug token (see step 3 below). Never ship a debug token.

## 2. Add the Android app to Firebase
1. In Firebase console > Project settings > Your apps > Add app > Android.
2. Android package name: EXACTLY `com.ayra.assistant`. App nickname: AYRA.
3. Download `google-services.json` and put it in the `app/` folder of this project
   (next to `build.gradle.kts`). Rebuild. If the file is missing, AYRA shows a clear
   "Firebase is not configured" message instead of a fake reply.
4. SHA-1: in Android Studio, Gradle panel > Tasks > signingReport, copy the debug SHA-1
   into Firebase Project settings > your Android app > Add fingerprint. This is needed for
   Google Sign-In. The Web client ID for Sign-In appears in Project settings after this.

## 3. App Check debug token (testing only)
1. Run the debug app once on your phone/emulator.
2. In Logcat, search for "DebugAppCheckProvider" and copy the debug token.
3. Firebase console > App Check > Apps > your app > Manage debug tokens > add it.
4. For a release build, AYRA automatically switches to Play Integrity — remove debug tokens
   from production testing before release.

## 4. Google Sign-In (optional for v1)
AYRA works in local mode without sign-in (notes, memory, device actions, and UI all work;
chat/Live need Firebase AI Logic, not sign-in). Full Google Sign-In needs the Web client ID
from step 2.4 wired into the Auth screen's Credential Manager call in a future polish pass;
v1's Auth screen honestly tells you this instead of showing a fake sign-in button.

## 5. Test on a real phone (do not rely only on emulator)
- [ ] App opens, dark/light theme switch works
- [ ] Chat: Bengali question -> Bengali answer; Banglish -> Banglish; English -> English
- [ ] Image: gallery pick + camera capture + "read this document" OCR
- [ ] Voice (v2): Settings > Voice preferences — Soft & Warm আর Soft & Deep দুইটাই Preview শুনে দেখো, একটা সিলেক্ট করো, Live-এ গিয়ে কথা বলে দেখো দুই ভয়েসেই AYRA-র মিষ্টি persona একই থাকে কিনা
- [ ] Live: Start, speak, Mute/Unmute, Disconnect, Reconnect; session ends on leaving screen
- [ ] Voice: change voice in Voice Preferences, test in Live, note Bengali pronunciation honestly
- [ ] Device Center: open YouTube, Wi-Fi settings, flashlight on/off — each asks Confirm first
- [ ] Memory: add/delete/clear; Notes/Reminders: schedule a 2-minute reminder, receive notification
- [ ] Offline: turn on airplane mode, send a chat -> clear offline error + Retry works on reconnect
- [ ] Quota: if you hit a quota error, AYRA shows the quota message, not a crash
- [ ] Sign out (Settings) and local data clear (Android Settings > Apps > AYRA > Storage)

## 6. If something fails in Android Studio
- "google-services.json missing" -> you skipped step 2.3.
- A Firebase SDK method is flagged -> your BoM resolved to a newer version than 35.1.0.
  Pin BoM to 35.1.0 in `app/build.gradle.kts`, sync, and check the Firebase docs link in README.
- Live model "not found" -> Firebase Console lists the current Live model for your project;
  change ONLY `LIVE_MODEL` in `core/AyraConfig.kt` and re-test. Do not invent a model name.

## Backend note (honest limitation)
AYRA v1 needs NO backend for any feature in the app. If you later want server-side account
deletion, usage limits, or a private prompt template, add Firebase Cloud Functions / Cloud Run
and call it from the app — do not put any secret in the APK. Nothing in v1 simulates a backend.
