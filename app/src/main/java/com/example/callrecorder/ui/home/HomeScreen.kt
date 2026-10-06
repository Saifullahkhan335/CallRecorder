package com.example.callrecorder.ui.home

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.callrecorder.data.Recording
import com.example.callrecorder.recorder.CaptureSource
import com.example.callrecorder.recorder.RecorderStatus
import com.example.callrecorder.ui.common.OnResume
import com.example.callrecorder.ui.common.SourceBadge
import com.example.callrecorder.util.Format
import com.example.callrecorder.util.Permissions
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenSettings: () -> Unit, vm: HomeViewModel = viewModel()) {
    val context = LocalContext.current
    val recordings by vm.recordings.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val recorder by vm.recorder.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Recording?>(null) }
    var hasNotificationAccess by remember { mutableStateOf(Permissions.hasNotificationAccess(context)) }

    OnResume { hasNotificationAccess = Permissions.hasNotificationAccess(context) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startRecording()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Call Recorder") },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                },
            )
        },
        floatingActionButton = {
            if (recorder.isActive) {
                ExtendedFloatingActionButton(
                    onClick = vm::stopRecording,
                    icon = { Icon(Icons.Filled.Stop, contentDescription = null) },
                    text = { Text("Stop") },
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            } else {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (Permissions.hasMic(context)) vm.startRecording()
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    icon = { Icon(Icons.Filled.Mic, contentDescription = null) },
                    text = { Text("Record now") },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (recorder.isActive) item(key = "recording") { RecordingBanner(recorder) }
            if (!hasNotificationAccess) item(key = "notif") { NotificationAccessBanner(onOpenSettings) }

            item(key = "filters") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ListFilter.entries.forEachIndexed { index, f ->
                        SegmentedButton(
                            selected = f == filter,
                            onClick = { vm.setFilter(f) },
                            shape = SegmentedButtonDefaults.itemShape(index, ListFilter.entries.size),
                        ) { Text(f.label, maxLines = 1) }
                    }
                }
            }
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search number, contact or source") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                )
            }

            val list = recordings
            when {
                list == null -> Unit
                list.isEmpty() -> item(key = "empty") { EmptyState(filtered = filter != ListFilter.ALL || query.isNotBlank()) }
                else -> items(list, key = { it.id }) { r -> RecordingRow(r, onClick = { selected = r }) }
            }

            item(key = "retention") {
                Text(
                    "Recordings older than 30 days are deleted automatically.",
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    selected?.let { r ->
        PlayerSheet(
            recording = r,
            player = vm.player,
            onDismiss = { vm.player.release(); selected = null },
            onDelete = { vm.delete(r); selected = null },
        )
    }
}

@Composable
private fun RecordingRow(recording: Recording, onClick: () -> Unit) {
    val context = LocalContext.current
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SourceBadge(
                    recording.sourceLabel, recording.sourceType, recording.sourcePackage,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    Format.duration(recording.durationMs),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                recording.contactOrNumber ?: "Unknown",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "${Format.dateTime(recording.startedAt)}  ·  ${Format.size(context, recording.sizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecordingBanner(status: RecorderStatus) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(status.startedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FiberManualRecord, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    "Recording · ${status.call?.label ?: "call"}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (status.startedAt > 0) Text(Format.duration(now - status.startedAt), style = MaterialTheme.typography.titleMedium)
            }
            val capture = status.capture
            Text(
                when (capture) {
                    null -> "Finding a working audio source…"
                    CaptureSource.MIC, CaptureSource.VOICE_COMMUNICATION ->
                        "Using: ${capture.title}. Put the call on speakerphone so both sides are recorded."
                    else -> "Using: ${capture.title}."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (status.silenceSuspected) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "No sound is being captured. Android may be muting the mic for this app. Stop, then tap " +
                        "Record now while this screen is open, with the call on speakerphone.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun NotificationAccessBanner(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.NotificationsOff, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("WhatsApp and VoIP labels are off", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                "Grant Notification access so WhatsApp, Meet, Telegram and Signal calls are detected and labelled. " +
                    "Phone calls and manual recordings work without it.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row {
                TextButton(onClick = { Permissions.openNotificationAccessSettings(context) }) { Text("Grant access") }
                TextButton(onClick = onOpenSettings) { Text("More info") }
            }
        }
    }
}

@Composable
private fun EmptyState(filtered: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Filled.Mic,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (filtered) "No matching recordings" else "No recordings yet",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            if (filtered) "Try another filter or search."
            else "Calls are recorded automatically when auto-record is on. You can also tap Record now during a call. Recordings from the last 30 days show up here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
