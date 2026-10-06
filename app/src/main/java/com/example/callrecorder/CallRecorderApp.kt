package com.example.callrecorder

import android.app.Application
import android.content.Context
import com.example.callrecorder.data.AppDatabase
import com.example.callrecorder.data.Prefs
import com.example.callrecorder.data.RecordingRepository
import com.example.callrecorder.recorder.RecorderNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** Manual DI container: one database, repository and prefs instance per process. */
class CallRecorderApp : Application() {

    /** Outlives services/screens, e.g. to finish saving a recording after the service stops. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val prefs by lazy { Prefs(this) }

    val repository by lazy {
        RecordingRepository(AppDatabase.build(this).recordingDao(), recordingsDir(this))
    }

    override fun onCreate() {
        super.onCreate()
        RecorderNotifications.createChannels(this)
        appScope.launch { repository.purgeExpired() }
    }

    companion object {
        /** App-specific external storage: no storage permission needed. */
        fun recordingsDir(context: Context): File {
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            return File(base, "recordings").apply { mkdirs() }
        }
    }
}

val Context.app: CallRecorderApp get() = applicationContext as CallRecorderApp
