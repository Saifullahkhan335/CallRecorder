package com.example.callrecorder.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Where a recording came from. Drives the filter tabs and badge colours. */
enum class SourceType { PHONE, WHATSAPP, VOIP, UNKNOWN }

@Entity(
    tableName = "recordings",
    indices = [Index("startedAt"), Index("sourceType")]
)
data class Recording(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val filePath: String,
    val sourceType: SourceType,
    /** e.g. "Phone", "WhatsApp", "Google Meet / Email call", "VoIP: Skype". */
    val sourceLabel: String,
    /** e.g. "com.whatsapp"; null for cellular calls. */
    val sourcePackage: String?,
    /** Null when Android didn't expose the number/contact. */
    val contactOrNumber: String?,
    val startedAt: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    /** Which MediaRecorder audio source actually captured this (e.g. "MIC"). */
    val captureSource: String,
)
