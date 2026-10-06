package com.example.callrecorder.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callrecorder.CallRecorderApp
import com.example.callrecorder.recorder.CaptureSource
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CallRecorderApp
    private val prefs = app.prefs

    val autoRecord = prefs.autoRecord
    val beep = prefs.beep
    val preferredSource = prefs.preferredSource

    val recordingCount: StateFlow<Int> = app.repository.observe(null)
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setAutoRecord(value: Boolean) = prefs.setAutoRecord(value)
    fun setBeep(value: Boolean) = prefs.setBeep(value)
    fun setPreferredSource(value: CaptureSource?) = prefs.setPreferredSource(value)
    fun reviewOnboarding() = prefs.setOnboardingDone(false)

    fun clearAll() {
        viewModelScope.launch { app.repository.clearAll() }
    }
}
