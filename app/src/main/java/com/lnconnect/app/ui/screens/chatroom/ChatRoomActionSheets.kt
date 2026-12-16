package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnconnect.app.data.api.ScheduledMessageDto
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.LNTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val ReactionQuickSet = listOf("❤️", "😂", "😮", "😢", "🙏", "👍", "🔥")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionSheet(
    message: MessageEntity,
    isOutgoing: Boolean,
    isGroupAdmin: Boolean,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onForward: () -> Unit,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canEdit = isOutgoing && message.type == "text" &&
        (System.currentTimeMillis() - message.createdAt <= 15 * 60 * 1000L)
    val canDeleteEveryone = isOutgoing || isGroupAdmin

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = LNTheme.shapes.sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.xl, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Emoji reaction bar
            Surface(
                color = colors.elevated,
                shape = LNTheme.shapes.pill,
                border = BorderStroke(1.dp, colors.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ReactionQuickSet.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .clickable { onReact(emoji) }
                                .testTag("react_$emoji"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            ActionSheetRow(
                icon = Icons.AutoMirrored.Rounded.Reply,
                label = "Balas Pesan",
                tint = colors.iconPrimary,
                onClick = onReply
            )
            if (message.body.isNotBlank()) {
                ActionSheetRow(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Salin Teks",
                    tint = colors.textPrimary,
                    onClick = onCopy
                )
            }
            if (canEdit) {
                ActionSheetRow(
                    icon = Icons.Rounded.Edit,
                    label = "Edit Pesan",
                    tint = colors.iconSecondary,
                    onClick = onEdit
                )
            }
            ActionSheetRow(
                icon = Icons.Rounded.PushPin,
                label = if (message.isPinned) "Lepas Sematan" else "Sematkan di Chat",
                tint = colors.textPrimary,
                onClick = onTogglePin
            )
            ActionSheetRow(
                icon = if (message.isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                label = if (message.isStarred) "Hapus Bintang" else "Bintangi Pesan",
                tint = colors.accent,
                onClick = onToggleStar
            )
            if (!message.viewOnce) {
                ActionSheetRow(
                    icon = Icons.AutoMirrored.Rounded.Forward,
                    label = "Teruskan",
                    tint = colors.textPrimary,
                    onClick = onForward
                )
            }

            HorizontalDivider(color = colors.outline)

            ActionSheetRow(
                icon = Icons.Rounded.Delete,
                label = "Hapus untuk Saya",
                tint = colors.danger,
                onClick = onDeleteForMe
            )
            if (canDeleteEveryone) {
                ActionSheetRow(
                    icon = Icons.Rounded.DeleteSweep,
                    label = "Hapus untuk Semua Orang",
                    tint = colors.danger,
                    onClick = onDeleteForEveryone
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = tint
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardPickerSheet(
    chats: List<ChatEntity>,
    onDismiss: () -> Unit,
    onForward: (List<String>) -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedIds = remember { mutableStateListOf<String>() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = LNTheme.shapes.sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.xl, vertical = spacing.base),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Text(
                text = "Teruskan ke...",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(chats, key = { it.id }) { chat ->
                    val checked = selectedIds.contains(chat.id)
                    Surface(
                        onClick = {
                            if (checked) selectedIds.remove(chat.id) else selectedIds.add(chat.id)
                        },
                        shape = LNTheme.shapes.medium,
                        color = if (checked) colors.primaryStart.copy(alpha = 0.2f) else colors.elevated,
                        border = BorderStroke(1.dp, if (checked) colors.primaryEnd else colors.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            UserAvatar(name = chat.title, avatarKey = chat.peerAvatarKey, size = 40.dp, showOnlineDot = false)
                            Text(
                                text = chat.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (checked) colors.iconPrimary else colors.textMuted
                            )
                        }
                    }
                }
            }
            GradientPillButton(
                text = if (selectedIds.isEmpty()) "Pilih Chat Tujuan" else "Teruskan (${selectedIds.size})",
                enabled = selectedIds.isNotEmpty(),
                onClick = { onForward(selectedIds.toList()) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisappearingPickerSheet(
    currentSec: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = listOf(
        0 to "Mati (Pesan tersimpan permanen)",
        86_400 to "24 Jam setelah dikirim",
        604_800 to "7 Hari setelah dikirim",
        2_592_000 to "30 Hari setelah dikirim"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = LNTheme.shapes.sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.xl, vertical = spacing.base),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = colors.iconPrimary)
                Text("Pesan Sementara", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            }
            Text(
                text = "Pesan baru dalam chat ini akan otomatis hilang setelah durasi yang dipilih.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            options.forEach { (sec, label) ->
                val selected = currentSec == sec
                Surface(
                    onClick = { onSelect(sec) },
                    shape = LNTheme.shapes.medium,
                    color = if (selected) colors.primaryStart.copy(alpha = 0.2f) else colors.elevated,
                    border = BorderStroke(1.dp, if (selected) colors.primaryEnd else colors.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Icon(
                            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) colors.iconPrimary else colors.textMuted
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleMessageSheet(
    initialBody: String,
    pendingList: List<ScheduledMessageDto>,
    onDismiss: () -> Unit,
    onSchedule: (String, Long) -> Unit,
    onCancelScheduled: (String) -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var messageBody by remember(initialBody) { mutableStateOf(initialBody) }

    val nowMs = System.currentTimeMillis()
    val tomorrowMorningMs = remember(nowMs) {
        val zone = ZoneId.systemDefault()
        LocalDate.now(zone).plusDays(1).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
    }
    val presets = listOf(
        "2 Menit Lagi" to (nowMs + 2 * 60_000L),
        "15 Menit Lagi" to (nowMs + 15 * 60_000L),
        "1 Jam Lagi" to (nowMs + 60 * 60_000L),
        "Besok 08:00" to tomorrowMorningMs
    )
    var selectedTimeMs by remember { mutableStateOf(presets.first().second) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = LNTheme.shapes.sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = spacing.xl, vertical = spacing.base),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ScheduleSend, contentDescription = null, tint = colors.iconPrimary)
                Text("Jadwalkan Pesan", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            }

            OutlinedTextField(
                value = messageBody,
                onValueChange = { messageBody = it },
                placeholder = { Text("Tulis pesan yang ingin dijadwalkan...", color = colors.textMuted) },
                maxLines = 3,
                shape = LNTheme.shapes.input,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.elevated,
                    unfocusedContainerColor = colors.elevated,
                    focusedBorderColor = colors.primaryEnd,
                    unfocusedBorderColor = colors.outline,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.take(2).forEach { (label, ms) ->
                    val active = selectedTimeMs == ms
                    OutlinedButton(
                        onClick = { selectedTimeMs = ms },
                        shape = LNTheme.shapes.pill,
                        border = BorderStroke(1.dp, if (active) colors.primaryEnd else colors.outline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label, color = if (active) colors.primaryEnd else colors.textSecondary)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.drop(2).forEach { (label, ms) ->
                    val active = selectedTimeMs == ms
                    OutlinedButton(
                        onClick = { selectedTimeMs = ms },
                        shape = LNTheme.shapes.pill,
                        border = BorderStroke(1.dp, if (active) colors.primaryEnd else colors.outline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label, color = if (active) colors.primaryEnd else colors.textSecondary)
                    }
                }
            }

            GradientPillButton(
                text = "Simpan Jadwal",
                enabled = messageBody.isNotBlank(),
                onClick = { onSchedule(messageBody, selectedTimeMs) }
            )

            if (pendingList.isNotEmpty()) {
                HorizontalDivider(color = colors.outline)
                Text(
                    text = "Antrean Terjadwal (${pendingList.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primaryEnd
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(pendingList, key = { it.id }) { item ->
                        Surface(
                            color = colors.elevated,
                            shape = LNTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${TimeFormatters.formatChatListTime(item.sendAt)} • ${TimeFormatters.formatBubbleTime(item.sendAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                                IconButton(onClick = { onCancelScheduled(item.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Batalkan jadwal", tint = colors.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
