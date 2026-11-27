'use strict';
// Ephemeral Live token adapter — HONEST LIMIT.
// Gemini Live direct-client auth uses constrained ephemeral tokens (authTokens.create)
// in current Gemini API documentation, but the exact request schema is versioned and
// must be verified against the current official docs before production use.
// This function therefore ATTEMPTS the documented endpoint and throws a clear error
// if Google rejects it. It NEVER returns a fake token.
// AYRA's primary Live path in v1 is the backend relay (liveRelay.js): the client
// connects to Cloud Run with a short-lived backend ticket, and Cloud Run owns the
// Gemini WebSocket with the Secret Manager key. No long-lived key ever reaches the client.
async function createEphemeralToken({ apiKey, model, voiceName, systemInstruction }) {
  const url = `https://generativelanguage.googleapis.com/v1beta/authTokens?key=${encodeURIComponent(apiKey)}`;
  const body = {
    // Verify this shape against the current Gemini API authTokens reference before use.
    config: { model, speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName } } }, systemInstruction: { parts: [{ text: systemInstruction }] } },
    uses: 1,
  };
  const res = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
  const text = await res.text();
  if (!res.ok) throw new Error(`Ephemeral token creation failed (${res.status}): ${text.slice(0, 300)}`);
  return JSON.parse(text);
}
module.exports = { createEphemeralToken };
