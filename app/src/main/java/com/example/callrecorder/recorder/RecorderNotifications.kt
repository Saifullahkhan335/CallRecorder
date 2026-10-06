package com.example.callrecorder.recorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.callrecorder.MainActivity
import com.example.callrecorder.R
import com.example.callrecorder.detect.DetectedCall

object RecorderNotifications {
    private const val CHANNEL_RECORDING = "recording"
    private const val CHANNEL_ALERTS = "call_alerts"
    private const val CHANNEL_STANDBY = "standby"
    const val ID_RECORDING = 42
    private const val ID_TAP_TO_RECORD = 43
    private const val ID_SILENCE = 44
    private const val ID_REARM = 45

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RECORDING, "Recording in progress", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STANDBY, "Ready to record", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Keeps auto-record ready between calls. Android requires this notification."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Call alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shown when Android blocks automatic recording and a tap is needed."
            }
        )
    }

    fun recording(context: Context, status: RecorderStatus) =
        NotificationCompat.Builder(context, CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("Recording · ${status.call?.label ?: "call"}")
            .setContentText(
                when (status.capture) {
                    null -> "Starting…"
                    CaptureSource.MIC, CaptureSource.VOICE_COMMUNICATION ->
                        "${status.capture.title} — use speakerphone for both sides"
                    else -> status.capture.title
                }
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(status.startedAt > 0)
            .setWhen(if (status.startedAt > 0) status.startedAt else System.currentTimeMillis())
            .setContentIntent(openApp(context))
            .addAction(0, "Stop", stopPendingIntent(context))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** Shown while the service idles between calls, holding mic access for auto-record. */
    fun standby(context: Context) =
        NotificationCompat.Builder(context, CHANNEL_STANDBY)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("Auto-record is on")
            .setContentText("Calls will be recorded automatically")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openApp(context))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** After a reboot Android won't grant mic access until the app is opened once. */
    fun showRearm(context: Context) = notify(
        context, ID_REARM,
        NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("Tap to turn on auto-record")
            .setContentText("Android needs you to open Call Recorder once after a restart.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
    )

    fun cancelRearm(context: Context) = NotificationManagerCompat.from(context).cancel(ID_REARM)

    /** Fallback when Android refused to start recording from the background. */
    fun showTapToRecord(context: Context, call: DetectedCall) = notify(
        context, ID_TAP_TO_RECORD,
        NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("${call.label} call detected")
            .setContentText("Android blocked automatic recording. Tap to record this call.")
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(startPendingIntent(context, call, ID_TAP_TO_RECORD))
            .build()
    )

    fun cancelTapToRecord(context: Context) = NotificationManagerCompat.from(context).cancel(ID_TAP_TO_RECORD)

    /** Every audio source returned pure silence — typically Android muting background capture. */
    fun showSilenceWarning(context: Context, call: DetectedCall) = notify(
        context, ID_SILENCE,
        NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("Recording may be silent")
            .setContentText("Android appears to be muting the mic. Tap to restart recording.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Android appears to be muting the microphone for background apps. " +
                        "Tap to restart the recording (a tap lets Android grant mic access), " +
                        "and keep the call on speakerphone."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(startPendingIntent(context, call, ID_SILENCE))
            .build()
    )

    fun cancelSilenceWarning(context: Context) = NotificationManagerCompat.from(context).cancel(ID_SILENCE)

    private fun notify(context: Context, id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted — nothing else we can do from the background.
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun stopPendingIntent(context: Context): PendingIntent = PendingIntent.getService(
        context, 1, CallRecorderService.manualStopIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Starting a foreground service from a notification tap is exempt from background limits. */
    private fun startPendingIntent(context: Context, call: DetectedCall, requestCode: Int): PendingIntent {
        val intent = CallRecorderService.startIntent(context, call, auto = false, restart = true)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if (Build.VERSION.SDK_INT >= 26) {
            PendingIntent.getForegroundService(context, requestCode, intent, flags)
        } else {
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }
}
