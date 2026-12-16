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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lnconnect.app.data.api.GroupDetailDto
import com.lnconnect.app.data.api.PeerUserDto
import com.lnconnect.app.data.api.StarredMessageDto
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.components.LNTextField
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.LNTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupSheet(
    searchQuery: String,
    searchResults: List<PeerUserDto>,
    isSearching: Boolean,
    errorMessage: String?,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onCreateGroup: (String, List<String>) -> Unit,
    initialMembers: List<PeerUserDto> = emptyList()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    val pickedUsers = remember { mutableStateListOf<PeerUserDto>().apply { addAll(initialMembers) } }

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
            Text(
                text = "Buat Grup Baru",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            LNTextField(
                value = title,
                onValueChange = { title = it.take(64) },
                label = "Nama Grup",
                errorMessage = errorMessage
            )
            LNTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                label = "Cari anggota (@username)...",
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary)
                }
            )

            if (pickedUsers.isNotEmpty()) {
                Text(
                    text = "Anggota dipilih (${pickedUsers.size}): ${pickedUsers.joinToString { it.displayName }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryEnd,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSearching) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.primaryEnd, modifier = Modifier.size(24.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(searchResults, key = { it.id }) { peer ->
                        val selected = pickedUsers.any { it.id == peer.id }
                        Surface(
                            onClick = {
                                if (selected) pickedUsers.removeAll { it.id == peer.id }
                                else pickedUsers.add(peer)
                            },
                            shape = LNTheme.shapes.medium,
                            color = if (selected) colors.primaryStart.copy(alpha = 0.2f) else colors.elevated,
                            border = BorderStroke(1.dp, if (selected) colors.primaryEnd else colors.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(name = peer.displayName, avatarKey = peer.avatarKey, size = 40.dp, isOnline = peer.online)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                    Text("@${peer.username}", style = MaterialTheme.typography.bodySmall, color = colors.primaryEnd)
                                }
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) colors.iconPrimary else colors.textMuted
                                )
                            }
                        }
                    }
                }
            }

            GradientPillButton(
                text = "Buat Grup (${pickedUsers.size} Anggota)",
                enabled = title.trim().length >= 2 && pickedUsers.isNotEmpty(),
                onClick = { onCreateGroup(title.trim(), pickedUsers.map { it.id }) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoSheet(
    detail: GroupDetailDto?,
    currentUserId: String,
    isBusy: Boolean,
    memberSearchQuery: String,
    memberSearchResults: List<PeerUserDto>,
    onSearchMemberChange: (String) -> Unit,
    onAddMember: (String) -> Unit,
    onChangeAvatar: () -> Unit,
    onSaveTitle: (String) -> Unit,
    onOpenDisappearing: () -> Unit,
    onToggleAdmin: (String, String) -> Unit,
    onKickMember: (String) -> Unit,
    onLeaveGroup: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isAdmin = detail?.myRole == "admin"
    var editedTitle by remember(detail?.title) { mutableStateOf(detail?.title.orEmpty()) }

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
            if (detail == null) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.primaryEnd)
                }
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clickable(enabled = isAdmin && !isBusy) { onChangeAvatar() },
                    contentAlignment = Alignment.Center
                ) {
                    UserAvatar(
                        name = detail.title,
                        avatarKey = detail.avatarKey,
                        size = 60.dp,
                        showOnlineDot = false
                    )
                    if (isAdmin) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.iconPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Ganti foto grup", tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }
                }
                if (isAdmin) {
                    OutlinedTextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it.take(64) },
                        singleLine = true,
                        trailingIcon = {
                            if (editedTitle.trim() != detail.title && editedTitle.trim().length >= 2) {
                                IconButton(onClick = { onSaveTitle(editedTitle) }) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Simpan nama", tint = colors.online)
                                }
                            }
                        },
                        shape = LNTheme.shapes.input,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.elevated,
                            unfocusedContainerColor = colors.elevated,
                            focusedBorderColor = colors.primaryEnd,
                            unfocusedBorderColor = colors.outline,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(detail.title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Text("${detail.members.size} anggota", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
            }

            if (isAdmin) {
                Surface(
                    onClick = onOpenDisappearing,
                    color = colors.elevated,
                    shape = LNTheme.shapes.medium,
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = colors.iconPrimary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pesan Sementara", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                            val label = when (detail.disappearingSec) {
                                86_400 -> "24 Jam"
                                604_800 -> "7 Hari"
                                2_592_000 -> "30 Hari"
                                else -> "Mati"
                            }
                            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                    }
                }

                OutlinedTextField(
                    value = memberSearchQuery,
                    onValueChange = onSearchMemberChange,
                    placeholder = { Text("Tambah anggota (@username)...", color = colors.textMuted) },
                    leadingIcon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.iconPrimary) },
                    singleLine = true,
                    shape = LNTheme.shapes.pill,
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

                if (memberSearchResults.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(memberSearchResults, key = { it.id }) { peer ->
                            Surface(
                                onClick = { onAddMember(peer.id) },
                                color = colors.primaryStart.copy(alpha = 0.14f),
                                shape = LNTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${peer.displayName} (@${peer.username})", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                    Text("Tambah", style = MaterialTheme.typography.labelMedium, color = colors.primaryEnd, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outline)
            Text(
                text = "Anggota Grup (${detail.members.size})",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(detail.members, key = { it.id }) { member ->
                    Surface(
                        color = colors.elevated,
                        shape = LNTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(name = member.displayName, avatarKey = member.avatarKey, size = 38.dp, isOnline = member.online)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (member.id == currentUserId) "${member.displayName} (Kamu)" else member.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                                Text("@${member.username}", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            }
                            if (member.role == "admin") {
                                Surface(
                                    color = colors.primaryStart.copy(alpha = 0.22f),
                                    shape = LNTheme.shapes.pill
                                ) {
                                    Text(
                                        text = "Admin",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primaryEnd,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (isAdmin && member.id != currentUserId) {
                                IconButton(onClick = { onToggleAdmin(member.id, member.role) }) {
                                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Ubah peran", tint = colors.iconPrimary)
                                }
                                IconButton(onClick = { onKickMember(member.id) }) {
                                    Icon(Icons.Rounded.PersonRemove, contentDescription = "Keluarkan", tint = colors.danger)
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onLeaveGroup,
                shape = LNTheme.shapes.pill,
                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, tint = colors.danger)
                Spacer(Modifier.width(8.dp))
                Text("Keluar dari Grup", color = colors.danger, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredMessagesSheet(
    stars: List<StarredMessageDto>,
    isLoading: Boolean,
    onOpenChat: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Pesan Berbintang", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.primaryEnd)
                }
            } else if (stars.isEmpty()) {
                Text(
                    text = "Belum ada pesan berbintang. Tekan lama pesan untuk membintanginya.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(stars, key = { it.id }) { item ->
                        Surface(
                            onClick = {
                                onDismiss()
                                onOpenChat(item.chatId)
                            },
                            color = colors.elevated,
                            shape = LNTheme.shapes.medium,
                            border = BorderStroke(1.dp, colors.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        text = "${item.senderName} • ${item.chatTitle}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.primaryEnd,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = TimeFormatters.formatChatListTime(item.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = item.body.ifBlank { item.type },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
