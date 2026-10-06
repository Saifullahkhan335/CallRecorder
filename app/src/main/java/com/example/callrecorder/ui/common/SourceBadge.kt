package com.example.callrecorder.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callrecorder.data.SourceType
import com.example.callrecorder.detect.VoipApps

data class SourceStyle(val color: Color, val icon: ImageVector)

/** Fixed brand-ish colours so a source is recognisable at a glance in both themes. */
fun sourceStyle(type: SourceType, packageName: String?): SourceStyle = when (type) {
    SourceType.PHONE -> SourceStyle(Color(0xFF2E7D32), Icons.Filled.Call)
    SourceType.WHATSAPP -> SourceStyle(Color(0xFF128C7E), Icons.AutoMirrored.Filled.Chat)
    SourceType.VOIP -> when (packageName) {
        in VoipApps.GOOGLE -> SourceStyle(Color(0xFF1A73E8), Icons.Filled.Videocam)
        VoipApps.TELEGRAM -> SourceStyle(Color(0xFF1C8ADB), Icons.AutoMirrored.Filled.Send)
        VoipApps.SIGNAL -> SourceStyle(Color(0xFF3A76F0), Icons.Filled.Lock)
        else -> SourceStyle(Color(0xFF7B1FA2), Icons.Filled.Headset)
    }
    SourceType.UNKNOWN -> SourceStyle(Color(0xFF616161), Icons.AutoMirrored.Filled.HelpOutline)
}

@Composable
fun SourceBadge(label: String, type: SourceType, packageName: String?, modifier: Modifier = Modifier) {
    val style = sourceStyle(type, packageName)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = style.color,
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(style.icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
