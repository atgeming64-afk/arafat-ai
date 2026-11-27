# AYRA Backend — Cloud Run + Secret Manager deployment (beginner guide)
This backend is CODE ONLY until you run the steps below. Do not paste a Gemini key into
the Android app, into chat, into Git, or into any env file. Keys go in ONLY through the
API Key Manager screen, over HTTPS, after you sign in as the owner.

## 0. What you need
- A Google Cloud project (use the SAME project as your Firebase project, or a separate
  one — but read the quota note in step 5 first).
- `gcloud` CLI installed and `gcloud auth login` done, OR use Cloud Shell in the browser.
- Billing enabled on the project (Cloud Run + Secret Manager require it; Gemini API keys
  themselves are created in Google AI Studio / Cloud Console, see step 4).

## 1. Enable APIs (one command)
```bash
gcloud services enable run.googleapis.com secretmanager.googleapis.com \
  firestore.googleapis.com cloudscheduler.googleapis.com --project YOUR_PROJECT_ID
```

## 2. Set the owner (server-side, never a client flag)
Only ONE of these is needed. The backend checks, in order: `OWNER_UID` env var, then the
Firebase custom claim `ayra_owner=true`.
```bash
# Find your Firebase UID: Firebase Console > Authentication > Users > copy UID
# Option A (simplest): set OWNER_UID at deploy time (step 3).
# Option B (custom claim): from a trusted machine with firebase-admin, run:
#   admin.auth().setCustomUserClaims(UID, { ayra_owner: true })
#   The user must sign out and sign in again for the claim to appear in their token.
```

## 3. Deploy to Cloud Run
```bash
cd ayra/backend
npm install
gcloud run deploy ayra-backend \
  --source . \
  --region us-central1 \
  --allow-unauthenticated \
  --set-env-vars GCP_PROJECT_ID=YOUR_PROJECT_ID,OWNER_UID=YOUR_FIREBASE_UID,GEMINI_TEXT_MODEL=gemini-3.5-flash,GEMINI_LIVE_MODEL=gemini-2.5-flash-native-audio-preview-12-2025
# Copy the Service URL it prints, e.g. https://ayra-backend-abc123-uc.a.run.app
# --allow-unauthenticated means the SERVICE accepts HTTP, but every /v1/* route still
# requires a valid Firebase ID token, and key routes require the owner check. Do not
# remove requireAuth/requireOwner from server.js.
```

## 4. Least-privilege IAM for the Cloud Run service account
Cloud Run runs as `PROJECT_NUMBER-compute@developer.gserviceaccount.com` by default.
Grant ONLY these (Cloud Console > IAM, or gcloud):
- `roles/secretmanager.secretAccessor` — read key versions for generation/Live
- `roles/secretmanager.secretCreator` + `roles/secretmanager.secretVersionAdder` — create secrets/versions on owner submit
- `roles/secretmanager.secretVersionManager` — disable versions on delete (or use secretVersionManager only if your org allows it; otherwise delete only clears metadata and you must disable versions manually in Console)
- `roles/datastore.user` — slot metadata in Firestore (masked ids + health only, never keys)
- `roles/firebaseauth.viewer` is NOT enough for verifyIdToken; the Admin SDK uses the
  service account's own credentials — no extra Firebase role is needed if the service
  account belongs to the same project. If it is a different project, grant
  `roles/firebaseauth.admin` narrowly, or keep backend + Firebase in one project.
Do NOT grant `roles/owner`, `roles/editor`, or `roles/secretmanager.admin`.

## 5. Create Gemini keys — QUOTA WARNING (read this before creating backups)
Different API keys in the SAME Google Cloud project do NOT create independent quota pools.
They share that project's quota. A backup key in the same project helps only for a revoked/
invalid key, NOT for a quota outage.
For genuine independent backup capacity: create each key in a SEPARATE Google Cloud project
(Google AI Studio > Create API key > select a different project for each slot), and tell
the owner in the dashboard (the app shows this warning permanently).
Never promise unlimited quota or unlimited free usage. Free-tier limits are per-project
and change; check Google AI Studio > Quotas for your project.

