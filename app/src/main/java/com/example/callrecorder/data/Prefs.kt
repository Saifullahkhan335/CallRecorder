package com.example.callrecorder.data

import android.content.Context
import com.example.callrecorder.recorder.CaptureSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** SharedPreferences exposed as StateFlows so Compose and services see the same values. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("call_recorder_prefs", Context.MODE_PRIVATE)

    private val _autoRecord = MutableStateFlow(sp.getBoolean(KEY_AUTO_RECORD, true))
    val autoRecord: StateFlow<Boolean> = _autoRecord.asStateFlow()

    private val _beep = MutableStateFlow(sp.getBoolean(KEY_BEEP, false))
    val beep: StateFlow<Boolean> = _beep.asStateFlow()

    /** Null = automatic (try every source in the default order). */
    private val _preferredSource = MutableStateFlow(
        sp.getString(KEY_SOURCE, null)?.let { runCatching { CaptureSource.valueOf(it) }.getOrNull() }
    )
    val preferredSource: StateFlow<CaptureSource?> = _preferredSource.asStateFlow()

    private val _consentAccepted = MutableStateFlow(sp.getBoolean(KEY_CONSENT, false))
    val consentAccepted: StateFlow<Boolean> = _consentAccepted.asStateFlow()

    private val _onboardingDone = MutableStateFlow(sp.getBoolean(KEY_ONBOARDING, false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    fun setAutoRecord(value: Boolean) {
        sp.edit().putBoolean(KEY_AUTO_RECORD, value).apply(); _autoRecord.value = value
    }

    fun setBeep(value: Boolean) {
        sp.edit().putBoolean(KEY_BEEP, value).apply(); _beep.value = value
    }

    fun setPreferredSource(value: CaptureSource?) {
        sp.edit().putString(KEY_SOURCE, value?.name).apply(); _preferredSource.value = value
    }

    fun setConsentAccepted(value: Boolean) {
        sp.edit().putBoolean(KEY_CONSENT, value).apply(); _consentAccepted.value = value
    }

    fun setOnboardingDone(value: Boolean) {
        sp.edit().putBoolean(KEY_ONBOARDING, value).apply(); _onboardingDone.value = value
    }

    private companion object {
        const val KEY_AUTO_RECORD = "auto_record"
        const val KEY_BEEP = "beep"
        const val KEY_SOURCE = "preferred_source"
        const val KEY_CONSENT = "consent_accepted"
        const val KEY_ONBOARDING = "onboarding_done"
    }
}
