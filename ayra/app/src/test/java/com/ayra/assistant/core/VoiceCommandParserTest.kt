package com.ayra.assistant.core

import org.junit.Assert.*
import org.junit.Test

/** Arafat AI v3 — voice command parser tests (pure JVM, no Android). */
class VoiceCommandParserTest {

    @Test fun openWhatsApp() {
        assertEquals(VoiceCommand.OpenApp("whatsapp"), VoiceCommandParser.parse("WhatsApp kholo"))
        assertEquals(VoiceCommand.OpenApp("whatsapp"), VoiceCommandParser.parse("WhatsApp open koro"))
    }

    @Test fun openAppByName() {
        assertEquals(VoiceCommand.OpenApp("youtube"), VoiceCommandParser.parse("YouTube kholo"))
        assertEquals(VoiceCommand.OpenApp("chrome"), VoiceCommandParser.parse("open Chrome"))
        assertEquals(VoiceCommand.OpenApp("facebook"), VoiceCommandParser.parse("Facebook kholo"))
    }

    @Test fun callContactByName() {
        assertEquals(VoiceCommand.CallContact("Rahim"), VoiceCommandParser.parse("Rahim ke call koro"))
        assertEquals(VoiceCommand.CallContact("Rahim"), VoiceCommandParser.parse("call Rahim"))
    }

    @Test fun callNumberDirectly() {
        assertEquals(VoiceCommand.CallNumber("01712345678"), VoiceCommandParser.parse("call 01712345678"))
        assertEquals(VoiceCommand.CallNumber("01712345678"), VoiceCommandParser.parse("01712345678 ke call koro"))
    }

    @Test fun whatsAppMessage() {
        val cmd = VoiceCommandParser.parse("WhatsApp-e Rahim ke pathao: ami aschi")
        assertEquals(VoiceCommand.WhatsAppMessage("Rahim", "ami aschi"), cmd)
    }

    @Test fun whatsAppMessageBanglish() {
        val cmd = VoiceCommandParser.parse("WhatsApp e Karima ke message pathao hello, kemon acho?")
        assertEquals(VoiceCommand.WhatsAppMessage("Karima", "hello, kemon acho?"), cmd)
    }

    @Test fun smsMessage() {
        val cmd = VoiceCommandParser.parse("Rahim ke SMS pathao: ami aschi")
        assertEquals(VoiceCommand.SendSms("Rahim", "ami aschi"), cmd)
    }

    @Test fun flashlight() {
        assertEquals(VoiceCommand.Flashlight(true), VoiceCommandParser.parse("flashlight on koro"))
        assertEquals(VoiceCommand.Flashlight(false), VoiceCommandParser.parse("flashlight off koro"))
    }

    @Test fun wifiSettings() {
        assertEquals(VoiceCommand.OpenSettings("wifi"), VoiceCommandParser.parse("wifi settings kholo"))
    }

    @Test fun normalChatIsUnknown() {
        assertEquals(VoiceCommand.Unknown, VoiceCommandParser.parse("kemon acho?"))
        assertEquals(VoiceCommand.Unknown, VoiceCommandParser.parse("amar jonno ekta study plan banao"))
        assertEquals(VoiceCommand.Unknown, VoiceCommandParser.parse("2+3 koto?"))
    }
}
