package com.ayra.assistant.ai

/**
 * Arafat AI v3 — pure key-failover policy (no Android, unit-testable).
 *
 * Rules (same as the PC v2.1 / backend v1.1 policy):
 * - Slot order: Key 1 first, then Key 2.
 * - 429 / 5xx -> the failed slot cools down 60 seconds.
 * - 401 / 403 (invalid / revoked key) -> the failed slot cools down 5 minutes.
 *   (A 401/403 is NOT retried on the same slot — the other slot is tried instead.)
 * - Network error (no HTTP status) -> the failed slot cools down 30 seconds.
 * - 400 / 404 (bad request / unknown model) -> NOT a key problem: do NOT fail over,
 *   surface the error instead.
 * A slot in cooldown is skipped by [pickSlot]. When every slot is cooling down,
 * [pickSlot] returns null and the caller must surface "try again in X seconds".
 */
class KeyFailoverPolicy {
    data class SlotState(val cooldownUntilMs: Long = 0L, val consecutiveFailures: Int = 0)

    private val states = mutableMapOf<Int, SlotState>()

    fun cooldownMsFor(statusCode: Int?, isNetworkError: Boolean): Long = when {
        isNetworkError -> 30_000L
        statusCode == 429 || (statusCode != null && statusCode in 500..599) -> 60_000L
        statusCode == 401 || statusCode == 403 -> 5 * 60_000L
        else -> 0L
    }

    /** True when this failure should move to the next key (rather than surface the error). */
    fun shouldFailover(statusCode: Int?, isNetworkError: Boolean): Boolean {
        if (isNetworkError) return true
        return statusCode == 429 || statusCode == 401 || statusCode == 403 ||
            (statusCode != null && statusCode in 500..599)
    }

    fun recordFailure(slot: Int, statusCode: Int?, isNetworkError: Boolean, nowMs: Long) {
        val cd = cooldownMsFor(statusCode, isNetworkError)
        val prev = states[slot] ?: SlotState()
        states[slot] = prev.copy(
            cooldownUntilMs = if (cd > 0) nowMs + cd else prev.cooldownUntilMs,
            consecutiveFailures = prev.consecutiveFailures + 1,
        )
    }

    fun recordSuccess(slot: Int) {
        states[slot] = SlotState(cooldownUntilMs = 0L, consecutiveFailures = 0)
    }

    /** First usable slot in priority order (1, then 2), or null if all are cooling down. */
    fun pickSlot(nowMs: Long, slotCount: Int = 2): Int? {
        for (slot in 1..slotCount) {
            val s = states[slot] ?: SlotState()
            if (nowMs >= s.cooldownUntilMs) return slot
        }
        return null
    }

    fun millisUntilAvailable(nowMs: Long, slotCount: Int = 2): Long {
        var min = Long.MAX_VALUE
        for (slot in 1..slotCount) {
            val s = states[slot] ?: SlotState()
            if (nowMs >= s.cooldownUntilMs) return 0L
            min = minOf(min, s.cooldownUntilMs - nowMs)
        }
        return if (min == Long.MAX_VALUE) 0L else min
    }
}
