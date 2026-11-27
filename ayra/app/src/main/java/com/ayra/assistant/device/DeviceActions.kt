package com.ayra.assistant.device

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class RiskLevel { LOW, MEDIUM, HIGH }

data class DeviceActionDef(val id: String, val risk: RiskLevel, val permissionText: String, val effectText: String)

/**
 * Arafat AI v3 — Device action policy + executor. Allowlist ONLY.
 *
 * v3 CHANGE: calls, WhatsApp messages and SMS are now ALLOWED — but ONLY
 * after the user taps Confirm in the dialog, and only to a contact/app the
 * user named. They work OFFLINE (plain Android Intents, no internet needed
 * for the action itself — WhatsApp still needs internet to deliver, of course).
 *
 * HONEST LIMITS (also shown in the UI):
 * - WhatsApp: Arafat AI opens the chat with the message PRE-FILLED. The user taps
 *   Send inside WhatsApp. Android + WhatsApp do NOT allow silent auto-send
 *   from a third-party app, and Arafat AI never claims it sent a message it did not.
 * - SMS: opens the messaging app with the text pre-filled (ACTION_SENDTO);
 *   the user taps Send. (SEND_SMS permission is requested only so the app can
 *   offer this flow; no SMS is sent silently.)
 * - Calls: ACTION_CALL places the call directly after confirmation.
 *   Contact lookup needs READ_CONTACTS; without it, only a typed phone number works.
 * - Forbidden, always: delete files, money transfer, purchases, password or
 *   security changes, granting permissions, sharing private data, shell commands.
 */
object DeviceActionPolicy {
    val FORBIDDEN = setOf(
        "delete_file", "transfer_money", "purchase", "change_password",
        "change_security", "grant_permission", "share_private_data", "shell", "run_code",
    )

    fun classify(actionId: String): RiskLevel = when (actionId) {
        "open_app", "open_settings", "set_flashlight", "adjust_media_volume", "create_note" -> RiskLevel.LOW
        "create_reminder", "open_contact" -> RiskLevel.MEDIUM
        "place_call", "send_whatsapp", "send_sms" -> RiskLevel.HIGH // confirm dialog is mandatory
        else -> RiskLevel.HIGH // unknown = high = must not auto-run; UI refuses unknown actions
    }

    fun isAllowed(actionId: String) = actionId in setOf(
        "open_app", "open_settings", "set_flashlight", "adjust_media_volume",
        "create_note", "create_reminder", "place_call", "send_whatsapp", "send_sms", "open_contact",
    )

    fun permissionText(actionId: String) = when (actionId) {
        "open_app", "open_settings" -> "No special permission. Opens an app/settings screen you can close."
        "set_flashlight" -> "Camera / flashlight access."
        "adjust_media_volume" -> "Audio settings (media volume only)."
        "create_note", "create_reminder" -> "Stores a note/reminder on this device."
        "place_call" -> "CALL_PHONE permission. Places a real phone call after you confirm."
        "send_whatsapp" -> "Opens WhatsApp with your message pre-filled. YOU tap Send in WhatsApp — Arafat AI cannot send it silently."
        "send_sms" -> "Opens your SMS app with the message pre-filled. YOU tap Send — nothing is sent silently."
        "open_contact" -> "READ_CONTACTS permission. Opens the contact card."
        else -> "Unknown action."
    }
}

object DeviceActionExecutor {
    /** Well-known packages first; anything else is found via PackageManager label lookup. */
    private val knownPackages = mapOf(
        "whatsapp" to "com.whatsapp",
        "whatsapp business" to "com.whatsapp.w4b",
        "facebook" to "com.facebook.katana",
        "messenger" to "com.facebook.orca",
        "instagram" to "com.instagram.android",
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "camera" to "com.google.android.GoogleCamera",
        "gallery" to "com.google.android.apps.photos",
        "photos" to "com.google.android.apps.photos",
        "contacts" to "com.google.android.contacts",
        "phone" to "com.google.android.dialer",
        "clock" to "com.google.android.deskclock",
        "calendar" to "com.google.android.calendar",
        "drive" to "com.google.android.apps.docs",
        "spotify" to "com.spotify.music",
        "tiktok" to "com.zhiliaoapp.musically",
    )

    fun execute(context: Context, actionId: String, args: Map<String, String>): Result<String> {
        if (!DeviceActionPolicy.isAllowed(actionId)) {
            return Result.failure(IllegalArgumentException("Action '$actionId' is not on Arafat AI's allowlist and was refused."))
        }
        return runCatching {
            when (actionId) {
                "open_app" -> openApp(context, args["app"].orEmpty())
                "open_settings" -> {
                    val action = when (args["screen"]?.lowercase()) {
                        "wifi" -> Settings.ACTION_WIFI_SETTINGS
                        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                        "display" -> Settings.ACTION_DISPLAY_SETTINGS
                        "sound" -> Settings.ACTION_SOUND_SETTINGS
                        "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                        "apps" -> Settings.ACTION_APPLICATION_SETTINGS
                        else -> Settings.ACTION_SETTINGS
                    }
                    context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Settings screen opened."
                }
                "set_flashlight" -> {
                    val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                    val camId = cm.cameraIdList.firstOrNull() ?: throw IllegalStateException("No camera with flashlight found.")
                    cm.setTorchMode(camId, args["on"] == "true")
                    "Flashlight ${if (args["on"] == "true") "turned on" else "turned off"}."
                }
                "adjust_media_volume" -> {
                    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val dir = if (args["direction"] == "down") AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
                    "Media volume adjusted."
                }
                "place_call" -> placeCall(context, args)
                "send_whatsapp" -> sendWhatsApp(context, args)
                "send_sms" -> sendSms(context, args)
                "open_contact" -> openContact(context, args["name"].orEmpty())
                else -> "This action is handled by Arafat AI's Notes/Reminders screen after confirmation."
            }
        }
    }

