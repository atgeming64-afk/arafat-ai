'use strict';
/**
 * AYRA backend — Cloud Run + Secret Manager + Firebase Auth.
 * WHAT IT DOES: stores Gemini keys ONLY in Secret Manager, validates them server-side
 * before storing, proxies text generation with 3-key failover, and relays Live sessions.
 * WHAT IT NEVER DOES: returns a raw key, logs a key/prompt/audio, trusts a client owner
 * flag, or stores a key in Firestore/DataStore/files/BuildConfig.
 * NOT DEPLOYED by delivering this code. Follow DEPLOY.md to deploy it, then paste the
 * Cloud Run URL into AYRA Settings > Backend URL. Until then the Android Key Manager
 * correctly shows "Backend not configured".
 */
const express = require('express');
const http = require('http');
const crypto = require('crypto');
const { WebSocketServer } = require('ws');
const admin = require('firebase-admin');
const { SecretManagerServiceClient } = require('@google-cloud/secret-manager');
const { classifyGeminiFailure, cooldownFor, eligibleSlots, backoffMs } = require('./failover');
const { attachLiveRelay } = require('./liveRelay');

const PROJECT_ID = process.env.GCP_PROJECT_ID || process.env.GOOGLE_CLOUD_PROJECT || '';
const OWNER_UID = process.env.OWNER_UID || '';
const TEXT_MODEL = process.env.GEMINI_TEXT_MODEL || 'gemini-3.5-flash';
const LIVE_MODEL = process.env.GEMINI_LIVE_MODEL || 'gemini-2.5-flash-native-audio-preview-12-2025';
const AYRA_VOICES = ['Sulafat', 'Fenrir']; // v2: two selectable soft voices (Android sends the selected one)
const AYRA_VOICE = 'Sulafat'; // default voice when the client sends none
const PORT = Number(process.env.PORT || 8080);

let adminReady = false;
try {
  if (PROJECT_ID) { admin.initializeApp({ projectId: PROJECT_ID }); adminReady = true; }
} catch (e) { console.error('Firebase Admin init failed (set GCP_PROJECT_ID):', e.message); }
const secrets = new SecretManagerServiceClient();
const db = adminReady ? admin.firestore() : null;

const LABELS = { 1: 'Primary', 2: 'Backup', 3: 'Secondary Backup' };
function secretId(slot) { return `ayra-gemini-key-slot-${slot}`; }
function maskedFromKey(key) { return '••••' + String(key).slice(-4); } // masked identifier only, never the key
function sleep(ms) { return new Promise(r => setTimeout(r, ms)); }

async function getSlotMeta(slot) {
  if (!db) return null;
  const doc = await db.collection('ayra_key_slots').doc(String(slot)).get();
  if (!doc.exists) return { slot, label: LABELS[slot], priority: slot, enabled: true, configured: false, maskedId: '', health: 'not_configured', lastSuccessMs: null, lastFailureReason: null, failoverCount: 0, cooldownUntil: 0, consecutiveFailures: 0 };
  return { slot, ...doc.data() };
}
async function listSlots() { const out = []; for (const s of [1, 2, 3]) out.push(await getSlotMeta(s)); return out.sort((a, b) => a.priority - b.priority); }
async function saveSlotMeta(slot, patch) { if (db) await db.collection('ayra_key_slots').doc(String(slot)).set(patch, { merge: true }); }
async function bumpTotalFailovers() { if (!db) return; const ref = db.collection('ayra_meta').doc('failover'); await db.runTransaction(async (tx) => { const d = await tx.get(ref); tx.set(ref, { total: (d.exists ? (d.data().total || 0) : 0) + 1 }, { merge: true }); }); }
async function getKey(slot) {
  const [version] = await secrets.accessSecretVersion({ name: `projects/${PROJECT_ID}/secrets/${secretId(slot)}/versions/latest` });
  return version.payload.data.toString('utf8');
}
async function ensureSecret(slot) {
  try { await secrets.createSecret({ parent: `projects/${PROJECT_ID}`, secretId: secretId(slot), secret: { replication: { automatic: {} } } }); } catch (e) { if (!String(e.message).includes('already exists')) throw e; }
}
async function testKeyWithGemini(key) {
  // Safe, minimal server-side validation: one tiny generation. No user content is sent.
  const res = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${TEXT_MODEL}:generateContent?key=${encodeURIComponent(key)}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ contents: [{ parts: [{ text: 'Reply with exactly: ok' }] }] }),
  });
  const text = await res.text();
  return { ok: res.ok, status: res.status, text };
}
async function geminiGenerate(key, prompt, systemInstruction) {
  const res = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${TEXT_MODEL}:generateContent?key=${encodeURIComponent(key)}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ contents: [{ parts: [{ text: prompt }] }], systemInstruction: { parts: [{ text: systemInstruction }] } }),
  });
  const text = await res.text();
  if (!res.ok) return { ok: false, status: res.status, text };
  try { const j = JSON.parse(text); const out = j.candidates?.[0]?.content?.parts?.map(p => p.text || '').join('') || ''; return { ok: true, status: 200, text: out }; }
  catch (_) { return { ok: false, status: 502, text }; }
}
async function markFailure(slotMeta, health, reason) {
  const consecutive = (slotMeta.consecutiveFailures || 0) + 1;
  const cooldownUntil = Date.now() + cooldownFor(health);
  // Circuit breaker: 3 consecutive failures keeps the key in cooldown (already set above).
  await saveSlotMeta(slotMeta.slot, { health, lastFailureReason: reason.slice(0, 300), cooldownUntil, consecutiveFailures: consecutive, failoverCount: (slotMeta.failoverCount || 0) + 1 });
}
async function markSuccess(slotMeta) { await saveSlotMeta(slotMeta.slot, { health: 'healthy', lastSuccessMs: Date.now(), cooldownUntil: 0, consecutiveFailures: 0 }); }

