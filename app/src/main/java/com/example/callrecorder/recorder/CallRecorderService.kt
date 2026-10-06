package com.example.callrecorder.recorder

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.callrecorder.app
import com.example.callrecorder.data.Recording
import com.example.callrecorder.data.SourceType
import com.example.callrecorder.detect.CallTracker
import com.example.callrecorder.detect.DetectedCall
import com.example.callrecorder.util.Permissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Foreground service (type microphone) that owns the MediaRecorder for the duration of a
 * call. It walks the [CaptureSource] chain and keeps the first source that both starts and
 * delivers non-silent audio. All state is touched on the main thread only.
 *
 * Android 11+ mutes the mic for a foreground service started from the background, so an
 * auto-record start from PHONE_STATE would capture only silence. Instead the UI "arms" the
 * service while the app is on screen; it then idles in the foreground ("standby") with
 * mic access already granted and records each call without being restarted.
 */
class CallRecorderService : Service() {

    private class Session(
        val file: File,
        val recorder: MediaRecorder,
        val capture: CaptureSource,
        var call: DetectedCall,
        val startedAt: Long,
        val startedElapsed: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: Session? = null
    private var startJob: Job? = null
    private var inForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> handleStop(intent)
            ACTION_STANDBY -> handleStandby()
            ACTION_DISARM -> handleDisarm()
            else -> stopIfIdle()
        }
        return START_NOT_STICKY
    }

    // ---- start ---------------------------------------------------------------------------

    private fun handleStart(intent: Intent) {
        val auto = intent.getBooleanExtra(EXTRA_AUTO, false)
        val call = DetectedCall.readFrom(intent) ?: CallTracker.currentCall(this) ?: DetectedCall.manual()

        val notification = RecorderNotifications.recording(this, RecorderStatus(isActive = true, call = call))
        if (!Permissions.hasMic(this) || !goForeground(notification)) {
            if (auto) RecorderNotifications.showTapToRecord(this, call)
            stopIfIdle()
            return
        }
        RecorderNotifications.cancelTapToRecord(this)
        RecorderNotifications.cancelSilenceWarning(this)
        // A user-initiated start (app or notification tap) has mic access: keep it for later calls.
        if (!auto && app.prefs.autoRecord.value) armed = true

        if (isBusy()) {
            if (intent.getBooleanExtra(EXTRA_RESTART, false)) {
                discardCurrent()
            } else {
                mergeCall(call)
                return
            }
        }

        publish(RecorderStatus(isActive = true, call = call))
        startJob = scope.launch { record(call, auto) }
    }

    private suspend fun record(call: DetectedCall, auto: Boolean) {
        if (app.prefs.beep.value) beep()
        val chain = CaptureSource.chain(app.prefs.preferredSource.value)

        var currentCall = call
        for ((index, capture) in chain.withIndex()) {
            val s = tryStart(capture, currentCall) ?: continue
            session = s
            publish(statusOf(s))

            if (hasSignal(s.recorder)) {
                Log.i(TAG, "Recording ${s.call.label} via $capture")
                return
            }
            if (index < chain.lastIndex) {
                // e.g. VOICE_CALL "starts" on Android 10+ but only yields zeros.
                Log.w(TAG, "$capture started but captured only silence; trying next source")
                currentCall = s.call // keep any label refinement made while probing
                discard(s)
                session = null
                continue
            }
            Log.w(TAG, "All sources silent; keeping $capture and warning the user")
            publish(statusOf(s).copy(silenceSuspected = true))
            if (auto) RecorderNotifications.showSilenceWarning(this, s.call)
            return
        }

        Log.e(TAG, "No audio source could be started")
        if (auto) RecorderNotifications.showTapToRecord(this, call)
        RecorderState.reset()
        goIdle() // not stopIfIdle(): this coroutine itself still counts as busy
    }

    private fun tryStart(capture: CaptureSource, call: DetectedCall): Session? {
        val file = newFile(call)
        val recorder = newRecorder()
        return try {
            recorder.setAudioSource(capture.audioSource)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioChannels(1)
            recorder.setAudioEncodingBitRate(64_000)
            recorder.setAudioSamplingRate(44_100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            Session(file, recorder, capture, call, System.currentTimeMillis(), SystemClock.elapsedRealtime())
        } catch (t: Throwable) {
            Log.w(TAG, "Source $capture failed: ${t.message}")
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
            file.delete()
            null
        }
    }

    /** MediaRecorder reports amplitude 0 forever when Android feeds it silence. */
    private suspend fun hasSignal(recorder: MediaRecorder): Boolean {
        runCatching { recorder.maxAmplitude } // first call always returns 0; resets the peak
        repeat(PROBE_STEPS) {
            delay(PROBE_STEP_MS)
            if (runCatching { recorder.maxAmplitude }.getOrDefault(0) > 0) return true
        }
        return false
    }

    /** A second start while recording refines the label (e.g. manual -> "WhatsApp"). */
    private fun mergeCall(call: DetectedCall) {
        val s = session ?: return
        val current = s.call
        s.call = when {
            current.type == SourceType.UNKNOWN && call.type != SourceType.UNKNOWN -> call
            current.type == call.type && current.contactOrNumber == null -> current.copy(contactOrNumber = call.contactOrNumber)
            else -> return
        }
        publish(statusOf(s).copy(silenceSuspected = RecorderState.state.value.silenceSuspected))
    }

    // ---- standby -------------------------------------------------------------------------

    private fun handleStandby() {
        if (!Permissions.hasMic(this)) {
            stopIfIdle()
            return
        }
        if (isBusy()) {
            armed = true
            return
        }
        armed = goForeground(RecorderNotifications.standby(this))
        if (armed) Log.i(TAG, "Armed: waiting for calls") else stopService()
    }

    private fun handleDisarm() {
        armed = false
        stopIfIdle()
    }

    // ---- stop ----------------------------------------------------------------------------

    private fun handleStop(intent: Intent) {
        val manual = intent.getBooleanExtra(EXTRA_MANUAL, false)
        val type = intent.getStringExtra(EXTRA_TYPE)?.let { runCatching { SourceType.valueOf(it) }.getOrNull() }
        val pkg = intent.getStringExtra(EXTRA_PACKAGE)
        val s = session
        val matches = manual || s == null || type == null ||
            s.call.type == SourceType.UNKNOWN ||
            (s.call.type == type && (pkg == null || pkg == s.call.packageName))
        // e.g. a phone call ending must not stop a WhatsApp recording that is still going.
        if (matches) finishAndStop() else Log.i(TAG, "Ignoring end of $type; recording ${s?.call?.label}")
    }

    private fun finishAndStop() {
        finishSession()
        RecorderState.reset()
        RecorderNotifications.cancelSilenceWarning(this)
        goIdle()
    }

    /** Stops the recorder and saves the file + DB row. */
    private fun finishSession() {
        startJob?.cancel()
        startJob = null
        val s = session ?: return
        session = null

        val stopped = runCatching { s.recorder.stop() }.isSuccess
        runCatching { s.recorder.release() }
        val elapsed = SystemClock.elapsedRealtime() - s.startedElapsed

        if (!stopped || !s.file.exists() || s.file.length() == 0L) {
            // stop() throws when nothing valid was captured.
            Log.w(TAG, "Nothing captured; deleting ${s.file.name}")
            s.file.delete()
            return
        }
        val app = app
        app.appScope.launch {
            app.repository.add(
                Recording(
                    filePath = s.file.absolutePath,
                    sourceType = s.call.type,
                    sourceLabel = s.call.label,
                    sourcePackage = s.call.packageName,
                    contactOrNumber = s.call.contactOrNumber,
                    startedAt = s.startedAt,
                    durationMs = readDuration(s.file) ?: elapsed,
                    sizeBytes = s.file.length(),
                    captureSource = s.capture.name,
                )
            )
            app.repository.purgeExpired()
        }
        Log.i(TAG, "Saved ${s.file.name} (${s.call.label}, ${s.file.length()} bytes)")
    }

    private fun discardCurrent() {
        startJob?.cancel()
        startJob = null
        session?.let(::discard)
        session = null
    }

    private fun discard(s: Session) {
        runCatching { s.recorder.stop() }
        runCatching { s.recorder.release() }
        s.file.delete()
    }

    private fun isBusy() = session != null || startJob?.isActive == true

    private fun stopIfIdle() {
        if (!isBusy()) goIdle()
    }

    /** Back to standby if armed (keeping mic access for the next call), else stop. */
    private fun goIdle() {
        if (armed && inForeground && app.prefs.autoRecord.value) {
            showForegroundNotification(RecorderNotifications.standby(this))
        } else {
            stopService()
        }
    }

    private fun stopService() {
        armed = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        inForeground = false
        stopSelf()
    }

    override fun onDestroy() {
        armed = false
        finishSession()
        RecorderState.reset()
        scope.cancel()
        super.onDestroy()
    }

    // ---- helpers -------------------------------------------------------------------------

    private fun goForeground(notification: Notification): Boolean {
        if (inForeground) {
            // Already foreground (standby): calling startForeground() again is unnecessary.
            showForegroundNotification(notification)
            return true
        }
        return startForegroundWith(notification)
    }

    private fun startForegroundWith(notification: Notification): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, RecorderNotifications.ID_RECORDING, notification, type)
        inForeground = true
        true
    } catch (e: Exception) {
        // Android 12+: ForegroundServiceStartNotAllowedException; 14+: SecurityException for
        // microphone FGS started without "while-in-use" access.
        Log.w(TAG, "startForeground refused: ${e.message}")
        false
    }

    private fun publish(status: RecorderStatus) {
        RecorderState.set(status)
        if (inForeground) showForegroundNotification(RecorderNotifications.recording(this, status))
    }

    private fun showForegroundNotification(notification: Notification) {
        try {
            NotificationManagerCompat.from(this).notify(RecorderNotifications.ID_RECORDING, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted; the service keeps running without updates.
        }
    }

    private fun statusOf(s: Session) = RecorderStatus(
        isActive = true, call = s.call, capture = s.capture,
        startedAt = s.startedAt, filePath = s.file.absolutePath,
    )

    private fun newFile(call: DetectedCall): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dir = app.repository.recordingsDir.apply { mkdirs() }
        var file = File(dir, "${stamp}_${call.type.name.lowercase()}.m4a")
        var n = 1
        while (file.exists()) file = File(dir, "${stamp}_${call.type.name.lowercase()}_${n++}.m4a")
        return file
    }

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()

    private fun readDuration(file: File): Long? = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } finally {
            mmr.release()
        }
    }.getOrNull()

    /** Optional audible notice. Plays locally; on speakerphone the other party will likely hear it. */
    private suspend fun beep() {
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80) }.getOrNull() ?: return
        try {
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
            delay(500)
        } finally {
            tone.release()
        }
    }

    companion object {
        private const val TAG = "CallRecorderService"
        private const val ACTION_START = "com.example.callrecorder.action.START"
        private const val ACTION_STOP = "com.example.callrecorder.action.STOP"
        private const val ACTION_STANDBY = "com.example.callrecorder.action.STANDBY"
        private const val ACTION_DISARM = "com.example.callrecorder.action.DISARM"
        private const val EXTRA_AUTO = "auto"
        private const val EXTRA_RESTART = "restart"
        private const val EXTRA_MANUAL = "manual"
        private const val EXTRA_TYPE = "end_type"
        private const val EXTRA_PACKAGE = "end_package"
        private const val PROBE_STEPS = 12
        private const val PROBE_STEP_MS = 250L

        /** True while the service idles in the foreground with mic access, waiting for calls. */
        @Volatile
        var armed = false
            private set

        fun startIntent(context: Context, call: DetectedCall?, auto: Boolean, restart: Boolean = false): Intent {
            val intent = Intent(context, CallRecorderService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_AUTO, auto)
                .putExtra(EXTRA_RESTART, restart)
            return call?.writeTo(intent) ?: intent
        }

        fun manualStopIntent(context: Context): Intent =
            Intent(context, CallRecorderService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_MANUAL, true)

        /** From a call detector. May throw if Android forbids a background FGS start. */
        fun startAuto(context: Context, call: DetectedCall) {
            val intent = startIntent(context, call, auto = true)
            // Armed = already foreground, so a plain start keeps its existing mic access.
            if (armed) context.startService(intent) else ContextCompat.startForegroundService(context, intent)
        }

        /** Call only while the app is on screen: that is what grants the service mic access. */
        fun arm(context: Context) {
            if (armed) return
            ContextCompat.startForegroundService(context, Intent(context, CallRecorderService::class.java).setAction(ACTION_STANDBY))
        }

        fun disarm(context: Context) {
            if (!armed) return
            context.startService(Intent(context, CallRecorderService::class.java).setAction(ACTION_DISARM))
        }

        /** From the UI ("Record now"); the service works out the current call's label itself. */
        fun startManual(context: Context) =
            ContextCompat.startForegroundService(context, startIntent(context, call = null, auto = false))

        fun stopManual(context: Context) {
            context.startService(manualStopIntent(context))
        }

        fun stopForCall(context: Context, type: SourceType, packageName: String?) {
            context.startService(
                Intent(context, CallRecorderService::class.java)
                    .setAction(ACTION_STOP)
                    .putExtra(EXTRA_TYPE, type.name)
                    .putExtra(EXTRA_PACKAGE, packageName)
            )
        }
    }
}
