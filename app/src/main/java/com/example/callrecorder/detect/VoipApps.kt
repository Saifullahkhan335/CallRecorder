package com.example.callrecorder.detect

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import com.example.callrecorder.data.SourceType

/** Maps the package that posted an ongoing-call notification to a friendly source label. */
object VoipApps {

    const val WHATSAPP = "com.whatsapp"
    const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    const val TELEGRAM = "org.telegram.messenger"
    const val SIGNAL = "org.thoughtcrime.securesms"
    val GOOGLE = setOf(
        "com.google.android.apps.tachyon",   // Google Meet (ex-Duo)
        "com.google.android.gm",             // Gmail (Meet calls inside Gmail)
        "com.google.android.apps.meetings",  // Google Meet (legacy)
    )
    const val GOOGLE_LABEL = "Google Meet / Email call"

    private val KNOWN = setOf(WHATSAPP, WHATSAPP_BUSINESS, TELEGRAM, SIGNAL) + GOOGLE

    /** In-call UIs for cellular calls. Their notifications must not be mistaken for VoIP. */
    private val DIALERS = setOf(
        "com.android.server.telecom",
        "com.android.incallui",
        "com.android.dialer",
        "com.android.phone",
        "com.google.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.oneplus.dialer",
        "com.miui.voip",
    )

    fun isKnown(pkg: String) = pkg in KNOWN

    fun isDialer(context: Context, pkg: String): Boolean {
        if (pkg in DIALERS) return true
        val default = runCatching {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        }.getOrNull()
        return pkg == default
    }

    fun classify(context: Context, pkg: String, contact: String?): DetectedCall {
        val (type, label) = when (pkg) {
            WHATSAPP -> SourceType.WHATSAPP to "WhatsApp"
            WHATSAPP_BUSINESS -> SourceType.WHATSAPP to "WhatsApp Business"
            in GOOGLE -> SourceType.VOIP to GOOGLE_LABEL
            TELEGRAM -> SourceType.VOIP to "Telegram"
            SIGNAL -> SourceType.VOIP to "Signal"
            else -> SourceType.VOIP to "VoIP: ${appName(context, pkg)}"
        }
        return DetectedCall(type, label, pkg, contact)
    }

    private fun appName(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(info).toString()
    }.getOrDefault(pkg)
}