## 6. Set up AYRA to use the backend
1. In AYRA: Settings > Backend URL > paste the Cloud Run Service URL > back.
2. Sign in as the owner account (the UID from step 2).
3. Settings > API Key Manager (owner only) > Slot 1 > paste key > Save. The backend
   tests the key server-side FIRST; only a valid key is stored in Secret Manager.
   The field is cleared and only `••••last4` is ever shown again.
4. Repeat for Slot 2 (Backup) and optionally Slot 3. Use ↑/↓ Priority to reorder,
   Enable/Disable to pause a key, Test Connection to health-check one key.
5. Text chat now uses the backend proxy (Settings > Backend URL set). Image analysis
   still uses Firebase in v1 (backend /generate is text-only).

## 7. Secret rotation
- To rotate: API Key Manager > slot > Replace > paste the new key. The backend adds a
  NEW Secret Manager version; the old version remains (disabled on Delete, or manually
  in Console > Secret Manager > Versions > Disable/Destroy after you confirm the new
  key works). Never delete the only working version before testing the replacement.
- To delete: Delete button disables all versions for that slot and clears its metadata.
  It does not destroy versions by default (safer recovery); destroy them manually in
  Console if you need hard deletion.

## 8. Live voice via the backend
- Android Live in v2 still uses Firebase AI Logic directly with the selected voice
  (Soft & Warm / Sulafat or Soft & Deep / Fenrir) and the LiveFailoverManager
  (clean up + new session + same voice, 1s/2s/4s backoff, 3 attempts).
- The backend Live relay (`/live` WebSocket + `POST /v1/live/session` ticket, 5-minute
  single-use) is implemented server-side for a future Android relay client. The relay
  forwards client audio to Gemini, and on a recoverable close it reconnects with the next
  healthy key and sends `{type:"ayra_failover"}` — a new WebSocket can never change its
  key mid-session, so this is always a new session. Context restoration is best-effort:
  the client should re-send a short summary after a failover message.
- Direct ephemeral tokens: `ephemeral.js` attempts Gemini's authTokens endpoint and
  fails loudly if Google rejects it. It never returns a fake token. Verify the current
  authTokens schema in the official Gemini API docs before using it in production.

## 9. How to test failover (after deploy, on a real phone + backend)
1. One key: Slot 1 only > chat works, dashboard shows Slot 1 active.
2. Two/three keys: add Slots 2/3 > dashboard shows priorities.
3. Bad key: paste a fake key > backend rejects it at Save (validation first) — it is
   NOT stored. To test invalid-key failover, first save a valid key, then revoke it in
   Google AI Studio, then Test Connection (marks it invalid) and chat — the next key
   should serve the reply and failover count should increase.
4. Quota: use a key with a tiny quota, send many requests until 429, then chat again —
   the backend should skip the rate-limited key (60s cooldown) and use the next key.
   In the SAME project this may still 429 on all keys — that is the shared-quota limit
   in step 5, not a bug in failover.
5. Backup failure: disable Slot 2, revoke Slot 1, chat — Slot 3 should serve.
6. Recovery: re-enable/replace a failed key, Test Connection (healthy) — it becomes
   eligible again and can serve the next request in priority order.
7. Live: start Live, kill network briefly, Reconnect — same selected voice, new session.
8. Owner-only: sign in as a different account > API Key Manager shows "Owner only"
   and no key fields. Sign out/in as owner to restore access.
9. Never test with a production key you cannot revoke. Use a test key first.

## 10. Troubleshooting
- "Backend not configured" in app: Backend URL is blank, or Cloud Run URL is wrong.
- 401: sign out/in again (ID token expired) or OWNER_UID mismatch.
- 403 Owner only: the signed-in UID is not OWNER_UID and has no ayra_owner claim.
- 503 No healthy key: all keys disabled, in cooldown, invalid, or not configured.
- Live relay 4401: ticket expired (5 min) or already used — request a new session.
- If `npm install` fails in Cloud Shell, check Node >= 20 (`node -v`).
