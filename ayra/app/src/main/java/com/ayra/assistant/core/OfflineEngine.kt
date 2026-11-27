package com.ayra.assistant.core

import com.ayra.assistant.data.model.NoteItem
import com.ayra.assistant.data.model.ReminderItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.pow

/**
 * Arafat AI v3 OFFLINE ENGINE — works with ZERO internet.
 *
 * HONEST SCOPE (shown in the UI as well): offline is a small LOCAL engine only.
 * It can do: maths, date/time/day, unit conversions, a small fixed Q&A
 * (who made Arafat AI, what can you do, greetings), and offline notes/reminders.
 * It CANNOT do: full LLM chat, Live voice calls, image understanding, web
 * search, or any advanced skill. Those need online + a Gemini API key.
 * Phone control (open app / call / WhatsApp / SMS) is separate — it uses
 * Android Intents and also works offline, via [VoiceCommandParser] +
 * DeviceActionExecutor, never through this engine.
 *
 * Pure Kotlin (no Android classes) so it is unit-testable on the JVM.
 */
data class OfflineResult(
    val reply: String,
    val noteToSave: NoteItem? = null,
    val reminderToSave: ReminderItem? = null,
)

class OfflineEngine(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zone: ZoneId = ZoneId.of("Asia/Dhaka"),
) {
    private val bnDigits = mapOf('০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4', '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9')

    /** Normalise Bengali digits + Bengali operator words to ASCII, for parsing. */
    fun normaliseDigits(input: String): String = buildString {
        for (c in input) append(bnDigits[c] ?: c)
    }

    /** Returns null when the message is NOT answerable offline. */
    fun answer(rawText: String, notes: List<NoteItem> = emptyList()): OfflineResult? {
        val text = rawText.trim()
        if (text.isEmpty()) return null
        val lower = normaliseDigits(text).lowercase()
        // Notes / reminders first (they are local actions, not Q&A).
        parseNoteCommand(text)?.let { return it }
        parseReminderCommand(text)?.let { return it }
        if (lower.contains("amar note") || lower.contains("amar notes") || lower.contains("show notes") || lower.contains("note gulo") || lower.contains("note gulo dekhao")) {
            if (notes.isEmpty()) return OfflineResult("Offline: তোমার কোনো note save করা নেই এখনো।")
            return OfflineResult("Offline — তোমার notes:\n" + notes.take(5).joinToString("\n") { "• ${it.title}: ${it.body}" })
        }
        // Creator / identity — fixed local answers.
        if (isCreatorQuestion(lower)) {
            return OfflineResult("আমাকে বানিয়েছে আমার সুইট বস আরাফাত। 💛")
        }
        if (lower.contains("tumi ke") || lower.contains("who are you") || lower.contains("tomar nam ki") || lower.contains("what is your name")) {
            return OfflineResult("আমি Arafat AI — তোমার নিজের AI companion। এখন offline আছি, তাই শুধু basic chat করতে পারবো।")
        }
        if (lower.contains("tumi ki korte paro") || lower.contains("what can you do") || lower.contains("ki ki korte paro")) {
            return OfflineResult(
                "Offline-এ আমি যা পারি: অঙ্ক করা, তারিখ/সময় বলা, unit convert করা, note/reminder রাখা।\n" +
                    "আর ফোন control (WhatsApp খোলা, কাউকে কল করা, অ্যাপ খোলা) — সেটাও offline চলে।\n" +
                    "Live call, ছবি বোঝা আর advanced কাজের জন্য online লাগবে।",
            )
        }
        if (Regex("^(hi+|hello|hey|assalamu alaikum|salam|nomoshkar|hii+)\b").containsMatchIn(lower) || lower == "hi" || lower == "hello") {
            return OfflineResult("Hi Arafat! আমি আছি তো। এখন offline আছি — অঙ্ক, সময়, note — এগুলো জিজ্ঞেস করো।")
        }
        if (lower.contains("dhonnobad") || lower.contains("thank")) {
            return OfflineResult("তোমাকে স্বাগতম! আর কিছু লাগলে বলো।")
        }
        // Date / time / day.
        parseDateTime(lower)?.let { return OfflineResult(it) }
        // Unit conversions.
        parseConversion(lower)?.let { return OfflineResult(it) }
        // Maths (incl. percentages and simple linear equations in x).
        parseMath(lower)?.let { return OfflineResult(it) }
        return null
    }

    private fun isCreatorQuestion(lower: String): Boolean {
        return lower.contains("tomake ke baniyeche") || lower.contains("tomake ke baniye") ||
            lower.contains("who made you") || lower.contains("who created you") ||
            lower.contains("ke baniyeche") || lower.contains("tomar creator ke") ||
            lower.contains("who is your creator")
    }

    // ---- Notes / reminders (local only) ----

    private fun parseNoteCommand(text: String): OfflineResult? {
        // "note rakho: <title> - <body>" / "note likho ..." / "save note ..."
        val m = Regex("(?i)(?:note\\s+(?:rakho|likho|save(?:\\s+kor[oa])?)|save\\s+note)\\s*[:\\-]?\\s*(.+)").find(text.trim())
            ?: return null
        val body = m.groupValues[1].trim()
        if (body.isEmpty()) return OfflineResult("Note-এ কী লিখবো বলো — যেমন: note rakho: বাজার - দুধ, ডিম।")
        val parts = body.split(Regex("\\s*-\\s*"), limit = 2)
        val title = parts[0].trim().take(60)
        val noteBody = if (parts.size > 1) parts[1].trim() else ""
        val note = NoteItem(UUID.randomUUID().toString(), title.ifBlank { "Note" }, noteBody, clock())
        return OfflineResult("Offline: note save করে দিলাম — \"$title\"।", noteToSave = note)
    }

    private fun parseReminderCommand(text: String): OfflineResult? {
        // "remind me at 7pm: <title>" / "7 tay mone koriye dio: ..." / "reminder dao ..."
        val m = Regex("(?i)(?:remind(?:\\s+me)?(?:\\s+at)?|reminder(?:\\s+dao|\\s+dio)?|mone\\s+koriye\\s+di[oy])\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?\\s*(?:ta[yi]?|tai)?\\s*[:\\-]?\\s*(.*)").find(text.trim())
            ?: return null
        var hour = m.groupValues[1].toIntOrNull() ?: return null
        val minute = m.groupValues[2].toIntOrNull() ?: 0
        val ampm = m.groupValues[3].lowercase()
        if (ampm == "pm" && hour < 12) hour += 12
        if (ampm == "am" && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return OfflineResult("সময়টা বুঝতে পারলাম না — যেমন বলো: remind me at 7pm: ওষুধ খাওয়া।")
        val title = m.groupValues[4].trim().ifBlank { "Reminder" }
        val now = LocalDate.now(zone).atTime(LocalTime.now(zone))
        var trigger = LocalDate.now(zone).atTime(hour, minute)
        if (!trigger.isAfter(now)) trigger = trigger.plusDays(1) // already passed today -> tomorrow
        val triggerMs = trigger.atZone(zone).toInstant().toEpochMilli()
        val rem = ReminderItem(UUID.randomUUID().toString(), title, triggerMs, false, null)
        return OfflineResult(
            "Offline: reminder set করে দিলাম — \"$title\", ${trigger.format(DateTimeFormatter.ofPattern("dd MMM, hh:mm a"))}।",
            reminderToSave = rem,
        )
    }

    // ---- Date / time ----

    private fun parseDateTime(lower: String): String? {
        val now = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(clock()), zone)
        val bnDays = listOf("সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার", "রবিবার")
        val enDays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val dayName = if (lower.any { it in 'ঀ'..'৿' }) bnDays[now.dayOfWeek.value - 1] else enDays[now.dayOfWeek.value - 1]
        val dateStr = now.format(DateTimeFormatter.ofPattern("dd MMMM yyyy"))
        val timeStr = now.format(DateTimeFormatter.ofPattern("hh:mm a"))
        return when {
            lower.contains("ki bar") || lower.contains("কি বার") || lower.contains("কী বার") || lower.contains("what day") || lower.contains("aj ki bar") || lower.contains("ajke ki bar") ->
                "আজ $dayName, $dateStr।"
            lower.contains("somoy") || lower.contains("সময়") || lower.contains("time") || lower.contains("koyta") || lower.contains("কয়টা") || lower.contains("বাজে") ->
                "এখন সময় $timeStr, $dayName, $dateStr।"
            lower.contains("tarikh") || lower.contains("তারিখ") || lower.contains("date") || lower.contains("ajker tarikh") ->
                "আজকের তারিখ $dateStr, $dayName।"
            else -> null
        }
    }

    // ---- Unit conversions ----

    private fun parseConversion(lower: String): String? {
        // "<number> <from> to/in <to>" — e.g. "5 km to m", "10 kg in g", "100 c to f", "5 inch to cm"
        val m = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(km|m|mi|kg|g|lb|c|f|cm|inch|in|l|ml)\\s*(?:to|in|তে|এ)\\s*(km|m|mi|kg|g|lb|c|f|cm|inch|in|l|ml)").find(lower) ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val from = m.groupValues[2]; val to = m.groupValues[3]
        val result: Double? = when (from to to) {
            "km" to "m" -> value * 1000; "m" to "km" -> value / 1000
            "km" to "mi" -> value * 0.621371; "mi" to "km" -> value / 0.621371
            "m" to "cm" -> value * 100; "cm" to "m" -> value / 100
            "cm" to "inch" -> value / 2.54; "inch" to "cm" -> value * 2.54
            "in" to "cm" -> value * 2.54; "cm" to "in" -> value / 2.54
            "kg" to "g" -> value * 1000; "g" to "kg" -> value / 1000
            "kg" to "lb" -> value * 2.20462; "lb" to "kg" -> value / 2.20462
            "l" to "ml" -> value * 1000; "ml" to "l" -> value / 1000
            "c" to "f" -> value * 9 / 5 + 32; "f" to "c" -> (value - 32) * 5 / 9
            else -> null
        } ?: return null
        return "$value $from = ${formatNumber(result)} $to"
    }

    // ---- Maths ----

    /** Returns a formatted answer, or null if this is not a maths question. */
    fun parseMath(rawLower: String): String? {
        var lower = normaliseDigits(rawLower)
        // Percentage: "50% of 200" / "200 er 50%" / "200-র 50%"
        Regex("([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*(?:of|er|এর|-)\\s*([0-9]+(?:\\.[0-9]+)?)").find(lower)?.let {
            val pct = it.groupValues[1].toDouble(); val base = it.groupValues[2].toDouble()
            return "$pct% of ${formatNumber(base)} = ${formatNumber(base * pct / 100)}"
        }
        Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(?:er|এর|-)\\s*([0-9]+(?:\\.[0-9]+)?)\\s*%").find(lower)?.let {
            val base = it.groupValues[1].toDouble(); val pct = it.groupValues[2].toDouble()
            return "$pct% of ${formatNumber(base)} = ${formatNumber(base * pct / 100)}"
        }
        // Simple linear equation in x: "x + 5 = 12", "2x = 10", "x - 3 = 7"
        Regex("^(?:solve\\s+)?(\\d*\\.?\\d*)\\s*x\\s*([+\\-])\\s*(\\d+\\.?\\d*)\\s*=\\s*(\\d+\\.?\\d*)\\s*$").find(lower.trim())?.let {
            val a = it.groupValues[1].ifBlank { "1" }.toDouble()
            val b = it.groupValues[3].toDouble(); val c = it.groupValues[4].toDouble()
            val x = if (it.groupValues[2] == "+") (c - b) / a else (c + b) / a
            return "x = ${formatNumber(x)}"
        }
        Regex("^(?:solve\\s+)?(\\d+\\.?\\d*)\\s*x\\s*=\\s*(\\d+\\.?\\d*)\\s*$").find(lower.trim())?.let {
            val a = it.groupValues[1].toDouble(); val b = it.groupValues[2].toDouble()
            return "x = ${formatNumber(b / a)}"
        }
        // Plain arithmetic expression: must look like maths, not a sentence.
        val expr = lower
            .removePrefix("calculate").removePrefix("hisab").removePrefix("hishab").removePrefix("gonona")
            .replace("×", "*").replace("x", "*").replace("÷", "/").replace("গুণ", "*").replace("ভাগ", "/")
            .replace("যোগ", "+").replace("বিয়োগ", "-").trim()
            .removePrefix("koto").removePrefix("=" ).trim()
        if (!Regex("^[0-9+\\-*/%^().\\s]+$").matches(expr)) return null
        if (!expr.any { it.isDigit() } || !expr.any { it in "+-*/%^" }) return null
        // Guard: a bare phone-number-like string is not maths.
        if (Regex("^\\d{6,}$").matches(expr.replace(" ", ""))) return null
        return try {
            val value = MathParser(expr).parse()
            "$expr = ${formatNumber(value)}"
        } catch (e: Exception) {
            null
        }
    }

    private fun formatNumber(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "—"
        val rounded = Math.round(v * 10000.0) / 10000.0
        return if (rounded == kotlin.math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
    }

    /** Tiny recursive-descent parser: + - * / % ^, brackets, unary minus. */
    private class MathParser(private val s: String) {
        private var pos = 0
        fun parse(): Double {
            val v = parseAddSub()
            skipWs()
            if (pos < s.length) throw IllegalArgumentException("Unexpected '${s[pos]}'")
            return v
        }
        private fun skipWs() { while (pos < s.length && s[pos].isWhitespace()) pos++ }
        private fun parseAddSub(): Double {
            var v = parseMulDiv()
            while (true) {
                skipWs()
                when {
                    pos < s.length && s[pos] == '+' -> { pos++; v += parseMulDiv() }
                    pos < s.length && s[pos] == '-' -> { pos++; v -= parseMulDiv() }
                    else -> return v
                }
            }
        }
        private fun parseMulDiv(): Double {
            var v = parsePower()
            while (true) {
                skipWs()
                when {
                    pos < s.length && s[pos] == '*' -> { pos++; v *= parsePower() }
                    pos < s.length && s[pos] == '/' -> { pos++; v /= parsePower() }
                    pos < s.length && s[pos] == '%' -> { pos++; v %= parsePower() }
                    else -> return v
                }
            }
        }
        private fun parsePower(): Double {
            val base = parseUnary()
            skipWs()
            return if (pos < s.length && s[pos] == '^') { pos++; base.pow(parsePower()) } else base
        }
        private fun parseUnary(): Double {
            skipWs()
            if (pos < s.length && s[pos] == '-') { pos++; return -parseUnary() }
            if (pos < s.length && s[pos] == '+') { pos++; return parseUnary() }
            return parsePrimary()
        }
        private fun parsePrimary(): Double {
            skipWs()
            if (pos < s.length && s[pos] == '(') {
                pos++; val v = parseAddSub(); skipWs()
                if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("Missing ')'")
                pos++; return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Expected number at $pos")
            return s.substring(start, pos).toDouble()
        }
    }
}
