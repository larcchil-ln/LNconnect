package com.lnconnect.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lnconnect.app.data.db.MessageDeliveryStatus
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val AvatarPalettes = listOf(
    Color(0xFF7C5CFF) to Color(0xFF00D4FF),
    Color(0xFFFF5CA8) to Color(0xFF7C5CFF),
    Color(0xFF2EE6A6) to Color(0xFF00B4D8),
    Color(0xFFFF9F1C) to Color(0xFFFF5CA8),
    Color(0xFF4CC9F0) to Color(0xFF4361EE)
)

@Composable
fun UserAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    showOnlineDot: Boolean = true
) {
    val colors = LNTheme.colors
    val palette = AvatarPalettes[abs(name.hashCode()) % AvatarPalettes.size]
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.first, palette.second))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                style = if (size >= 52.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        if (showOnlineDot && isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.28f).dp.coerceIn(10.dp, 15.dp))
                    .clip(CircleShape)
                    .background(colors.online)
                    .border(2.dp, colors.surface, CircleShape)
            )
        }
    }
}

@Composable
fun MessageStatusTick(
    statusName: String,
    modifier: Modifier = Modifier,
    onOutgoingBubble: Boolean = false
) {
    val colors = LNTheme.colors
    val status = runCatching { MessageDeliveryStatus.valueOf(statusName) }
        .getOrDefault(MessageDeliveryStatus.SENT)

    val (icon, tint, desc) = when (status) {
        MessageDeliveryStatus.SENDING -> Triple(
            Icons.Rounded.Schedule,
            if (onOutgoingBubble) Color.White.copy(alpha = 0.78f) else colors.textMuted,
            "Mengirim"
        )
        MessageDeliveryStatus.SENT -> Triple(
            Icons.Rounded.Check,
            if (onOutgoingBubble) Color.White.copy(alpha = 0.85f) else colors.textSecondary,
            "Terkirim"
        )
        MessageDeliveryStatus.DELIVERED -> Triple(
            Icons.Rounded.DoneAll,
            if (onOutgoingBubble) Color.White.copy(alpha = 0.88f) else colors.textSecondary,
            "Diterima"
        )
        MessageDeliveryStatus.READ -> Triple(
            Icons.Rounded.DoneAll,
            if (onOutgoingBubble) Color(0xFF9DF7FF) else colors.primaryEnd,
            "Dibaca"
        )
        MessageDeliveryStatus.FAILED -> Triple(
            Icons.Rounded.ErrorOutline,
            colors.danger,
            "Gagal mengirim"
        )
    }

    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = modifier.size(15.dp)
    )
}

@Composable
fun TypingDotsIndicator(
    modifier: Modifier = Modifier,
    dotColor: Color = LNTheme.colors.primaryEnd
) {
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "typing_phase"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..2) {
            val offsetY = if (reducedMotion) 0.dp else {
                val wave = sin(phase - i * 0.9f).coerceAtLeast(0f)
                (-wave * 3.5f).dp
            }
            Box(
                modifier = Modifier
                    .offset(y = offsetY)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

object TimeFormatters {
    private val idLocale = Locale("id", "ID")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", idLocale)
    private val dateShortFmt = DateTimeFormatter.ofPattern("d MMM", idLocale)
    private val dateFullFmt = DateTimeFormatter.ofPattern("d MMM yyyy", idLocale)

    fun formatBubbleTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        val zdt = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        return zdt.format(timeFmt)
    }

    fun formatChatListTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        val zone = ZoneId.systemDefault()
        val msgDate = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        return when {
            msgDate == today -> Instant.ofEpochMilli(epochMs).atZone(zone).format(timeFmt)
            msgDate == today.minusDays(1) -> "Kemarin"
            msgDate.year == today.year -> msgDate.format(dateShortFmt)
            else -> msgDate.format(dateFullFmt)
        }
    }

    fun formatDateSeparator(epochMs: Long): String {
        val zone = ZoneId.systemDefault()
        val msgDate = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        return when {
            msgDate == today -> "Hari Ini"
            msgDate == today.minusDays(1) -> "Kemarin"
            msgDate.year == today.year -> msgDate.format(dateShortFmt)
            else -> msgDate.format(dateFullFmt)
        }
    }

    fun formatLastSeen(online: Boolean, lastSeenEpochSec: Long): String {
        if (online) return "Online"
        if (lastSeenEpochSec <= 0L) return "Offline"
        val ms = if (lastSeenEpochSec < 10_000_000_000L) lastSeenEpochSec * 1000L else lastSeenEpochSec
        val diffMin = ((System.currentTimeMillis() - ms) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "Terakhir dilihat baru saja"
            diffMin < 60L -> "Terakhir dilihat $diffMin mnt lalu"
            else -> "Terakhir dilihat ${formatChatListTime(ms)} ${formatBubbleTime(ms)}"
        }
    }
}