    // ---- open app (dynamic PackageManager lookup, works offline) ----

    fun openApp(context: Context, rawName: String): String {
        val key = rawName.lowercase().trim()
        if (key.isEmpty()) throw IllegalArgumentException("কোন অ্যাপ খুলবো বলো।")
        if (key == "settings") {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Settings opened."
        }
        val pkg = knownPackages[key] ?: findPackageByLabel(context, key)
            ?: throw IllegalArgumentException("অ্যাপ '$rawName' ফোনে পাওয়া যায়নি। নামটা ঠিক করে আবার বলো।")
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: throw IllegalStateException("অ্যাপ '$rawName' খোলা যাচ্ছে না।")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return "Opened $rawName."
    }

    private fun findPackageByLabel(context: Context, query: String): String? {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        // Exact label match first, then "starts with", then "contains".
        val labelled = apps.mapNotNull { app ->
            val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrNull() ?: return@mapNotNull null
            label to app.packageName
        }
        return labelled.firstOrNull { it.first.equals(query, ignoreCase = true) }?.second
            ?: labelled.firstOrNull { it.first.lowercase().startsWith(query) }?.second
            ?: labelled.firstOrNull { it.first.lowercase().contains(query) }?.second
    }

    // ---- calls / WhatsApp / SMS (confirm dialog already shown by the UI) ----

    private fun placeCall(context: Context, args: Map<String, String>): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            throw IllegalStateException("কল করার permission দেওয়া হয়নি — Settings > Permissions থেকে CALL_PHONE allow করো।")
        }
        val number = resolveNumber(context, args) ?: throw IllegalArgumentException("কাকে কল করবো — নাম বা নম্বর পেলাম না।")
        context.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Calling $number…"
    }

    private fun sendWhatsApp(context: Context, args: Map<String, String>): String {
        val message = args["message"].orEmpty()
        val number = resolveNumber(context, args)
        if (number != null) {
            // wa.me opens the exact chat with pre-filled text. User taps Send in WhatsApp.
            val uri = Uri.parse("https://wa.me/$number?text=" + Uri.encode(message))
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "WhatsApp খুলে দিলাম — মেসেজ লেখা আছে, তুমি Send চাপো।"
        }
        // No number found: open WhatsApp with the text pre-filled via share intent.
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            throw IllegalStateException("WhatsApp ফোনে ইনস্টল করা নেই।")
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return "WhatsApp খুলে দিলাম — মেসেজ লেখা আছে, যাকে পাঠাতে চাও তাকে বেছে Send চাপো।"
    }

    private fun sendSms(context: Context, args: Map<String, String>): String {
        val message = args["message"].orEmpty()
        val number = resolveNumber(context, args) ?: ""
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            putExtra("sms_body", message)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return "SMS অ্যাপ খুলে দিলাম — মেসেজ লেখা আছে, তুমি Send চাপো।"
    }

    private fun openContact(context: Context, name: String): String {
        val uri = lookupContactUri(context, name)
            ?: throw IllegalArgumentException("Contact '$name' পাওয়া যায়নি।")
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Contact খুলে দিলাম: $name।"
    }

    /** Resolve a contact name (or raw number) to a phone number. Returns null if not found. */
    fun resolveNumber(context: Context, args: Map<String, String>): String? {
        val direct = args["number"]?.trim().orEmpty()
        if (direct.isNotEmpty()) return direct.replace(Regex("[^0-9+]"), "")
        val name = args["name"]?.trim().orEmpty()
        if (name.isEmpty()) return null
        if (name.replace(Regex("[^0-9]"), "").length >= 7) return name.replace(Regex("[^0-9+]"), "")
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null // no permission -> cannot look up by name; UI explains this
        }
        return lookupPhoneByName(context, name)
    }

    fun lookupPhoneByName(context: Context, name: String): String? {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val cursor = context.contentResolver.query(uri, projection, selection, arrayOf("%$name%"), null) ?: return null
        cursor.use {
            if (it.moveToFirst()) {
                return it.getString(0)?.replace(Regex("[^0-9+]"), "")
            }
        }
        return null
    }

    fun lookupContactUri(context: Context, name: String): Uri? {
        val uri = ContactsContract.Contacts.CONTENT_URI
        val projection = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME)
        val cursor = context.contentResolver.query(
            uri, projection,
            "${ContactsContract.Contacts.DISPLAY_NAME} LIKE ?",
            arrayOf("%$name%"), null,
        ) ?: return null
        cursor.use {
            if (it.moveToFirst()) {
                val id = it.getLong(0)
                return Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id.toString())
            }
        }
        return null
    }
}