// --- Auth: Firebase ID token, owner verified SERVER-SIDE. Never trust a client flag. ---
async function requireAuth(req, res, next) {
  try {
    const token = (req.headers.authorization || '').replace(/^Bearer\s+/i, '');
    if (!token || !adminReady) return res.status(503).json({ error: 'Backend not configured (Firebase Admin). See DEPLOY.md.' });
    const decoded = await admin.auth().verifyIdToken(token);
    req.user = decoded; next();
  } catch (e) { return res.status(401).json({ error: 'Sign-in token invalid or expired. Sign out and sign in again.' }); }
}
function requireOwner(req, res, next) {
  const isOwner = (OWNER_UID && req.user.uid === OWNER_UID) || req.user.ayra_owner === true;
  if (!isOwner) return res.status(403).json({ error: 'Owner only. This account is not the AYRA owner (server-side check).' });
  next();
}

const app = express();
app.use(express.json({ limit: '200kb' })); // keys + short prompts only; no audio/files here
app.get('/health', async (req, res) => { const slots = adminReady ? await listSlots() : []; res.json({ ok: true, model: TEXT_MODEL, voice: AYRA_VOICE, configuredSlots: slots.filter(s => s.configured).length, note: 'Different keys in the same Google Cloud project do NOT create independent quota pools. Use separate projects per key for genuine backup capacity.' }); });

app.get('/v1/keys/status', requireAuth, async (req, res) => {
  const isOwner = (OWNER_UID && req.user.uid === OWNER_UID) || req.user.ayra_owner === true;
  if (!isOwner) return res.json({ isOwner: false, slots: [], totalFailoverCount: 0, currentModel: TEXT_MODEL, currentVoice: AYRA_VOICE, liveStatus: 'unknown' });
  const slots = await listSlots();
  const active = eligibleSlots(slots)[0] || null;
  let total = 0; if (db) { const d = await db.collection('ayra_meta').doc('failover').get(); total = d.exists ? (d.data().total || 0) : 0; }
  res.json({ isOwner: true, activeSlot: active ? active.slot : null, slots: slots.map(s => ({ slot: s.slot, label: s.label, priority: s.priority, enabled: s.enabled, configured: s.configured, maskedId: s.maskedId || '', health: s.health, lastSuccessMs: s.lastSuccessMs || null, lastFailureReason: s.lastFailureReason || null, failoverCount: s.failoverCount || 0 })), totalFailoverCount: total, currentModel: TEXT_MODEL, currentVoice: AYRA_VOICE, liveStatus: active ? 'ready' : 'no healthy key' });
});

app.post('/v1/keys', requireAuth, requireOwner, async (req, res) => {
  const slot = Number(req.body.slot); const key = String(req.body.key || '');
  if (![1, 2, 3].includes(slot)) return res.status(400).json({ error: 'Slot must be 1, 2 or 3.' });
  if (key.length < 10) return res.status(400).json({ error: 'Key looks too short.' });
  // Step 5 then 6 of the spec: validate server-side FIRST, store ONLY if valid.
  const test = await testKeyWithGemini(key);
  if (!test.ok) { const c = classifyGeminiFailure(test.status, test.text); return res.status(400).json({ error: `Key validation failed: ${c.reason}` }); }
  try {
    await ensureSecret(slot);
    const [version] = await secrets.addSecretVersion({ parent: `projects/${PROJECT_ID}/secrets/${secretId(slot)}`, payload: { data: Buffer.from(key, 'utf8') } });
    // Key is now in Secret Manager. This process does not retain it after this handler returns.
    await saveSlotMeta(slot, { label: LABELS[slot], priority: slot, enabled: true, configured: true, maskedId: maskedFromKey(key), health: 'healthy', lastSuccessMs: Date.now(), lastFailureReason: null, cooldownUntil: 0, consecutiveFailures: 0, secretVersion: version.name });
    res.json({ slot, maskedId: maskedFromKey(key), status: 'saved' });
  } catch (e) { res.status(500).json({ error: `Could not store key in Secret Manager: ${e.message.slice(0, 300)}` }); }
});

