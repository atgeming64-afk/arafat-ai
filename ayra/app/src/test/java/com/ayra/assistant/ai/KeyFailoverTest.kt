package com.ayra.assistant.ai

import org.junit.Assert.*
import org.junit.Test

/** Arafat AI v3 — key failover policy tests (pure JVM, no Android). */
class KeyFailoverTest {

    @Test fun firstPickIsSlot1() {
        val p = KeyFailoverPolicy()
        assertEquals(1, p.pickSlot(nowMs = 1_000L))
    }

    @Test fun rateLimitCooldownIs60Seconds() {
        val p = KeyFailoverPolicy()
        p.recordFailure(1, statusCode = 429, isNetworkError = false, nowMs = 1_000L)
        assertEquals("slot 1 cooling down, slot 2 should be picked", 2, p.pickSlot(nowMs = 30_000L))
        assertEquals("slot 1 back after 60s", 1, p.pickSlot(nowMs = 61_001L))
    }

    @Test fun serverErrorCooldownIs60Seconds() {
        val p = KeyFailoverPolicy()
        p.recordFailure(1, statusCode = 503, isNetworkError = false, nowMs = 0L)
        assertEquals(2, p.pickSlot(nowMs = 10_000L))
    }

    @Test fun invalidKeyCooldownIs5Minutes() {
        val p = KeyFailoverPolicy()
        p.recordFailure(1, statusCode = 401, isNetworkError = false, nowMs = 0L)
        assertEquals(2, p.pickSlot(nowMs = 60_000L))
        assertEquals(1, p.pickSlot(nowMs = 5 * 60_000L + 1))
    }

    @Test fun allSlotsCoolingDownReturnsNull() {
        val p = KeyFailoverPolicy()
        p.recordFailure(1, statusCode = 429, isNetworkError = false, nowMs = 0L)
        p.recordFailure(2, statusCode = 429, isNetworkError = false, nowMs = 0L)
        assertNull(p.pickSlot(nowMs = 10_000L))
        assertTrue(p.millisUntilAvailable(nowMs = 10_000L) > 0)
        assertEquals(0L, p.millisUntilAvailable(nowMs = 61_000L))
    }

    @Test fun badRequestDoesNotFailover() {
        val p = KeyFailoverPolicy()
        assertFalse(p.shouldFailover(statusCode = 400, isNetworkError = false))
        assertFalse(p.shouldFailover(statusCode = 404, isNetworkError = false))
        assertTrue(p.shouldFailover(statusCode = 429, isNetworkError = false))
        assertTrue(p.shouldFailover(statusCode = 401, isNetworkError = false))
        assertTrue(p.shouldFailover(statusCode = 500, isNetworkError = false))
        assertTrue(p.shouldFailover(statusCode = null, isNetworkError = true))
    }

    @Test fun successClearsCooldown() {
        val p = KeyFailoverPolicy()
        p.recordFailure(1, statusCode = 429, isNetworkError = false, nowMs = 0L)
        p.recordSuccess(1)
        assertEquals(1, p.pickSlot(nowMs = 10_000L))
    }
}
