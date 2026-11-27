package com.ayra.assistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arafat AI v3: two selectable soft voices — Aira (Sulafat) and Ahir (Algieba),
 *  with safe migration of old stored ids. */
class VoicePresetsTest {
    @Test fun twoSelectableVoices() {
        assertEquals(2, VoicePresets.ALL.size)
        assertEquals("aira", VoicePresets.ALL[0].id)
        assertEquals("ahir", VoicePresets.ALL[1].id)
        assertEquals("Sulafat", VoicePresets.ALL[0].firebaseVoiceName)
        assertEquals("Algieba", VoicePresets.ALL[1].firebaseVoiceName)
    }

    @Test fun defaultIsAira() {
        assertEquals(VoicePresets.AIRA, VoicePresets.DEFAULT)
        assertEquals(VoicePresets.AIRA, VoicePresets.byId("aira"))
        assertEquals(VoicePresets.AHIR, VoicePresets.byId("ahir"))
    }

    @Test fun oldStoredIdsMigrate() {
        // v1/v1.1 stored "sulafat"; v2 stored "fenrir" — both keep working.
        assertEquals(VoicePresets.AIRA, VoicePresets.byId("sulafat"))
        assertEquals(VoicePresets.AHIR, VoicePresets.byId("fenrir"))
        assertEquals(VoicePresets.AHIR, VoicePresets.byId("algieba"))
    }

    @Test fun unknownStoredIdsMigrateToDefault() {
        // Old installs may hold Puck, Charon, Zephyr, Aoede, Kore, Leda, etc.
        for (old in listOf("puck", "charon", "zephyr", "aoede", "kore", "leda", "", "Puck")) {
            assertEquals("id '$old' should migrate to Aira", VoicePresets.AIRA, VoicePresets.byId(old))
        }
    }

    @Test fun signatureAliasIsDefault() {
        assertTrue(VoicePresets.isSignature("aira"))
        assertEquals(VoicePresets.SIGNATURE, VoicePresets.DEFAULT)
    }
}
