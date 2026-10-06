package com.example.callrecorder.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.callrecorder.app
import com.example.callrecorder.ui.common.InfoCard
import com.example.callrecorder.ui.common.LegalNoticeText
import com.example.callrecorder.ui.common.OnResume
import com.example.callrecorder.ui.common.PermissionRow
import com.example.callrecorder.ui.common.RestrictedSettingsHint
import com.example.callrecorder.ui.common.SpeakerphoneNote
import com.example.callrecorder.ui.common.findActivity
import com.example.callrecorder.util.Permissions

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val prefs = context.app.prefs
    val consentAccepted by prefs.consentAccepted.collectAsStateWithLifecycle()

    var refresh by remember { mutableIntStateOf(0) }
    OnResume { refresh++ }

    // Permissions the user denied with "don't ask again": the button then opens App info instead.
    val blocked = remember { mutableStateMapOf<String, Boolean>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        result.forEach { (permission, granted) ->
            blocked[permission] = !granted && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        }
        refresh++
    }
    fun request(vararg permissions: String) {
        if (permissions.any { blocked[it] == true }) Permissions.openAppDetails(context)
        else launcher.launch(arrayOf(*permissions))
    }

    val hasMic = remember(refresh) { Permissions.hasMic(context) }
    val hasPhone = remember(refresh) { Permissions.hasPhoneState(context) }
    val hasNotifications = remember(refresh) { Permissions.hasPostNotifications(context) }
    val hasNotificationAccess = remember(refresh) { Permissions.hasNotificationAccess(context) }
    val batteryOk = remember(refresh) { Permissions.isIgnoringBatteryOptimizations(context) }

    if (!consentAccepted) {
        AlertDialog(
            onDismissRequest = {},
            icon = { androidx.compose.material3.Icon(Icons.Filled.Gavel, contentDescription = null) },
            title = { Text("Before you record") },
            text = { LegalNoticeText() },
            confirmButton = { Button(onClick = { prefs.setConsentAccepted(true) }) { Text("I understand") } },
            dismissButton = { TextButton(onClick = { activity?.finish() }) { Text("Exit") } },
        )
    }

    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Welcome to Call Recorder", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Records phone calls and internet calls (WhatsApp, Google Meet, Telegram, Signal…), labels each " +
                    "recording with where it came from, and keeps the last 30 days.",
                style = MaterialTheme.typography.bodyLarge,
            )

            InfoCard("Use speakerphone for both sides", Icons.AutoMirrored.Filled.VolumeUp) { SpeakerphoneNote() }

            Text("Permissions", style = MaterialTheme.typography.titleLarge)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    PermissionRow("Microphone", "Required to record audio.", hasMic) {
                        request(Manifest.permission.RECORD_AUDIO)
                    }
                    PermissionRow("Phone", "Detects cellular calls to record them and label them \"Phone\".", hasPhone) {
                        request(Manifest.permission.READ_PHONE_STATE)
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        PermissionRow(
                            "Notifications",
                            "Shows the recording indicator and \"tap to record\" alerts.",
                            hasNotifications,
                        ) { request(Manifest.permission.POST_NOTIFICATIONS) }
                    }
                    PermissionRow(
                        "Notification access",
                        "Detects WhatsApp and other VoIP calls so they're labelled correctly. Turn it on in the system screen that opens.",
                        hasNotificationAccess, "Open",
                    ) { Permissions.openNotificationAccessSettings(context) }
                    if (!hasNotificationAccess) RestrictedSettingsHint()
                    PermissionRow(
                        "Unrestricted battery (recommended)",
                        "Stops the system from killing the app between calls.",
                        batteryOk, "Allow",
                    ) { Permissions.requestIgnoreBatteryOptimizations(context) }
                }
            }
            if (!(hasMic && hasPhone && hasNotifications)) {
                TextButton(onClick = { request(*Permissions.runtimePermissions()) }) { Text("Grant all at once") }
            }

            InfoCard(
                "Legal notice", Icons.Filled.Gavel,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            ) { LegalNoticeText() }

            Button(
                onClick = onDone,
                enabled = consentAccepted && hasMic,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Continue") }
            if (!hasMic) {
                Text(
                    "Microphone access is required to continue. The other permissions are optional: without them, " +
                        "the matching call types just won't be detected automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
