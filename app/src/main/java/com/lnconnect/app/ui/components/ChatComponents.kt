package com.lnconnect.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lnconnect.app.data.db.MessageDeliveryStatus
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.theme.AppMotion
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
    Color(0xFF083D2E) to Color(0xFF147458),
    Color(0xFF0F6B5B) to Color(0xFF28997B),
    Color(0xFF1D4E4F) to Color(0xFF317873),
    Color(0xFF335C67) to Color(0xFF548C9B),
    Color(0xFF2D4A3E) to Color(0xFF4A7862)
)

@Composable
fun UserAvatar(
    name: String,
    modifier: Modifier = Modifier,
    avatarKey: String? = null,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    showOnlineDot: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    val palette = AvatarPalettes[abs(name.hashCode()) % AvatarPalettes.size]
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .background(Brush.linearGradient(listOf(palette.first, palette.second)))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                style = if (size >= 52.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            if (!avatarKey.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(MediaHelper.buildMediaRequestUrl(avatarKey))
                        .crossfade(220)
                        .build(),
                    contentDescription = "Foto profil $name",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        AnimatedVisibility(
            visible = showOnlineDot && isOnline,
            enter = scaleIn(AppMotion.snappySpring()) + fadeIn(tween(150)),
            exit = scaleOut(AppMotion.snappySpring()) + fadeOut(tween(120)),
            // Titik digeser sedikit ke luar tepi lingkaran supaya tampak menempel di sudut (gaya WhatsApp), bukan tenggelam di dalam foto.
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 1.dp, y = 1.dp)
        ) {
            Box(
                modifier = Modifier
                    .size((size.value * 0.27f).dp.coerceIn(11.dp, 15.dp))
                    .background(colors.surface, CircleShape)
                    .padding(2.dp)
                    .background(colors.online, CircleShape)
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

    val targetTint = when (status) {
        MessageDeliveryStatus.SENDING -> if (onOutgoingBubble) Color.White.copy(alpha = 0.78f) else colors.textMuted
        MessageDeliveryStatus.SENT -> if (onOutgoingBubble) Color.White.copy(alpha = 0.85f) else colors.textSecondary
        MessageDeliveryStatus.DELIVERED -> if (onOutgoingBubble) Color.White.copy(alpha = 0.90f) else colors.textSecondary
        MessageDeliveryStatus.READ -> if (onOutgoingBubble) Color(0xFF7BF1C6) else colors.iconPrimary
        MessageDeliveryStatus.FAILED -> if (onOutgoingBubble) Color(0xFFFFB4C0) else colors.danger
    }
    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(220),
        label = "tick_tint"
    )

    AnimatedContent(
        targetState = status,
        transitionSpec = {
            (fadeIn(tween(160)) + scaleIn(initialScale = 0.75f, animationSpec = tween(180)))
                .togetherWith(fadeOut(tween(120)))
        },
        label = "status_tick_anim"
    ) { targetStatus ->
        val (icon, desc) = when (targetStatus) {
            MessageDeliveryStatus.SENDING -> Icons.Rounded.Schedule to "Mengirim"
            MessageDeliveryStatus.SENT -> Icons.Rounded.Check to "Terkirim"
            MessageDeliveryStatus.DELIVERED -> Icons.Rounded.DoneAll to "Diterima"
            MessageDeliveryStatus.READ -> Icons.Rounded.DoneAll to "Dibaca"
            MessageDeliveryStatus.FAILED -> Icons.Rounded.ErrorOutline to "Gagal mengirim"
        }

        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = tint,
            modifier = modifier.size(15.dp)
        )
    }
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
            diffMin < 1L -> "Dilihat baru saja"
            diffMin < 60L -> "Dilihat $diffMin mnt lalu"
            else -> "Dilihat ${formatChatListTime(ms).lowercase()} ${formatBubbleTime(ms)}"
        }
    }
}
