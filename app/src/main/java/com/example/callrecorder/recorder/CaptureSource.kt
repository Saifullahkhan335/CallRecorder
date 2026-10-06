package com.example.callrecorder.recorder

import android.media.MediaRecorder

/**
 * MediaRecorder audio sources, in the order we try them. VOICE_CALL gives both sides but
 * stock Android 10+ blocks it (and VOICE_DOWNLINK) for normal apps, so on most modern
 * phones the chain ends at MIC — which hears the other party only on speakerphone. MIC comes
 * before VOICE_COMMUNICATION because the latter's echo cancelling removes the speaker audio.
 */
enum class CaptureSource(val audioSource: Int, val title: String, val description: String) {
    VOICE_CALL(
        MediaRecorder.AudioSource.VOICE_CALL,
        "Call audio (both sides)",
        "Works on Android 9 and older and on some OEM ROMs. Blocked on stock Android 10+."
    ),
    VOICE_DOWNLINK(
        MediaRecorder.AudioSource.VOICE_DOWNLINK,
        "Downlink (other party only)",
        "Same restrictions as call audio."
    ),
    MIC(
        MediaRecorder.AudioSource.MIC,
        "Microphone",
        "Works everywhere. Put the call on speakerphone to capture both sides."
    ),
    VOICE_COMMUNICATION(
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        "Voice communication",
        "Microphone tuned for calls (echo cancelling). May suppress the speakerphone audio."
    );

    companion object {
        /** [preferred] first, then the rest in default order. Null = default order. */
        fun chain(preferred: CaptureSource?): List<CaptureSource> =
            if (preferred == null) entries.toList()
            else listOf(preferred) + entries.filter { it != preferred }
    }
}
