package com.ayra.assistant.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared Gemini function-declaration list (REST shape) used by both
 * [DirectGeminiService] (text chat) and [DirectLiveService] (Live voice).
 * The model may only call these — and the app NEVER executes one without the
 * user tapping Confirm in the dialog first.
 */
object GeminiTools {
    fun functionDeclarationsJson(): JSONArray {
        fun decl(name: String, desc: String, vararg props: Pair<String, String>): JSONObject {
            val properties = JSONObject()
            for ((k, v) in props) properties.put(k, JSONObject().put("type", "STRING").put("description", v))
            return JSONObject().put("name", name).put("description", desc)
                .put("parameters", JSONObject().put("type", "OBJECT").put("properties", properties))
        }
        return JSONArray()
            .put(decl("open_app", "Open an installed app the user named.", "app" to "App name, e.g. whatsapp, youtube, chrome, camera"))
            .put(decl("open_settings", "Open an Android settings screen.", "screen" to "wifi, bluetooth, display, sound, battery, apps"))
            .put(decl("set_flashlight", "Turn the phone flashlight on or off.", "on" to "true or false"))
            .put(decl("adjust_media_volume", "Raise or lower media volume.", "direction" to "up or down"))
            .put(decl("create_note", "Create a short note.", "title" to "Note title", "body" to "Note body"))
            .put(decl("create_reminder", "Create a reminder. Date/time must already be confirmed with the user; never guess.", "title" to "Reminder title", "time_text" to "Human-readable time, e.g. 2026-11-27 19:00 Asia/Dhaka"))
    }
}
