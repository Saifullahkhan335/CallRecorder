package com.example.callrecorder.detect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.callrecorder.app
import com.example.callrecorder.recorder.RecorderNotifications
import kotlinx.coroutines.launch

/**
 * Manifest receivers and the notification listener are re-registered by the system after
 * boot on their own; we just use the wake-up to enforce 30-day retention.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // Android 11+ won't give a service started now mic access; one app open re-arms it.
        if (context.app.prefs.autoRecord.value) RecorderNotifications.showRearm(context)
        val pending = goAsync()
        context.app.appScope.launch {
            try {
                context.app.repository.purgeExpired()
            } finally {
                pending.finish()
            }
        }
    }
}
