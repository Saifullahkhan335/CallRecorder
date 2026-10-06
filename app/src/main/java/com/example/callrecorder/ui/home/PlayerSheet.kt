package com.example.callrecorder.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.callrecorder.data.Recording
import com.example.callrecorder.data.RecordingRepository
import com.example.callrecorder.recorder.CaptureSource
import com.example.callrecorder.ui.common.SourceBadge
import com.example.callrecorder.ui.common.shareRecording
import com.example.callrecorder.util.Format
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(
    recording: Recording,
    player: AudioPlayer,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val state by player.state.collectAsStateWithLifecycle()
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(recording.id) { player.load(recording) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SourceBadge(recording.sourceLabel, recording.sourceType, recording.sourcePackage)
            Text(recording.contactOrNumber ?: "Unknown", style = MaterialTheme.typography.headlineSmall)
            Text(Format.dateTime(recording.startedAt), style = MaterialTheme.typography.bodyMedium)

            val duration = state.durationMs.coerceAtLeast(1).toFloat()
            Slider(
                value = (dragPosition ?: state.positionMs.toFloat()).coerceIn(0f, duration),
                onValueChange = { dragPosition = it },
                onValueChangeFinished = {
                    dragPosition?.let { player.seekTo(it.toInt()) }
                    dragPosition = null
                },
                valueRange = 0f..duration,
                enabled = state.durationMs > 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Format.duration((dragPosition?.toLong() ?: state.positionMs.toLong())), style = MaterialTheme.typography.labelMedium)
                Text(Format.duration(state.durationMs.toLong()), style = MaterialTheme.typography.labelMedium)
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilledIconButton(
                    onClick = player::toggle,
                    enabled = state.durationMs > 0,
                    modifier = Modifier.size(64.dp),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { shareRecording(context, recording) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Share")
                }
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Delete")
                }
            }

            HorizontalDivider()
            Text("Details", style = MaterialTheme.typography.titleMedium)
            MetaRow("Source", recording.sourceLabel)
            MetaRow("Source type", recording.sourceType.name)
            MetaRow("App package", recording.sourcePackage ?: "—")
            MetaRow("Contact / number", recording.contactOrNumber ?: "Unknown")
            MetaRow("Started", Format.dateTime(recording.startedAt))
            MetaRow("Duration", Format.duration(recording.durationMs))
            MetaRow("Size", Format.size(context, recording.sizeBytes))
            MetaRow(
                "Captured with",
                runCatching { CaptureSource.valueOf(recording.captureSource).title }.getOrDefault(recording.captureSource)
            )
            MetaRow("File", File(recording.filePath).name)
            MetaRow("Auto-deletes on", Format.date(recording.startedAt + RecordingRepository.RETENTION_MS))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete recording?") },
            text = { Text("This permanently deletes the audio file.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            label,
            modifier = Modifier.weight(0.4f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, modifier = Modifier.weight(0.6f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
