package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.api.ReactionSummaryDto
import com.lnconnect.app.data.db.MessageDeliveryStatus
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.media.LinkPreviewData
import com.lnconnect.app.data.media.LinkPreviewHelper
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.VoicePlaybackState
import com.lnconnect.app.ui.components.ChatBubbleContainer
import com.lnconnect.app.ui.components.MessageStatusTick
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SwipeToReplyBubble(
    message: MessageEntity,
    isGroupChat: Boolean,
    meta: MediaMeta?,
    replyTarget: MessageEntity? = null,
    replyTargetMeta: MediaMeta? = null,
    reactions: List<ReactionSummaryDto>,
    playbackState: VoicePlaybackState,
    isOutgoing: Boolean,
    isHighlighted: Boolean,
    showTail: Boolean = true,
    isGroupedTop: Boolean = false,
    isGroupedBottom: Boolean = false,
    onSwipeReply: () -> Unit,
    onLongPress: () -> Unit,
    onStickerClick: () -> Unit = {},
    onReactEmoji: (String) -> Unit,
    onClickReplyQuote: (String) -> Unit,
    onRetryFailed: () -> Unit,
    onOpenMedia: (MessageEntity) -> Unit,
    onToggleVoice: (MessageEntity) -> Unit,
    onSeekVoice: (String, Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenDocument: (MessageEntity) -> Unit,
    onDownloadDocument: (MessageEntity) -> Unit,
    onOpenWebLink: (String) -> Unit,
    onPlayVideoLink: (LinkPreviewData) -> Unit
) {
    val colors = LNTheme.colors
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    val highlightColor by animateColorAsState(
        targetValue = if (isHighlighted) colors.primaryEnd.copy(alpha = 0.24f) else Color.Transparent,
        animationSpec = tween(260),
        label = "msg_highlight"
    )

    val isSticker = message.type == "image" && meta?.isSticker == true && message.deletedAt == null
    val isFailed = message.status == MessageDeliveryStatus.FAILED.name

    // Foto, video, dan catatan video tampil bersih (tanpa bubble/frame hijau-putih).
    val isVideoNoteMessage = message.type == "video" && meta?.isVideoNote == true
    val isCleanMedia = !isSticker &&
        message.deletedAt == null &&
        !message.viewOnce &&
        (message.type == "image" || message.type == "video")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LNTheme.shapes.small)
            .background(highlightColor)
            .pointerInput(message.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        triggered = false
                        scope.launch { dragOffset.animateTo(0f, AppMotion.standardSpring()) }
                    },
                    onDragCancel = {
                        triggered = false
                        scope.launch { dragOffset.animateTo(0f, AppMotion.standardSpring()) }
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
                tint = colors.iconPrimary.copy(alpha = (dragOffset.value / 92f).coerceIn(0f, 1f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .size(20.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .holdToSelect(onLongPress),
            horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
        ) {
            if (message.type == "call" && message.deletedAt == null) {
                ChatBubbleContainer(
                    isOutgoing = isOutgoing,
                    showTail = showTail,
                    isGroupedTop = isGroupedTop,
                    isGroupedBottom = isGroupedBottom,
                    modifier = Modifier.widthIn(max = 280.dp).testTag("call_bubble_${message.id}")
                ) {
                    CallLogContent(message, isOutgoing)
                }
            } else if (message.type == "text" && message.deletedAt == null && message.replyToId == null &&
                !isFailed && message.body.trim().let { LinkPreviewHelper.extractFirstUrl(it) == it }
            ) {
                // Link saja: kartu tampil bersih tanpa bubble, seperti foto/video
                Column(
                    horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .width(260.dp)
                        .testTag("message_bubble_${message.id}")
                ) {
                    if (isGroupChat && !isOutgoing && !isGroupedTop) {
                        MediaInfoPill(text = message.senderName, bold = true)
                    }
                    if (message.forwarded) {
                        MediaInfoPill(text = "Diteruskan", italic = true)
                    }
                    MessageLinkPreviewCard(
                        url = message.body.trim(),
                        isOutgoing = false,
                        onOpenWebLink = onOpenWebLink,
                        onPlayVideoLink = onPlayVideoLink
                    )
                    MediaTimePill(
                        message = message,
                        isOutgoing = isOutgoing,
                        isFailed = false,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else if (isSticker) {
                // True borderless sticker rendering directly on wallpaper (no bubble container)
                val stickerModel: Any? = when {
                    !message.localMediaPath.isNullOrBlank() && File(message.localMediaPath).exists() ->
                        File(message.localMediaPath)
                    !message.mediaKey.isNullOrBlank() ->
                        MediaHelper.buildMediaRequestUrl(message.mediaKey)
                    else -> null
                }

                Column(
                    horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .combinedClickable(
                            onClick = { if (isFailed) onRetryFailed() else onStickerClick() },
                            onLongClick = onLongPress
                        )
                        .testTag("sticker_bubble_${message.id}")
                ) {
                    if (isGroupChat && !isOutgoing && !isGroupedTop) {
                        Surface(
                            color = colors.surface.copy(alpha = 0.85f),
                            shape = LNTheme.shapes.pill,
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Text(
                                text = message.senderName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.iconSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (message.replyToId != null && message.deletedAt == null) {
                        Surface(
                            color = colors.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .widthIn(max = 260.dp)
                                .padding(bottom = 4.dp)
                                .clickable { onClickReplyQuote(message.replyToId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = message.replyToSender ?: replyTarget?.senderName ?: "Pesan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primaryEnd,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = replyPreviewText(replyTarget, replyTargetMeta, message.replyToBody),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                ReplyThumbnail(replyTarget, replyTargetMeta)
                            }
                        }
                    }

                    if (stickerModel != null) {
                        AsyncImage(
                            model = stickerModel,
                            contentDescription = "Stiker",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(152.dp)
                        )
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.42f),
                        shape = LNTheme.shapes.pill,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (message.isStarred) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "Berbintang",
                                    tint = colors.accent,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            if (isFailed) {
                                Text(
                                    text = "Ketuk ulangi • ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFCA5A5)
                                )
                            }
                            Text(
                                text = TimeFormatters.formatBubbleTime(message.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f)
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
            } else if (isCleanMedia) {
                Column(
                    horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .combinedClickable(
                            onClick = { if (isFailed) onRetryFailed() },
                            onLongClick = onLongPress
                        )
                        .testTag("message_bubble_${message.id}")
                ) {
                    if (isGroupChat && !isOutgoing && !isGroupedTop) {
                        MediaInfoPill(text = message.senderName, bold = true)
                    }
                    if (message.forwarded) {
                        MediaInfoPill(text = "Diteruskan", italic = true)
                    }
                    if (message.replyToId != null && message.deletedAt == null) {
                        Surface(
                            color = colors.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .widthIn(max = 260.dp)
                                .padding(bottom = 4.dp)
                                .clickable { onClickReplyQuote(message.replyToId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = message.replyToSender ?: replyTarget?.senderName ?: "Pesan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primaryEnd,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = replyPreviewText(replyTarget, replyTargetMeta, message.replyToBody),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                ReplyThumbnail(replyTarget, replyTargetMeta)
                            }
                        }
                    }

                    // Media murni (tanpa container bubble)
                    Box(modifier = if (isVideoNoteMessage) Modifier else Modifier.width(260.dp)) {
                        MessageMediaContent(
                            message = message,
                            meta = meta,
                            isOutgoing = isOutgoing,
                            playbackState = playbackState,
                            onOpenImage = onOpenMedia,
                            onOpenVideo = onOpenMedia,
                            onToggleVoice = onToggleVoice,
                            onSeekVoice = onSeekVoice,
                            onCycleSpeed = onCycleSpeed,
                            onOpenDocument = onOpenDocument,
                            onDownloadDocument = onDownloadDocument
                        )
                        if (!isVideoNoteMessage) {
                            MediaTimePill(
                                message = message,
                                isOutgoing = isOutgoing,
                                isFailed = isFailed,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            )
                        }
                    }

                    if (isVideoNoteMessage) {
                        MediaTimePill(
                            message = message,
                            isOutgoing = isOutgoing,
                            isFailed = isFailed,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    if (message.body.isNotBlank()) {
                        ChatBubbleContainer(
                            isOutgoing = isOutgoing,
                            showTail = false,
                            isGroupedTop = true,
                            isGroupedBottom = false,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .widthIn(max = 280.dp)
                        ) {
                            Text(
                                text = message.body,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isOutgoing) Color.White else colors.textPrimary
                            )
                        }
                    }
                }
            } else {
                ChatBubbleContainer(
                    isOutgoing = isOutgoing,
                    showTail = showTail,
                    isGroupedTop = isGroupedTop,
                    isGroupedBottom = isGroupedBottom,
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .combinedClickable(
                            onClick = { if (isFailed) onRetryFailed() },
                            onLongClick = onLongPress
                        )
                        .testTag("message_bubble_${message.id}")
                ) {
                    Column {
                        if (isGroupChat && !isOutgoing && !isGroupedTop) {
                            Text(
                                text = message.senderName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.iconSecondary,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }

                        if (message.forwarded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(bottom = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Forward,
                                    contentDescription = null,
                                    tint = if (isOutgoing) Color.White.copy(alpha = 0.78f) else colors.textMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Diteruskan",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontStyle = FontStyle.Italic,
                                    color = if (isOutgoing) Color.White.copy(alpha = 0.78f) else colors.textMuted
                                )
                            }
                        }

                        if (message.replyToId != null && message.deletedAt == null) {
                            Surface(
                                color = if (isOutgoing) Color.Black.copy(alpha = 0.2f) else colors.surface.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clickable { onClickReplyQuote(message.replyToId) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = message.replyToSender ?: replyTarget?.senderName ?: "Pesan",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOutgoing) Color.White else colors.primaryEnd,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = replyPreviewText(replyTarget, replyTargetMeta, message.replyToBody),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isOutgoing) Color.White.copy(alpha = 0.85f) else colors.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    ReplyThumbnail(replyTarget, replyTargetMeta)
                                }
                            }
                        }

                        if (message.type != "text") {
                            MessageMediaContent(
                                message = message,
                                meta = meta,
                                isOutgoing = isOutgoing,
                                playbackState = playbackState,
                                onOpenImage = onOpenMedia,
                                onOpenVideo = onOpenMedia,
                                onToggleVoice = onToggleVoice,
                                onSeekVoice = onSeekVoice,
                                onCycleSpeed = onCycleSpeed,
                                onOpenDocument = onOpenDocument,
                                onDownloadDocument = onDownloadDocument
                            )
                        }

                        val detectedUrl = remember(message.body, message.deletedAt) {
                            if (message.deletedAt == null && message.body.isNotBlank()) {
                                LinkPreviewHelper.extractFirstUrl(message.body)
                            } else null
                        }
                        if (detectedUrl != null) {
                            MessageLinkPreviewCard(
                                url = detectedUrl,
                                isOutgoing = isOutgoing,
                                onOpenWebLink = onOpenWebLink,
                                onPlayVideoLink = onPlayVideoLink
                            )
                        }
                        if (message.body.isNotBlank()) {
                            Text(
                                text = message.body,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isOutgoing) Color.White else colors.textPrimary
                            )
                        }

                        Spacer(Modifier.height(3.dp))

                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (message.isPinned) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = "Disematkan",
                                    tint = if (isOutgoing) Color.White.copy(alpha = 0.8f) else colors.iconSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            if (message.isStarred) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "Berbintang",
                                    tint = if (isOutgoing) Color.White else colors.accent,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            if (message.editedAt != null) {
                                Text(
                                    text = "diedit",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontStyle = FontStyle.Italic,
                                    color = if (isOutgoing) Color.White.copy(alpha = 0.72f) else colors.textMuted
                                )
                            }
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

            if (reactions.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    reactions.forEach { reaction ->
                        Surface(
                            onClick = { onReactEmoji(reaction.emoji) },
                            shape = LNTheme.shapes.pill,
                            color = if (reaction.byMe) colors.primaryStart.copy(alpha = 0.28f) else colors.elevated,
                            border = BorderStroke(
                                1.dp,
                                if (reaction.byMe) colors.primaryEnd else colors.outline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(text = reaction.emoji, fontSize = 13.sp)
                                if (reaction.count > 1) {
                                    Text(
                                        text = reaction.count.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textPrimary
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


@Composable
private fun MediaInfoPill(
    text: String,
    bold: Boolean = false,
    italic: Boolean = false
) {
    val colors = LNTheme.colors
    Surface(
        color = colors.surface.copy(alpha = 0.85f),
        shape = LNTheme.shapes.pill,
        modifier = Modifier.padding(bottom = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            color = colors.iconSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** Jam + centang status di atas media bersih (pill gelap transparan, bukan bubble). */
@Composable
private fun MediaTimePill(
    message: MessageEntity,
    isOutgoing: Boolean,
    isFailed: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    Surface(
        color = Color.Black.copy(alpha = 0.45f),
        shape = LNTheme.shapes.pill,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (message.isStarred) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Berbintang",
                    tint = colors.accent,
                    modifier = Modifier.size(11.dp)
                )
            }
            if (isFailed) {
                Text(
                    text = "Ketuk ulangi • ",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFCA5A5)
                )
            }
            Text(
                text = TimeFormatters.formatBubbleTime(message.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.92f)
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
