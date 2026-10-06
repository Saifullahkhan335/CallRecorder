package com.example.callrecorder.detect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log
import com.example.callrecorder.app
import com.example.callrecorder.data.SourceType

/**
 * Cellular calls: PHONE_STATE OFFHOOK -> call started (label "Phone"), IDLE -> call ended.
 * VoIP apps never fire this broadcast; see [CallNotificationListener] for those.
 */
class PhoneStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return

        // Only present on Android 9- or when READ_CALL_LOG is granted; store what we get.
        @Suppress("DEPRECATION")
        intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            ?.takeIf { it.isNotBlank() }
            ?.let { CallTracker.lastPhoneNumber = it }

        Log.i(TAG, "Phone state: $state")
        when (state) {
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                // Android 10+ delivers this broadcast twice; the service ignores the duplicate
                // (and uses it to fill in the number if the second copy carries one).
                CallTracker.phoneCallActive.value = true
                if (context.app.prefs.autoRecord.value) {
                    CallEvents.callStarted(context, DetectedCall.phone(CallTracker.lastPhoneNumber))
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                val wasActive = CallTracker.phoneCallActive.value
                CallTracker.phoneCallActive.value = false
                CallTracker.lastPhoneNumber = null
                if (wasActive) CallEvents.callEnded(context, SourceType.PHONE, null)
            }
        }
    }

    private companion object {
        const val TAG = "PhoneStateReceiver"
    }
}
