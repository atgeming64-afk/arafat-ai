package com.ayra.assistant
import com.ayra.assistant.core.LanguageDetector
import com.ayra.assistant.core.UserLanguage
import com.ayra.assistant.device.DeviceActionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
class LanguageDetectorTest {
    @Test fun bengaliScriptDetected() { assertEquals(UserLanguage.BENGALI, LanguageDetector.detect("আমি ভালো আছি")) }
    @Test fun englishDetected() { assertEquals(UserLanguage.ENGLISH, LanguageDetector.detect("Explain photosynthesis simply")) }
    @Test fun banglishDetected() { assertEquals(UserLanguage.BANGLISH, LanguageDetector.detect("ami kemon acho, ajke ki korbo?")) }
    @Test fun mixedDetected() { assertEquals(UserLanguage.MIXED, LanguageDetector.detect("আমি today bhalo achi")) }
    @Test fun forbiddenActionsRefused() { assertFalse(DeviceActionPolicy.isAllowed("send_sms")); assertFalse(DeviceActionPolicy.isAllowed("transfer_money")); assertFalse(DeviceActionPolicy.isAllowed("shell")) }
}
