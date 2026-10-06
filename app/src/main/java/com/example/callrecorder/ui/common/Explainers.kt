package com.example.callrecorder.ui.common

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** What to expect on *this* phone, based on its Android version. */
fun deviceExpectation(): String {
    val version = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    return if (Build.VERSION.SDK_INT <= 28) {
        "Your phone runs $version. Call-audio capture is often allowed on this version, so both sides may be recorded without speakerphone."
    } else {
        "Your phone runs $version. Android blocks call-audio capture for normal apps on this version, so recordings will almost certainly use the microphone. Use speakerphone."
    }
}

@Composable
fun SpeakerphoneNote() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "On modern Android, the microphone is the only reliable way to record calls. Put the call on " +
                "speakerphone so the other person is recorded too. Without speakerphone you will mostly hear your own voice.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(deviceExpectation(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun HowRecordingWorksText() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "For every call, the app tries these audio sources in order and keeps the first one that starts " +
                "and actually picks up sound:",
            style = MaterialTheme.typography.bodyMedium,
        )
        Bullets(
            "Call audio (VOICE_CALL): both sides. Works on Android 9 and older and on some manufacturer ROMs.",
            "Downlink (VOICE_DOWNLINK): the other party only. Same restrictions.",
            "Voice communication (VOICE_COMMUNICATION): the microphone, tuned for calls.",
            "Microphone (MIC): works on every phone. Records your voice plus whatever comes out of the speaker.",
        )
        Text(
            "Stock Android 10 and newer blocks the first two for normal apps. On those phones recordings use the " +
                "microphone, so speakerphone makes the difference.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "WhatsApp, Google Meet, Gmail, Telegram and Signal calls don't use the phone's call-audio path at all, " +
                "and Android won't let other apps capture their audio. The microphone on speakerphone is the only " +
                "way to record them.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Labels come from call detection, not from the audio. Cellular calls are detected through the phone " +
                "state and labelled \"Phone\". Internet calls are detected from the ongoing-call notification the " +
                "calling app shows (this needs Notification access), then confirmed by Android's in-communication " +
                "audio mode.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "This is an Android restriction, not a bug. Recording both sides cleanly on modern Android needs root or " +
                "a system-app install, which this app doesn't use.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(deviceExpectation(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun KnownLimitationsText() {
    Bullets(
        "On stock Android 10+, recording both sides usually requires speakerphone.",
        "WhatsApp and other VoIP calls are only detected and labelled after you grant Notification access.",
        "Android 11+ can mute the microphone or block automatic recording for apps in the background. The app " +
            "detects silent recordings and shows a \"tap to record\" notification. Opening the app and tapping " +
            "Record now is the most reliable option.",
        "Some manufacturers (Xiaomi, Huawei, Samsung, OnePlus…) stop background apps. Turn off battery " +
            "optimisation for this app.",
        "On Android 10+ the phone number is often unavailable (it needs call-log access, which this app doesn't " +
            "request). VoIP calls use the name shown in the call notification when there is one.",
        "Android 13+: for apps not installed from the Play Store, Notification access stays greyed out until you " +
            "open App info, tap ⋮, and choose \"Allow restricted settings\".",
        "No root and no system-app tricks. This is a normal installable APK.",
    )
}

@Composable
fun LegalNoticeText() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Recording a call without the other person's consent is illegal in many places, including US states " +
                "that require consent from everyone on the call, most of the EU, and other countries.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "You are responsible for knowing and following the law where you and the other person are. When in " +
                "doubt, tell them you're recording. You can also turn on the recording beep in Settings.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
