package com.example.callrecorder.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.callrecorder.data.RecordingRepository
import com.example.callrecorder.recorder.CaptureSource
import com.example.callrecorder.ui.common.HowRecordingWorksText
import com.example.callrecorder.ui.common.InfoCard
import com.example.callrecorder.ui.common.KnownLimitationsText
import com.example.callrecorder.ui.common.LegalNoticeText
import com.example.callrecorder.ui.common.OnResume
import com.example.callrecorder.ui.common.PermissionRow
import com.example.callrecorder.ui.common.RestrictedSettingsHint
import com.example.callrecorder.util.Permissions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = viewModel()) {
    val context = LocalContext.current
    val autoRecord by vm.autoRecord.collectAsStateWithLifecycle()
    val beep by vm.beep.collectAsStateWithLifecycle()
    val preferred by vm.preferredSource.collectAsStateWithLifecycle()
    val count by vm.recordingCount.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    // Re-read permission state whenever we come back from a system settings page.
    var refresh by remember { mutableIntStateOf(0) }
    OnResume { refresh++ }
    val phoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val hasNotificationAccess = remember(refresh) { Permissions.hasNotificationAccess(context) }
    val hasPhone = remember(refresh) { Permissions.hasPhoneState(context) }
    val batteryOk = remember(refresh) { Permissions.isIgnoringBatteryOptimizations(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("Recording")
            SwitchRow(
                "Record calls automatically",
                "Start when a phone or VoIP call connects and stop when it ends.",
                autoRecord, vm::setAutoRecord,
            )
            SwitchRow(
                "Play a beep when recording starts",
                "Plays on your phone. On speakerphone the other person will probably hear it too.",
                beep, vm::setBeep,
            )

            Text("Preferred audio source", style = MaterialTheme.typography.titleSmall)
            Column(Modifier.selectableGroup()) {
                SourceOption("Automatic (recommended)", "Try every source in order: call audio, downlink, voice communication, microphone.", preferred == null) {
                    vm.setPreferredSource(null)
                }
                CaptureSource.entries.forEach { source ->
                    SourceOption(source.title, source.description, preferred == source) { vm.setPreferredSource(source) }
                }
            }
            Text(
                "If the chosen source can't start or only picks up silence, the app moves on to the next one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()
            SectionTitle("Call detection")
            PermissionRow(
                "Notification access",
                "Detects and labels WhatsApp, Google Meet, Gmail, Telegram, Signal and other VoIP calls.",
                hasNotificationAccess, "Open",
            ) { Permissions.openNotificationAccessSettings(context) }
            if (!hasNotificationAccess) RestrictedSettingsHint()
            PermissionRow(
                "Phone state",
                "Detects cellular calls so they're recorded and labelled \"Phone\".",
                hasPhone,
            ) { phoneLauncher.launch(Manifest.permission.READ_PHONE_STATE) }
            PermissionRow(
                "Unrestricted battery",
                "Some phones kill background apps. This keeps call detection running.",
                batteryOk, "Allow",
            ) { Permissions.requestIgnoreBatteryOptimizations(context) }
            TextButton(onClick = vm::reviewOnboarding) { Text("Review all permissions") }

            HorizontalDivider()
            SectionTitle("Storage")
            Text(
                "Recordings are kept for ${RecordingRepository.RETENTION_DAYS} days, then deleted automatically. " +
                    "The check runs when you open the app, after every recording, and after a restart. " +
                    "The retention period can't be changed.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Stored now: $count recording${if (count == 1) "" else "s"}", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = { confirmClear = true },
                enabled = count > 0,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Clear all recordings")
            }

            HorizontalDivider()
            InfoCard("How recording works", Icons.Filled.Info) { HowRecordingWorksText() }
            InfoCard("Known limitations", Icons.Filled.Warning) { KnownLimitationsText() }
            InfoCard(
                "Legal notice", Icons.Filled.Gavel,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            ) { LegalNoticeText() }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all recordings?") },
            text = { Text("All $count recordings and their audio files will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = { confirmClear = false; vm.clearAll() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete all") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.size(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SourceOption(title: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.size(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
