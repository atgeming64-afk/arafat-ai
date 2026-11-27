'use strict';
// Pure failover classification + cooldown logic. Unit-tested in test/failover.test.js.
// NO key material, prompt text or audio is ever logged here.
const COOLDOWN = { rate_limited: 60_000, temporarily_unavailable: 30_000, invalid_credential: 5 * 60_000 };
function classifyGeminiFailure(status, bodyText) {
  const text = String(bodyText || '');
  if (status === 429) return { failover: true, health: 'rate_limited', reason: 'Quota exceeded (429).' };
  if (status === 503 || status === 502 || status >= 500) return { failover: true, health: 'temporarily_unavailable', reason: `Temporary provider outage (${status}).` };
  if (status === 0) return { failover: true, health: 'temporarily_unavailable', reason: 'Temporary network failure.' };
  if (/API_KEY_INVALID|API key not valid|API_KEY_EXPIRED|API_KEY_REVOKED/i.test(text)) return { failover: true, health: 'invalid_credential', reason: 'API credential rejected (invalid or revoked).' };
  // Do NOT failover for these: invalid user input, unsupported model, unrelated permissions, app bugs, bad function args.
  if (status === 400) return { failover: false, health: 'healthy', reason: 'Invalid request (400) — not a key failure. Fix the request; do not switch keys.' };
  if (status === 403) return { failover: false, health: 'healthy', reason: 'Permission error (403) unrelated to credentials — not a key failure.' };
  if (status === 404) return { failover: false, health: 'healthy', reason: 'Unsupported model or endpoint (404) — not a key failure.' };
  return { failover: false, health: 'healthy', reason: `Unclassified error (${status}).` };
}
function isInCooldown(slot, now = Date.now()) { return slot.cooldownUntil && slot.cooldownUntil > now; }
function cooldownFor(health) { return COOLDOWN[health] || 30_000; }
function eligibleSlots(slots, now = Date.now()) {
  return slots.filter(s => s.configured && s.enabled && s.health !== 'invalid_credential' && s.health !== 'disabled' && !isInCooldown(s, now))
    .sort((a, b) => a.priority - b.priority);
}
function backoffMs(attemptIndex) { return 300 * Math.pow(2, attemptIndex); } // 300, 600, 1200ms between keys
module.exports = { classifyGeminiFailure, isInCooldown, cooldownFor, eligibleSlots, backoffMs };
