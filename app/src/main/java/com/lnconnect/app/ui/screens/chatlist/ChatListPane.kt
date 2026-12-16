package com.lnconnect.app.ui.screens.chatlist

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.ws.SocketState
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.components.LNTextField
import com.lnconnect.app.ui.components.MessageStatusTick
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.TypingDotsIndicator
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatListPane(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenChat: (String) -> Unit,
    onShowSnackbar: (String) -> Unit,
    viewModel: ChatListViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            onShowSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Multi-select contextual action bar OR Search + Socket Pill
        AnimatedVisibility(visible = uiState.selectedIds.isNotEmpty()) {
            Surface(
                color = colors.elevated,
                shape = LNTheme.shapes.medium,
                border = BorderStroke(1.dp, colors.glassBorderBrush),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.base, vertical = spacing.xs)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = viewModel::clearSelection) {
                            Icon(Icons.Rounded.Close, contentDescription = "Batal pilih", tint = colors.textPrimary)
                        }
                        Text(
                            text = "${uiState.selectedIds.size} dipilih",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    Row {
                        IconButton(onClick = viewModel::batchPinSelected) {
                            Icon(Icons.Rounded.PushPin, contentDescription = "Sematkan", tint = colors.primaryEnd)
                        }
                        IconButton(onClick = viewModel::batchMuteSelected) {
                            Icon(Icons.Rounded.NotificationsOff, contentDescription = "Bisukan", tint = colors.textSecondary)
                        }
                        IconButton(onClick = viewModel::batchArchiveSelected) {
                            Icon(Icons.Rounded.Archive, contentDescription = "Arsipkan", tint = colors.textSecondary)
                        }
                        IconButton(onClick = viewModel::batchDeleteSelected) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = colors.danger)
                        }
                    }
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            placeholder = { Text("Cari chat atau pesan...", color = colors.textMuted) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary)
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian", tint = colors.textSecondary)
                    }
                }
            },
            singleLine = true,
            shape = LNTheme.shapes.pill,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface.copy(alpha = 0.85f),
                unfocusedContainerColor = colors.surface.copy(alpha = 0.7f),
                focusedBorderColor = colors.primaryEnd.copy(alpha = 0.7f),
                unfocusedBorderColor = colors.outline,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.base, vertical = spacing.xs)
                .testTag("chat_search_input")
        )

        // Filter Chips + Group & Starred shortcuts
        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = spacing.xs),
            contentPadding = PaddingValues(horizontal = spacing.base),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(
                listOf(
                    ChatFilter.ALL to "Semua",
                    ChatFilter.UNREAD to "Belum Dibaca",
                    ChatFilter.ARCHIVED to "Diarsipkan (${uiState.archivedCount})"
                )
            ) { (filter, label) ->
                val selected = uiState.filter == filter
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setFilter(filter) },
                    label = {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryStart.copy(alpha = 0.24f),
                        selectedLabelColor = colors.textPrimary,
                        containerColor = colors.surface.copy(alpha = 0.65f),
                        labelColor = colors.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = colors.outline,
                        selectedBorderColor = colors.primaryEnd
                    )
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { viewModel.openCreateGroupSheet(true) },
                    label = { Text("Grup Baru", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Rounded.GroupAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colors.primaryEnd
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surface.copy(alpha = 0.65f),
                        labelColor = colors.textPrimary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = colors.outline
                    ),
                    modifier = Modifier.testTag("chip_create_group")
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { viewModel.openStarredSheet(true) },
                    label = { Text("Berbintang", style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Rounded.Star,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Color(0xFFFFC107)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surface.copy(alpha = 0.65f),
                        labelColor = colors.textPrimary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = colors.outline
                    ),
                    modifier = Modifier.testTag("chip_starred_messages")
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.socketState != SocketState.Connected || uiState.outboxCount > 0,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            Surface(
                color = colors.elevated.copy(alpha = 0.85f),
                shape = LNTheme.shapes.pill,
                border = BorderStroke(1.dp, colors.outline),
                modifier = Modifier
                    .padding(horizontal = spacing.base, vertical = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val dotColor = when (uiState.socketState) {
                        SocketState.Connected -> colors.online
                        SocketState.Connecting -> colors.warning
                        SocketState.Disconnected -> colors.danger
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    val statusText = when {
                        uiState.outboxCount > 0 -> "${uiState.outboxCount} pesan menunggu koneksi..."
                        uiState.socketState == SocketState.Connecting -> "Menyambungkan realtime..."
                        else -> "Mode offline — chat tersimpan tetap tersedia"
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            AnimatedContent(
                targetState = uiState.chats.isEmpty() && uiState.messageHits.isEmpty(),
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                },
                label = "chat_list_content"
            ) { isEmpty ->
                if (isEmpty) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(spacing.xl),
                        contentAlignment = Alignment.Center
                    ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryBrush),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(Modifier.height(spacing.base))
                            Text(
                                text = when (uiState.filter) {
                                    ChatFilter.ARCHIVED -> "Belum Ada Chat Diarsipkan"
                                    ChatFilter.UNREAD -> "Semua Pesan Sudah Dibaca"
                                    ChatFilter.ALL -> if (uiState.searchQuery.isNotBlank()) "Tidak Ada Hasil" else "Mulai Percakapan Pertamamu"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(spacing.xs))
                            Text(
                                text = "Cari teman berdasarkan username untuk langsung mengirim pesan realtime.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            Spacer(Modifier.height(spacing.lg))
                            GradientPillButton(
                                text = "Mulai Chat Baru",
                                onClick = { viewModel.openNewChatSheet(true) },
                                modifier = Modifier.testTag("empty_new_chat_button")
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = spacing.base,
                        end = spacing.base,
                        top = spacing.xs,
                        bottom = 110.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.chats, key = { it.id }) { chat ->
                        Box(modifier = Modifier.animateItem(fadeInSpec = tween(180), placementSpec = AppMotion.standardSpring())) {
                            SwipeableChatRow(
                                chat = chat,
                                isSelected = uiState.selectedIds.contains(chat.id),
                                isMultiSelectActive = uiState.selectedIds.isNotEmpty(),
                                currentUserId = uiState.currentUserId,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                onClick = {
                                    if (uiState.selectedIds.isNotEmpty()) {
                                        viewModel.toggleSelect(chat.id)
                                    } else {
                                        onOpenChat(chat.id)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleSelect(chat.id)
                                },
                                onSwipeArchive = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleArchive(chat)
                                },
                                onSwipeMute = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleMute(chat)
                                }
                            )
                        }
                    }

                    if (uiState.messageHits.isNotEmpty()) {
                        item(key = "header_hits") {
                            Text(
                                text = "Pesan Ditemukan",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primaryEnd,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                            )
                        }
                        items(uiState.messageHits, key = { "hit_${it.id}" }) { hit ->
                            Surface(
                                onClick = { onOpenChat(hit.chatId) },
                                shape = LNTheme.shapes.medium,
                                color = colors.surface.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, colors.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = hit.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = TimeFormatters.formatChatListTime(hit.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = hit.body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary,
                                        maxLines = 2,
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
    }

    if (uiState.showNewChatSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.openNewChatSheet(false) },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = LNTheme.shapes.sheet
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = spacing.xl, vertical = spacing.base)
            ) {
                Text(
                    text = "Mulai Chat Baru",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(spacing.xs))
                Text(
                    text = "Cari pengguna LNConnect berdasarkan username atau nama tampilan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(spacing.base))

                LNTextField(
                    value = uiState.newChatQuery,
                    onValueChange = viewModel::onNewChatQueryChange,
                    label = "Cari username atau nama...",
                    errorMessage = uiState.newChatError,
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary)
                    },
                    modifier = Modifier.testTag("new_chat_search_input")
                )

                Spacer(Modifier.height(spacing.md))

                if (uiState.newChatSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.primaryEnd, modifier = Modifier.size(28.dp))
                    }
                } else if (uiState.newChatResults.isEmpty() && uiState.newChatQuery.isNotBlank()) {
                    Text(
                        text = "Tidak ada pengguna yang cocok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.newChatResults, key = { it.id }) { peer ->
                            Surface(
                                onClick = { viewModel.startDm(peer, onOpenChat) },
                                shape = LNTheme.shapes.medium,
                                color = colors.elevated.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, colors.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("peer_user_${peer.username}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = peer.displayName,
                                        avatarKey = peer.avatarKey,
                                        size = 44.dp,
                                        isOnline = peer.online
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peer.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "@${peer.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.primaryEnd
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showCreateGroupSheet) {
        com.lnconnect.app.ui.screens.chatroom.CreateGroupSheet(
            searchQuery = uiState.newChatQuery,
            searchResults = uiState.newChatResults,
            isSearching = uiState.newChatSearching,
            errorMessage = uiState.newChatError,
            onQueryChange = viewModel::onNewChatQueryChange,
            onDismiss = { viewModel.openCreateGroupSheet(false) },
            onCreateGroup = { title, ids ->
                viewModel.createGroup(title, ids, onOpenChat)
            }
        )
    }

    if (uiState.showStarredSheet) {
        com.lnconnect.app.ui.screens.chatroom.StarredMessagesSheet(
            stars = uiState.starredMessages,
            isLoading = uiState.isLoadingStars,
            onOpenChat = onOpenChat,
            onDismiss = { viewModel.openStarredSheet(false) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun SwipeableChatRow(
    chat: ChatEntity,
    isSelected: Boolean,
    isMultiSelectActive: Boolean,
    currentUserId: String,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeArchive: () -> Unit,
    onSwipeMute: () -> Unit
) {
    val colors = LNTheme.colors
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onSwipeArchive()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onSwipeMute()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isMultiSelectActive,
        enableDismissFromEndToStart = !isMultiSelectActive,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (dir) {
                    SwipeToDismissBoxValue.StartToEnd -> colors.primaryStart.copy(alpha = 0.28f)
                    SwipeToDismissBoxValue.EndToStart -> colors.warning.copy(alpha = 0.24f)
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                animationSpec = tween(160),
                label = "swipe_bg"
            )
            val iconScale by animateFloatAsState(
                targetValue = if (dir == SwipeToDismissBoxValue.Settled) 0.75f else 1.12f,
                animationSpec = AppMotion.snappySpring(),
                label = "swipe_icon_scale"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(LNTheme.shapes.medium)
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                }
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.scale(iconScale)
                    ) {
                        Icon(
                            imageVector = if (chat.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = colors.primaryEnd
                        )
                        Text(
                            text = if (chat.archived) "Buka Arsip" else "Arsipkan",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primaryEnd
                        )
                    }
                } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.scale(iconScale)
                    ) {
                        Text(
                            text = if (chat.muted) "Bunyikan" else "Bisukan",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.warning
                        )
                        Icon(
                            imageVector = Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = colors.warning
                        )
                    }
                }
            }
        }
    ) {
        val cardColor by animateColorAsState(
            targetValue = when {
                isSelected -> colors.primaryStart.copy(alpha = 0.22f)
                chat.pinned -> colors.elevated.copy(alpha = 0.92f)
                else -> colors.surface.copy(alpha = 0.88f)
            },
            animationSpec = tween(180),
            label = "chat_row_bg"
        )
        val borderColor by animateColorAsState(
            targetValue = if (isSelected) colors.primaryEnd else colors.outline,
            animationSpec = tween(180),
            label = "chat_row_border"
        )
        Surface(
            shape = LNTheme.shapes.medium,
            color = cardColor,
            border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = borderColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(LNTheme.shapes.medium)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .testTag("chat_item_${chat.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                with(sharedTransitionScope) {
                    UserAvatar(
                        name = chat.title,
                        avatarKey = chat.peerAvatarKey,
                        size = 52.dp,
                        isOnline = chat.peerOnline,
                        modifier = Modifier.sharedElement(
                            state = rememberSharedContentState(key = "avatar_${chat.id}"),
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = chat.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (chat.pinned) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = "Disematkan",
                                    tint = colors.primaryEnd,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            if (chat.muted) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsOff,
                                    contentDescription = "Dibisukan",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Text(
                            text = TimeFormatters.formatChatListTime(chat.lastMessageTime),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (chat.unreadCount > 0) colors.primaryEnd else colors.textMuted
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (chat.typingLabel != null) {
                                TypingDotsIndicator(dotColor = colors.primaryEnd)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = chat.typingLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.primaryEnd,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            } else if (chat.draftText.isNotBlank()) {
                                Text(
                                    text = "Draf: ${chat.draftText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                if (chat.lastMessageSenderId == currentUserId && chat.lastMessageStatus != null) {
                                    MessageStatusTick(statusName = chat.lastMessageStatus)
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = chat.lastMessageText ?: "Belum ada pesan",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (chat.unreadCount > 0) colors.textPrimary else colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (chat.unreadCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.primaryBrush)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