app.post('/v1/keys/:slot/test', requireAuth, requireOwner, async (req, res) => {
  const slot = Number(req.params.slot); const meta = await getSlotMeta(slot);
  if (!meta.configured) return res.status(400).json({ error: 'Key not configured for this slot.' });
  try { const key = await getKey(slot); const test = await testKeyWithGemini(key); if (test.ok) { await markSuccess(meta); return res.json({ status: 'healthy', detail: 'Key responded successfully.' }); } const c = classifyGeminiFailure(test.status, test.text); await markFailure(meta, c.health, c.reason); return res.json({ status: c.health, detail: c.reason }); }
  catch (e) { return res.status(500).json({ error: e.message.slice(0, 300) }); }
});

app.delete('/v1/keys/:slot', requireAuth, requireOwner, async (req, res) => {
  const slot = Number(req.params.slot);
  try {
    const [versions] = await secrets.listSecretVersions({ parent: `projects/${PROJECT_ID}/secrets/${secretId(slot)}` });
    for (const v of versions) { try { await secrets.disableSecretVersion({ name: v.name }); } catch (_) {} }
  } catch (_) { /* secret may not exist yet */ }
  await saveSlotMeta(slot, { configured: false, maskedId: '', health: 'not_configured', lastFailureReason: null, cooldownUntil: 0, consecutiveFailures: 0 });
  res.json({ slot, status: 'deleted' });
});

app.patch('/v1/keys/priority', requireAuth, requireOwner, async (req, res) => {
  const order = req.body.order;
  if (!Array.isArray(order) || order.length !== 3 || new Set(order.map(Number)).size !== 3 || !order.every(n => [1, 2, 3].includes(Number(n)))) return res.status(400).json({ error: 'Order must be a permutation of [1,2,3].' });
  for (let i = 0; i < 3; i++) await saveSlotMeta(Number(order[i]), { priority: i + 1 });
  res.json({ order });
});
app.patch('/v1/keys/:slot', requireAuth, requireOwner, async (req, res) => {
  const slot = Number(req.params.slot); await saveSlotMeta(slot, { enabled: !!req.body.enabled });
  res.json({ slot, enabled: !!req.body.enabled });
});

// --- Text generation with real server-side failover ---
app.post('/v1/generate', requireAuth, async (req, res) => {
  const prompt = String(req.body.prompt || ''); const systemInstruction = String(req.body.systemInstruction || '');
  if (!prompt) return res.status(400).json({ error: 'Prompt is required.' });
  const slots = eligibleSlots(await listSlots());
  if (slots.length === 0) return res.status(503).json({ error: 'No healthy API key available. Owner: check Settings > API Key Manager for key health.' });
  for (let i = 0; i < slots.length; i++) {
    const slot = slots[i];
    try {
      const key = await getKey(slot.slot);
      const r = await geminiGenerate(key, prompt, systemInstruction);
      if (r.ok) { await markSuccess(slot); return res.json({ text: r.text, slot: slot.slot, failoverUsed: i > 0 }); }
      const c = classifyGeminiFailure(r.status, r.text);
      if (!c.failover) return res.status(r.status).json({ error: c.reason }); // do NOT switch keys for bad input/model/permission
      await markFailure(slot, c.health, c.reason); await bumpTotalFailovers();
      if (i < slots.length - 1) await sleep(backoffMs(i));
    } catch (e) {
      const c = classifyGeminiFailure(0, e.message); await markFailure(slot, c.health, c.reason); await bumpTotalFailovers();
      if (i < slots.length - 1) await sleep(backoffMs(i));
    }
  }
  res.status(503).json({ error: 'All configured API keys failed (quota, outage or invalid credentials). Owner: check API Key Manager health and quota.' });
});

// --- Live tickets (relay mode). Single-use, 5 minutes, owner-only in v1. ---
const tickets = new Map();
app.post('/v1/live/session', requireAuth, requireOwner, async (req, res) => {
  const ticket = crypto.randomUUID();
  const requestedVoice = String(req.body?.voice || '');
  const voice = AYRA_VOICES.includes(requestedVoice) ? requestedVoice : AYRA_VOICE;
  tickets.set(ticket, { createdMs: Date.now(), model: LIVE_MODEL, voice });
  setTimeout(() => tickets.delete(ticket), 5 * 60_000);
  const host = req.get('host');
  res.json({ ticket, wsUrl: `wss://${host}/live?ticket=${ticket}`, expiresMs: Date.now() + 5 * 60_000, mode: 'relay' });
});
function consumeTicket(ticket) { const s = tickets.get(ticket); if (!s) return null; tickets.delete(ticket); return s; }

const server = http.createServer(app);
const wss = new WebSocketServer({ server, path: '/live' });
attachLiveRelay(wss, { consumeTicket, listSlots, getKey, markFailure });
server.listen(PORT, () => console.log(`AYRA backend listening on ${PORT}. Model=${TEXT_MODEL} Live=${LIVE_MODEL} Voice=${AYRA_VOICE}`));
