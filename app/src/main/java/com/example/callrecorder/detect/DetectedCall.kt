package com.example.callrecorder.detect

import android.content.Intent
import com.example.callrecorder.data.SourceType

/** The resolved "what kind of call is this" — becomes the recording's label. */
data class DetectedCall(
    val type: SourceType,
    val label: String,
    val packageName: String?,
    val contactOrNumber: String?,
) {
    fun writeTo(intent: Intent): Intent = intent
        .putExtra(EXTRA_TYPE, type.name)
        .putExtra(EXTRA_LABEL, label)
        .putExtra(EXTRA_PACKAGE, packageName)
        .putExtra(EXTRA_CONTACT, contactOrNumber)

    companion object {
        const val LABEL_PHONE = "Phone"
        const val LABEL_UNKNOWN_CALL = "Unknown call"
        const val LABEL_MANUAL = "Manual recording"

        private const val EXTRA_TYPE = "call_type"
        private const val EXTRA_LABEL = "call_label"
        private const val EXTRA_PACKAGE = "call_package"
        private const val EXTRA_CONTACT = "call_contact"

        fun phone(number: String?) = DetectedCall(SourceType.PHONE, LABEL_PHONE, null, number)
        fun unknownCall() = DetectedCall(SourceType.UNKNOWN, LABEL_UNKNOWN_CALL, null, null)
        fun manual() = DetectedCall(SourceType.UNKNOWN, LABEL_MANUAL, null, null)

        fun readFrom(intent: Intent): DetectedCall? {
            val type = intent.getStringExtra(EXTRA_TYPE)
                ?.let { runCatching { SourceType.valueOf(it) }.getOrNull() } ?: return null
            return DetectedCall(
                type = type,
                label = intent.getStringExtra(EXTRA_LABEL) ?: LABEL_UNKNOWN_CALL,
                packageName = intent.getStringExtra(EXTRA_PACKAGE),
                contactOrNumber = intent.getStringExtra(EXTRA_CONTACT),
            )
        }
    }
}
