package com.ayra.assistant.core

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** Arafat AI v3 — offline engine tests (pure JVM, no Android). */
class OfflineEngineTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    // Friday 2026-11-27 19:00 Dhaka.
    private val eveningMs = ZonedDateTime.of(2026, 11, 27, 19, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val morningMs = ZonedDateTime.of(2026, 11, 27, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val engine = OfflineEngine(clock = { eveningMs }, zone = zone)

    @Test fun bengaliDigitsMath() {
        val r = engine.answer("২+৩*৪")
        assertNotNull(r)
        assertTrue("expected 14 in '${r?.reply}'", r!!.reply.contains("14"))
    }

    @Test fun englishMathRespectsPrecedence() {
        val r = engine.answer("calculate 10 + 2 * 3")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("16"))
    }

    @Test fun bracketsAndPower() {
        val r = engine.answer("(2 + 3) ^ 2")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("25"))
    }

    @Test fun percentageOf() {
        val r = engine.answer("50% of 200")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("100"))
    }

    @Test fun simpleEquation() {
        val r = engine.answer("x + 5 = 12")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("x = 7"))
    }

    @Test fun unitConversionKmToM() {
        val r = engine.answer("5 km to m")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("5000"))
    }

    @Test fun celsiusToFahrenheit() {
        val r = engine.answer("100 c to f")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("212"))
    }

    @Test fun dayOfWeekBengali() {
        // 2026-11-27 is a Friday.
        val r = engine.answer("আজ কি বার?")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("শুক্রবার"))
    }

    @Test fun timeAnswer() {
        val r = engine.answer("এখন কয়টা বাজে?")
        assertNotNull(r)
        assertTrue(r!!.reply.contains("07:00"))
    }

    @Test fun creatorAnswer() {
        val r = engine.answer("তোমাকে কে বানিয়েছে?")
        assertNotNull(r)
        assertEquals(SystemPrompt.CREATOR_ANSWER, r!!.reply)
    }

    @Test fun creatorAnswerEnglish() {
        val r = engine.answer("who made you?")
        assertNotNull(r)
        assertEquals(SystemPrompt.CREATOR_ANSWER, r!!.reply)
    }

    @Test fun noteCommandSavesNote() {
        val r = engine.answer("note rakho: bazar - dudh, dim")
        assertNotNull(r)
        assertNotNull(r!!.noteToSave)
        assertEquals("bazar", r.noteToSave!!.title)
        assertEquals("dudh, dim", r.noteToSave!!.body)
    }

    @Test fun reminderCommandParsesTime() {
        val morning = OfflineEngine(clock = { morningMs }, zone = zone)
        val r = morning.answer("remind me at 7pm: oshudh khawa")
        assertNotNull(r)
        assertNotNull(r!!.reminderToSave)
        assertEquals("oshudh khawa", r.reminderToSave!!.title)
        // 2026-11-27 19:00 Dhaka.
        val expected = ZonedDateTime.of(2026, 11, 27, 19, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, r.reminderToSave!!.triggerMs)
    }

    @Test fun unknownQuestionReturnsNull() {
        assertNull(engine.answer("Explain quantum entanglement in detail"))
        assertNull(engine.answer("Who won the 2026 World Cup?"))
    }

    @Test fun phoneNumberIsNotMaths() {
        assertNull(engine.answer("01712345678"))
    }
}
