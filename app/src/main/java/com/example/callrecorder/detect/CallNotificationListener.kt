package com.example.callrecorder.detect

import android.app.Notification
import android.app.Person
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.os.BundleCompat
import com.example.callrecorder.app
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * VoIP call detection. WhatsApp, Meet, Telegram, Signal… never fire PHONE_STATE, but they
 * all post an ongoing-call notification. When one appears we wait for the audio mode to
 * switch to MODE_IN_COMMUNICATION (i.e. the call actually connected, not just ringing),
 * then report "call started" with a label derived from the posting package.
 *
 * Requires the user to grant Notification access in system settings.
 */
class CallNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Key of the call notification we are following, and what it resolved to. */
    private var trackedKey: String? = null
    private var trackedCall: DetectedCall? = null
    private var watchJob: Job? = null

    override fun onListenerConnected() {
        activeCallNotifications().firstOrNull()?.let(::onCallNotification)
    }

    override fun onListenerDisconnected() = endCall()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (isCallNotification(sbn)) onCallNotification(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key != trackedKey) return
        // Apps often swap an "incoming call" notification for an "ongoing call" one.
        val replacement = activeCallNotifications()
            .firstOrNull { it.key != sbn.key && it.packageName == sbn.packageName }
        if (replacement != null) trackedKey = replacement.key else endCall()
    }

    override fun onDestroy() {
        endCall()
        scope.cancel()
        super.onDestroy()
    }

    private fun onCallNotification(sbn: StatusBarNotification) {
        val current = trackedCall
        if (current != null) {
            // Same app, newer notification: keep the richer contact info if we lacked it.
            if (sbn.packageName == current.packageName && current.contactOrNumber == null) {
                trackedCall = current.copy(contactOrNumber = contactFrom(sbn))
            }
            return
        }
        trackedKey = sbn.key
        trackedCall = VoipApps.classify(this, sbn.packageName, contactFrom(sbn))
        Log.i(TAG, "Call notification from ${sbn.packageName}; waiting for call audio")
        watchJob = scope.launch { watch() }
    }

    private suspend fun watch() {
        // Ringing notifications use CATEGORY_CALL too; only a connected call switches the mode.
        while (!CallTracker.isCommunicationMode(CallTracker.audioMode(this))) delay(POLL_MS)

        val call = trackedCall ?: return
        Log.i(TAG, "VoIP call confirmed: ${call.label}")
        CallTracker.voipCall.value = call
        if (app.prefs.autoRecord.value) CallEvents.callStarted(this, call)

        // Safety net for apps that leave the notification up after hanging up.
        var quietSeconds = 0
        while (true) {
            delay(1_000)
            quietSeconds = if (CallTracker.isCommunicationMode(CallTracker.audioMode(this))) 0 else quietSeconds + 1
            if (quietSeconds >= END_AFTER_QUIET_SECONDS) {
                endCall()
                return
            }
        }
    }

    private fun endCall() {
        watchJob?.cancel()
        watchJob = null
        trackedKey = null
        trackedCall = null
        val confirmed = CallTracker.voipCall.value ?: return
        CallTracker.voipCall.value = null
        Log.i(TAG, "VoIP call ended: ${confirmed.label}")
        CallEvents.callEnded(this, confirmed.type, confirmed.packageName)
    }

    private fun activeCallNotifications(): List<StatusBarNotification> =
        runCatching { activeNotifications?.filter(::isCallNotification) }.getOrNull().orEmpty()

    private fun isCallNotification(sbn: StatusBarNotification): Boolean {
        val pkg = sbn.packageName
        if (pkg == packageName || VoipApps.isDialer(this, pkg)) return false
        val n = sbn.notification ?: return false
        val ongoing = n.flags and Notification.FLAG_ONGOING_EVENT != 0
        val callCategory = n.category == Notification.CATEGORY_CALL
        val callStyle = Build.VERSION.SDK_INT >= 31 &&
            n.extras?.getString(Notification.EXTRA_TEMPLATE) == "android.app.Notification\$CallStyle"
        if (callCategory || callStyle) return ongoing || VoipApps.isKnown(pkg)
        // Known VoIP apps that don't set a category: "ongoing + mentions a call".
        return VoipApps.isKnown(pkg) && ongoing && notificationText(n).contains("call", ignoreCase = true)
    }

    private fun notificationText(n: Notification): String = listOfNotNull(
        n.extras?.getCharSequence(Notification.EXTRA_TITLE),
        n.extras?.getCharSequence(Notification.EXTRA_TEXT),
    ).joinToString(" ")

    /** Caller name if the notification exposes one, skipping generic "Ongoing voice call" text. */
    private fun contactFrom(sbn: StatusBarNotification): String? {
        val extras = sbn.notification?.extras ?: return null
        if (Build.VERSION.SDK_INT >= 31) {
            BundleCompat.getParcelable(extras, Notification.EXTRA_CALL_PERSON, Person::class.java)
                ?.name?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT)
            .mapNotNull { extras.getCharSequence(it)?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() && !it.contains("call", ignoreCase = true) }
    }

    private companion object {
        const val TAG = "CallNotifListener"
        const val POLL_MS = 500L
        const val END_AFTER_QUIET_SECONDS = 10
    }
}
