package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import com.lnconnect.app.data.db.MessageDeliveryStatus
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.ws.SocketState
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.ChatBubbleContainer
import com.lnconnect.app.ui.components.MessageStatusTick
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.TypingDotsIndicator
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private val QuickEmojis = listOf(
    "😀", "😂", "🥰", "😍", "🤩", "😎", "🥳", "🙌",
    "👍", "🔥", "❤️", "✨", "🎉", "🙏", "🤝", "💯",
    "😅", "🤔", "😢", "😮", "🚀", "☕", "💬", "📞"
)

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
fun ChatRoomScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    viewModel: ChatRoomViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showEmojiDrawer by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onResumeRoom()
                Lifecycle.Event.ON_PAUSE -> viewModel.onPauseRoom()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onPauseRoom()
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }

    // Trigger pagination when nearing the oldest loaded message
    val shouldLoadOlder by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            uiState.messages.isNotEmpty() && lastVisible >= uiState.messages.size - 5
        }
    }
    LaunchedEffect(shouldLoadOlder) {
        if (shouldLoadOlder && uiState.hasMoreOlder && !uiState.isLoadingOlder) {
            viewModel.loadOlderMessages()
        }
    }

    // Auto-scroll to newest when user sends a message
    LaunchedEffect(uiState.messages.firstOrNull()?.id) {
        if (listState.firstVisibleItemIndex <= 2 && uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    AuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Surface(
                    color = colors.surface.copy(alpha = 0.88f),
                    tonalElevation = 4.dp,
                    border = BorderStroke(0.5.dp, colors.outline)
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("chatroom_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = colors.textPrimary
                                )
                            }

                            val chat = uiState.chat
                            with(sharedTransitionScope) {
                                UserAvatar(
                                    name = chat?.title ?: "Chat",
                                    size = 42.dp,
                                    isOnline = chat?.peerOnline == true,
                                    modifier = Modifier.sharedElement(
                                        state = rememberSharedContentState(key = "avatar_${uiState.chatId}"),
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                                )
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chat?.title ?: "Memuat...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (chat?.typingLabel != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TypingDotsIndicator(dotColor = colors.primaryEnd)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = chat.typingLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.primaryEnd
                                        )
                                    }
                                } else {
                                    val subtitle = if (chat != null) {
                                        TimeFormatters.formatLastSeen(chat.peerOnline, chat.peerLastSeen)
                                    } else ""
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (chat?.peerOnline == true) colors.online else colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = !uiState.isNetworkAvailable || uiState.socketState != SocketState.Connected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.elevated)
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (!uiState.isNetworkAvailable) {
                                        "Offline — pesan yang dikirim akan masuk antrean otomatis"
                                    } else {
                                        "Menyinkronkan koneksi realtime..."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.warning
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.messages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(spacing.xl),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = colors.glassBackground,
                                shape = LNTheme.shapes.card,
                                border = BorderStroke(1.dp, colors.glassBorderBrush)
                            ) {
                                Column(
                                    modifier = Modifier.padding(spacing.xl),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Belum ada pesan",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Kirim sapaan pertamamu sekarang!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        val zone = remember { ZoneId.systemDefault() }
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = uiState.messages,
                                key = { _, msg -> msg.id }
                            ) { index, msg ->
                                val isOutgoing = msg.senderId == uiState.currentUserId
                                val msgDate = Instant.ofEpochMilli(msg.createdAt).atZone(zone).toLocalDate()
                                val olderMsg = uiState.messages.getOrNull(index + 1)
                                val olderDate = olderMsg?.let {
                                    Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()
                                }
                                val showDateHeader = olderMsg == null || msgDate != olderDate

                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (showDateHeader) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                color = colors.elevated.copy(alpha = 0.85f),
                                                shape = LNTheme.shapes.pill,
                                                border = BorderStroke(1.dp, colors.outline)
                                            ) {
                                                Text(
                                                    text = TimeFormatters.formatDateSeparator(msg.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textSecondary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }

                                    SwipeToReplyBubble(
                                        message = msg,
                                        isOutgoing = isOutgoing,
                                        isHighlighted = uiState.highlightedMessageId == msg.id,
                                        onSwipeReply = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.setReplyTo(msg)
                                        },
                                        onClickReplyQuote = { targetId ->
                                            val targetIdx = uiState.messages.indexOfFirst { it.id == targetId }
                                            if (targetIdx >= 0) {
                                                scope.launch {
                                                    listState.animateScrollToItem(targetIdx)
                                                    viewModel.highlightMessageTemporarily(targetId)
                                                }
                                            }
                                        },
                                        onRetryFailed = { viewModel.retryMessage(msg.id) }
                                    )
                                }
                            }

                            if (uiState.isLoadingOlder) {
                                item(key = "loading_older") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = colors.primaryEnd,
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Scroll-to-bottom floating button
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showScrollToBottom,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 12.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = { scope.launch { listState.animateScrollToItem(0) } },
                            containerColor = colors.elevated,
                            contentColor = colors.primaryEnd,
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Ke bawah")
                        }
                    }
                }

                // Reply preview banner
                AnimatedVisibility(
                    visible = uiState.replyTo != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val reply = uiState.replyTo
                    if (reply != null) {
                        Surface(
                            color = colors.elevated,
                            border = BorderStroke(1.dp, colors.glassBorderBrush),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = LNTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(32.dp)
                                        .background(colors.primaryBrush, CircleShape)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Membalas ${reply.senderName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.primaryEnd
                                    )
                                    Text(
                                        text = reply.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { viewModel.setReplyTo(null) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Batal balas", tint = colors.textSecondary)
                                }
                            }
                        }
                    }
                }

                // Input Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = viewModel::onInputChange,
                        placeholder = { Text("Tulis pesan...", color = colors.textMuted) },
                        leadingIcon = {
                            IconButton(onClick = { showEmojiDrawer = !showEmojiDrawer }) {
                                Icon(
                                    imageVector = if (showEmojiDrawer) Icons.Rounded.Keyboard else Icons.Rounded.EmojiEmotions,
                                    contentDescription = "Emoji",
                                    tint = colors.primaryEnd
                                )
                            }
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.sendMessage()
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface.copy(alpha = 0.92f),
                            unfocusedContainerColor = colors.surface.copy(alpha = 0.85f),
                            focusedBorderColor = colors.primaryEnd.copy(alpha = 0.7f),
                            unfocusedBorderColor = colors.outline,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chatroom_message_input")
                    )

                    Spacer(Modifier.width(8.dp))

                    val canSend = uiState.inputText.isNotBlank()
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(
                                brush = if (canSend) {
                                    colors.primaryBrush
                                } else {
                                    androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(colors.elevated, colors.elevated)
                                    )
                                }
                            )
                            .clickable(enabled = canSend) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.sendMessage()
                            }
                            .testTag("chatroom_send_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Kirim pesan",
                            tint = if (canSend) Color.White else colors.textMuted
                        )
                    }
                }

                AnimatedVisibility(visible = showEmojiDrawer) {
                    Surface(
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickEmojis.forEach { emoji ->
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.appendEmoji(emoji)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 24.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeToReplyBubble(
    message: MessageEntity,
    isOutgoing: Boolean,
    isHighlighted: Boolean,
    onSwipeReply: () -> Unit,
    onClickReplyQuote: (String) -> Unit,
    onRetryFailed: () -> Unit
) {
    val colors = LNTheme.colors
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    val highlightColor by animateColorAsState(
        targetValue = if (isHighlighted) colors.primaryEnd.copy(alpha = 0.22f) else Color.Transparent,
        animationSpec = tween(260),
        label = "msg_highlight"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LNTheme.shapes.small)
            .background(highlightColor)
            .pointerInput(message.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        triggered = false
                        scope.launch {
                            dragOffset.animateTo(0f, AppMotion.standardSpring())
                        }
                    },
                    onDragCancel = {
                        triggered = false
                        scope.launch {
                            dragOffset.animateTo(0f, AppMotion.standardSpring())
                        }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (dragOffset.value + dragAmount).coerceIn(0f, 130f)
                        scope.launch { dragOffset.snapTo(next) }
                        if (!triggered && next >= 92f) {
                            triggered = true
                            onSwipeReply()
                        }
                    }
                )
            }
    ) {
        if (dragOffset.value > 12f) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Reply,
                contentDescription = null,
                tint = colors.primaryEnd.copy(alpha = (dragOffset.value / 92f).coerceIn(0f, 1f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .size(20.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) },
            contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            val isFailed = message.status == MessageDeliveryStatus.FAILED.name
            ChatBubbleContainer(
                isOutgoing = isOutgoing,
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .then(
                        if (isFailed) {
                            Modifier.clickable { onRetryFailed() }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("message_bubble_${message.id}")
            ) {
                Column {
                    if (message.replyToId != null && !message.replyToBody.isNullOrBlank()) {
                        Surface(
                            color = if (isOutgoing) Color.Black.copy(alpha = 0.2f) else colors.surface.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clickable { onClickReplyQuote(message.replyToId) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = message.replyToSender ?: "Pesan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOutgoing) Color.White else colors.primaryEnd,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = message.replyToBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOutgoing) Color.White.copy(alpha = 0.85f) else colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Text(
                        text = message.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isOutgoing) Color.White else colors.textPrimary
                    )

                    Spacer(Modifier.height(3.dp))

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isFailed) {
                            Text(
                                text = "Ketuk ulangi • ",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.danger
                            )
                        }
                        Text(
                            text = TimeFormatters.formatBubbleTime(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOutgoing) Color.White.copy(alpha = 0.8f) else colors.textMuted
                        )
                        if (isOutgoing) {
                            MessageStatusTick(
                                statusName = message.status,
                                onOutgoingBubble = true
                            )
                        }
                    }
                }
            }
        }
    }
}
