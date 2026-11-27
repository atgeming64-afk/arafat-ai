package com.ayra.assistant.core

/**
 * Arafat AI v3 VOICE COMMAND PARSER — Bengali / Banglish / English.
 *
 * Turns a spoken or typed command into a [VoiceCommand] that the UI shows in a
 * one-tap Confirm dialog before ANYTHING runs (see DeviceActionPolicy).
 * This parser is pure Kotlin (no Android classes) so it is unit-testable.
 *
 * HONEST LIMIT: WhatsApp / SMS open the chat with the text PRE-FILLED — the
 * user taps Send in WhatsApp itself. Android + WhatsApp do NOT allow silent
 * auto-send from a third-party app, and Arafat AI never claims otherwise.
 */
sealed interface VoiceCommand {
    data object Unknown : VoiceCommand
    data class OpenApp(val appName: String) : VoiceCommand
    data class CallContact(val name: String) : VoiceCommand
    data class CallNumber(val number: String) : VoiceCommand
    data class WhatsAppMessage(val target: String, val message: String) : VoiceCommand
    data class SendSms(val target: String, val message: String) : VoiceCommand
    data class OpenSettings(val screen: String) : VoiceCommand
    data class Flashlight(val on: Boolean) : VoiceCommand
    data class OpenContact(val name: String) : VoiceCommand
}

object VoiceCommandParser {
    private val bnDigits = mapOf('০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4', '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9')

    fun normalise(input: String): String {
        val sb = StringBuilder()
        for (c in input) sb.append(bnDigits[c] ?: c)
        return sb.toString().trim()
    }

    fun parse(raw: String): VoiceCommand {
        val text = normalise(raw)
        val lower = text.lowercase()
        if (text.isBlank()) return VoiceCommand.Unknown

        // --- Flashlight ---
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("ফ্ল্যাশলাইট") || lower.contains("টর্চ")) {
            val on = !(lower.contains("off") || lower.contains("bondho") || lower.contains("বন্ধ"))
            return VoiceCommand.Flashlight(on)
        }
        // --- Settings screens ---
        if (lower.contains("settings") || lower.contains("সেটিংস")) {
            val screen = when {
                lower.contains("wifi") || lower.contains("ওয়াইফাই") -> "wifi"
                lower.contains("bluetooth") || lower.contains("ব্লুটুথ") -> "bluetooth"
                lower.contains("display") -> "display"
                lower.contains("sound") || lower.contains("সাউন্ড") -> "sound"
                lower.contains("battery") -> "battery"
                else -> "settings"
            }
            return VoiceCommand.OpenSettings(screen)
        }
        // --- WhatsApp message: "WhatsApp-e Rahim-ke pathao: ami aschi" / "WhatsApp-e Rahim ke message pathao hello" ---
        Regex("(?i)whatsapp(?:-e| e|\\s+এ)?\\s+(.+?)\\s*(?:ke|কে)?\\s*(?:message\\s+pathao|msg\\s+pathao|pathao|পাঠাও|send|message|msg|পাঠিয়ে\\s+দাও)\\s*[:\\-]?\\s*(.+)").find(text)?.let {
            val target = it.groupValues[1].trim().trimEnd(',', ':')
            val msg = it.groupValues[2].trim()
            if (target.isNotEmpty() && msg.isNotEmpty()) return VoiceCommand.WhatsAppMessage(target, msg)
        }
        // "WhatsApp kholo / WhatsApp open koro"
        if (lower.contains("whatsapp") && (lower.contains("kholo") || lower.contains("open") || lower.contains("খোলো") || lower.contains("খুলো"))) {
            return VoiceCommand.OpenApp("whatsapp")
        }
        // --- Call: "Rahim-ke call koro" / "call Rahim" / "Rahim ke call koro" ---
        Regex("(?i)^(?:call|কল)\\s+(?:koro|করো)?\\s*(.+)$").find(text)?.let {
            return targetToCall(it.groupValues[1].trim())
        }
        Regex("(?i)^(.+?)\\s*(?:ke|কে)\\s*(?:call|কল)\\s*(?:koro|করো)?\\s*$").find(text)?.let {
            return targetToCall(it.groupValues[1].trim())
        }
        Regex("(?i)^(.+?)\\s+(?:ke|কে)\\s+call\\s+koro\\s*$").find(text)?.let {
            return targetToCall(it.groupValues[1].trim())
        }
        // --- SMS: "Rahim-ke SMS pathao: hello" ---
        Regex("(?i)^(.+?)\\s*(?:ke|কে)?\\s*(?:sms|এসএমএস|message|মেসেজ)\\s*(?:pathao|পাঠাও|send|পাঠিয়ে\\s+দাও)\\s*[:\\-]?\\s*(.+)$").find(text)?.let {
            val target = it.groupValues[1].trim(); val msg = it.groupValues[2].trim()
            if (target.isNotEmpty() && msg.isNotEmpty() && !target.lowercase().contains("whatsapp")) {
                return VoiceCommand.SendSms(target, msg)
            }
        }
        // --- Open contact: "Rahim er contact kholo" ---
        Regex("(?i)^(.+?)\\s*(?:er|এর)?\\s*contact\\s*(?:kholo|খোলো|open)?\\s*$").find(text)?.let {
            val name = it.groupValues[1].trim()
            if (name.isNotEmpty() && name.length > 1) return VoiceCommand.OpenContact(name)
        }
        // --- Open app: "YouTube kholo" / "open Chrome" / "Facebook kholo" ---
        Regex("(?i)^(?:open|kholo|খোলো|খুলো)\\s+(.+?)\\s*$").find(text)?.let {
            val app = cleanAppName(it.groupValues[1].trim())
            if (app.isNotEmpty()) return VoiceCommand.OpenApp(app)
        }
        Regex("(?i)^(.+?)\\s+(?:kholo|খোলো|খুলো|open\\s+koro)\\s*$").find(text)?.let {
            val app = cleanAppName(it.groupValues[1].trim())
            if (app.isNotEmpty()) return VoiceCommand.OpenApp(app)
        }
        return VoiceCommand.Unknown
    }

    private fun targetToCall(target: String): VoiceCommand {
        val t = target.trim().trimEnd(',', ':')
        if (t.isEmpty()) return VoiceCommand.Unknown
        val digits = t.replace(Regex("[^0-9+]"), "")
        if (digits.length >= 7 && t.replace(Regex("[^0-9]"), "").length >= 7) return VoiceCommand.CallNumber(digits)
        return VoiceCommand.CallContact(t)
    }

    private fun cleanAppName(raw: String): String {
        return raw.lowercase()
            .removeSuffix("app").removeSuffix("অ্যাপ").removeSuffix("ta").removeSuffix("টা")
            .trim().trimEnd(',', '.')
    }
}
