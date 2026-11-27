package com.ayra.assistant.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.ayra.assistant.MainActivity
import com.ayra.assistant.R

/**
 * Arafat AI v3 — floating bubble while a Live call runs in the background
 * (same behaviour as the PC v2.1 floating logo bubble, adapted to Android).
 *
 * - Single tap: mute / unmute the microphone.
 * - Double tap: reopen the Arafat AI app.
 * - Long press: end the call (stops [LiveCallService] and this bubble).
 * - Drag: move the bubble anywhere on screen.
 *
 * Requires the "Display over other apps" permission — the Live screen asks
 * for it and explains why before starting the bubble. The bubble only exists
 * while a Live call is active; it is removed when the call ends.
 */
class FloatingBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var muted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val image = ImageView(this).apply {
            setImageResource(R.drawable.avatar_arafat_ai)
            contentDescription = "Arafat AI Live call bubble"
        }
        val sizePx = (64 * resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            sizePx, sizePx,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 16; y = 200
        }
        val gesture = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                toggleMute()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                reopenApp()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                endCall()
            }
        })
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        image.setOnTouchListener { _, event ->
            gesture.onTouchEvent(event)
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX - (event.rawX - downX).toInt()
                    params.y = startY + (event.rawY - downY).toInt()
                    windowManager?.updateViewLayout(bubbleView, params)
                    true
                }
                else -> false
            }
        }
        bubbleView = image
        windowManager?.addView(image, params)
    }

    private fun toggleMute() {
        muted = !muted
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        am.isMicrophoneMute = muted
        bubbleView?.alpha = if (muted) 0.45f else 1f
    }

    private fun reopenApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun endCall() {
        LiveCallService.stop(this)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        bubbleView?.let { runCatching { windowManager?.removeView(it) } }
        bubbleView = null
    }

    companion object {
        fun start(context: Context) {
            context.startService(Intent(context, FloatingBubbleService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }

        fun canDrawOverlays(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
    }
}
