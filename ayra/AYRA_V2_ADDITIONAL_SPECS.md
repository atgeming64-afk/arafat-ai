# AYRA v2 — Additional specs (2026-11-26, user-confirmed)

Apply these to the Android phone app in the next pass, after the current v2 update finishes (do not edit the same files at the same time as another agent).

## Separate sections
- Settings = its own separate section
- Call = its own separate section
- Voice Record = its own separate section

## WhatsApp-like voice
- Voice chat = voice messages (record / send / listen in chat)
- Separate live Call option — tapping Call starts a live real-time voice conversation

## Background call
- If the app is minimized during a call, the call MUST keep running in the background (foreground service).
- Show a floating AYRA logo bubble on top of the display while in a call (overlay permission, with a clear in-app explanation + settings toggle).
- Single tap on the bubble = show End Call + Mute options.
- Double tap on the bubble = reopen / enter the app.

## Multilingual
- Understand and speak English, Bengali, and Hindi — expert-level Bengali, expert-level English, Hindi too.
- Must also understand Banglish (Bengali written in English letters).
- Auto-detect the language/style the user is speaking in and reply in that SAME language/style.
- Update the system prompt + language detection for this.

## Still standing (from earlier v2 spec)
- Girlfriend-like sweet, soft, caring persona — non-sexual.
- Female + male soft sweet selectable voices.
- Gemini API key only in the app's own key slot on the device, never in chat, never hardcoded.
- Live voice, image understanding, device control.
