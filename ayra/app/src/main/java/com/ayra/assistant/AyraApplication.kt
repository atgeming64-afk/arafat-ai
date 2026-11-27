package com.ayra.assistant
import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.initialize
class AyraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // App Check: Debug provider in debug builds ONLY, Play Integrity in release.
        // Never ship a debug token as production config (see SETUP.md).
        runCatching {
            Firebase.initialize(context = this)
            val factory = if (BuildConfig.DEBUG) DebugAppCheckProviderFactory.getInstance() else PlayIntegrityAppCheckProviderFactory.getInstance()
            Firebase.appCheck.installAppCheckProviderFactory(factory)
        }
    }
}
