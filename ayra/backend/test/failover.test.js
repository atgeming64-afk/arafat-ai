const test = require('node:test');
const assert = require('node:assert');
const { classifyGeminiFailure, eligibleSlots, backoffMs } = require('../failover');
test('429 fails over, 400 invalid input does not', () => {
  assert.equal(classifyGeminiFailure(429, '').failover, true);
  assert.equal(classifyGeminiFailure(400, 'INVALID_ARGUMENT').failover, false);
  assert.equal(classifyGeminiFailure(403, '').failover, false);
  assert.equal(classifyGeminiFailure(404, '').failover, false);
});
test('invalid key fails over after marking unhealthy', () => {
  const r = classifyGeminiFailure(400, 'API_KEY_INVALID: API key not valid.');
  assert.equal(r.failover, true); assert.equal(r.health, 'invalid_credential');
});
test('503 and network failures fail over; cooldown excludes keys; backoff is bounded', () => {
  assert.equal(classifyGeminiFailure(503, '').failover, true);
  assert.equal(classifyGeminiFailure(0, '').failover, true);
  const now = Date.now();
  const slots = [{ slot: 1, priority: 1, configured: true, enabled: true, health: 'healthy', cooldownUntil: 0 }, { slot: 2, priority: 2, configured: true, enabled: true, health: 'healthy', cooldownUntil: now + 60000 }, { slot: 3, priority: 3, configured: true, enabled: false, health: 'healthy', cooldownUntil: 0 }];
  assert.deepEqual(eligibleSlots(slots, now).map(s => s.slot), [1]);
  assert.deepEqual([backoffMs(0), backoffMs(1), backoffMs(2)], [300, 600, 1200]);
});
