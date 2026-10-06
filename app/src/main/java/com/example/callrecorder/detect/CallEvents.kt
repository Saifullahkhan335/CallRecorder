package com.example.callrecorder.detect

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.callrecorder.data.SourceType
import com.example.callrecorder.recorder.CallRecorderService
import com.example.callrecorder.recorder.RecorderNotifications
import com.example.callrecorder.recorder.RecorderState
import com.example.callrecorder.util.Permissions

/**
 * The single funnel both detectors use: "call started (source = X)" / "call ended".
 * Only auto-record events go through here; manual recording talks to the service directly.
 */
object CallEvents {
    private const val TAG = "CallEvents"

    fun callStarted(context: Context, call: DetectedCall) {
        if (!Permissions.hasMic(context)) {
            Log.w(TAG, "No RECORD_AUDIO permission; not recording ${call.label}")
            return
        }
        if (Build.VERSION.SDK_INT >= 30 && !CallRecorderService.armed) {
            // A start from the background would get a muted mic and record silence; a
            // notification tap is exempt, so ask for one instead.
            Log.w(TAG, "Recorder not armed; asking the user to tap to record ${call.label}")
            RecorderNotifications.showTapToRecord(context, call)
            return
        }
        try {
            CallRecorderService.startAuto(context, call)
        } catch (e: Exception) {
            // Android 12+ may refuse to start a foreground service from the background
            // (ForegroundServiceStartNotAllowedException). A notification tap is exempt.
            Log.w(TAG, "Background start refused: ${e.message}")
            RecorderNotifications.showTapToRecord(context, call)
        }
    }

    fun callEnded(context: Context, type: SourceType, packageName: String?) {
        RecorderNotifications.cancelTapToRecord(context)
        if (!RecorderState.state.value.isActive) return
        runCatching { CallRecorderService.stopForCall(context, type, packageName) }
            .onFailure { Log.w(TAG, "Could not deliver stop: ${it.message}") }
    }
}
