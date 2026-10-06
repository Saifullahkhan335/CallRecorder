package com.example.callrecorder.recorder

import com.example.callrecorder.detect.DetectedCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RecorderStatus(
    /** True from the moment the service accepts a start until the file is finalised. */
    val isActive: Boolean = false,
    val call: DetectedCall? = null,
    /** Audio source that is actually capturing; null while still probing sources. */
    val capture: CaptureSource? = null,
    val startedAt: Long = 0L,
    val filePath: String? = null,
    /** Every source produced only digital silence — Android is likely blocking capture. */
    val silenceSuspected: Boolean = false,
)

/** Live recorder status, published by [CallRecorderService] and observed by the UI. */
object RecorderState {
    private val _state = MutableStateFlow(RecorderStatus())
    val state: StateFlow<RecorderStatus> = _state.asStateFlow()

    internal fun set(status: RecorderStatus) {
        _state.value = status
    }

    internal fun reset() {
        _state.value = RecorderStatus()
    }
}
