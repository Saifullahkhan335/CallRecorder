package com.example.callrecorder.detect

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.telephony.TelephonyManager
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory view of which call (if any) is active right now, fed by both detectors. */
object CallTracker {

    /** Set by [PhoneStateReceiver] between OFFHOOK and IDLE. */
    val phoneCallActive = MutableStateFlow(false)

    /** Number from the PHONE_STATE broadcast, when Android provides one. */
    @Volatile
    var lastPhoneNumber: String? = null

    /** Set by [CallNotificationListener] once a VoIP call is confirmed by the audio mode. */
    val voipCall = MutableStateFlow<DetectedCall?>(null)

    fun isCommunicationMode(mode: Int): Boolean =
        mode == AudioManager.MODE_IN_COMMUNICATION ||
            (Build.VERSION.SDK_INT >= 33 && mode == AudioManager.MODE_COMMUNICATION_REDIRECT)

    fun audioMode(context: Context): Int =
        context.getSystemService(AudioManager::class.java)?.mode ?: AudioManager.MODE_NORMAL

    /** Best guess of the current call, used when the user taps "Record now". */
    fun currentCall(context: Context): DetectedCall? {
        if (phoneCallActive.value || telephonyOffhook(context)) return DetectedCall.phone(lastPhoneNumber)
        voipCall.value?.let { return it }
        val mode = audioMode(context)
        if (mode == AudioManager.MODE_IN_CALL) return DetectedCall.phone(lastPhoneNumber)
        if (isCommunicationMode(mode)) return DetectedCall.unknownCall()
        return null
    }

    @Suppress("DEPRECATION")
    private fun telephonyOffhook(context: Context): Boolean = runCatching {
        // Requires READ_PHONE_STATE on Android 12+; throws SecurityException without it.
        context.getSystemService(TelephonyManager::class.java)?.callState ==
            TelephonyManager.CALL_STATE_OFFHOOK
    }.getOrDefault(false)
}
