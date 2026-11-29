package com.tmmdroid.ultimate.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tmmdroid.ultimate.core.model.HdrFormat

@Composable
fun TechBadge(label: String, containerColor: Color = MaterialTheme.colorScheme.surfaceVariant) {
    if (label.isBlank()) return
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun MediaTechRow(
    videoFormat: String,
    videoCodec: String,
    hdrFormat: HdrFormat,
    audioCodec: String,
    audioChannels: String
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (videoFormat.isNotBlank()) TechBadge(videoFormat, Color(0xFF0369A1))
        if (videoCodec.isNotBlank()) TechBadge(videoCodec, Color(0xFF334155))
        if (hdrFormat != HdrFormat.NONE) TechBadge(hdrFormat.name.replace("_", " "), Color(0xFFB45309))
        if (audioCodec.isNotBlank()) TechBadge("$audioCodec $audioChannels".trim(), Color(0xFF4338CA))
    }
}

@Composable
fun CompletenessDots(
    hasNfo: Boolean,
    hasPoster: Boolean,
    hasClearlogo: Boolean,
    hasSubtitle: Boolean
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        StatusPill("NFO", hasNfo)
        StatusPill("IMG", hasPoster)
        StatusPill("LOGO", hasClearlogo)
        StatusPill("SUB", hasSubtitle)
    }
}

@Composable
private fun StatusPill(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = label,
            tint = if (ok) Color(0xFF22C55E) else Color(0xFF64748B),
            modifier = Modifier.size(14.dp)
        )
        Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
    }
}
