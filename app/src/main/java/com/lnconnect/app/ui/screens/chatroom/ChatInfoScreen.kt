package com.lnconnect.app.ui.screens.chatroom

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.LNTheme
import java.io.File

private val LINK_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

private fun mediaModel(message: MessageEntity): Any? =
    message.localMediaPath?.let { File(it) }?.takeIf { it.exists() }
        ?: message.mediaKey?.let { MediaHelper.buildMediaRequestUrl(it) }

private fun disappearingLabel(sec: Int): String = when {
    sec <= 0 -> "Mati"
    sec >= 86_400 -> "${sec / 86_400} hari"
    sec >= 3_600 -> "${sec / 3_600} jam"
    else -> "${sec / 60} menit"
}

@Composable
fun ChatInfoScreen(
    chat: ChatEntity,
    messages: List<MessageEntity>,
    isLocked: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onCall: (isVideo: Boolean) -> Unit,
    onSearch: () -> Unit,
    onOpenMedia: (MessageEntity) -> Unit,
    onOpenDocument: (MessageEntity) -> Unit,
    parseMeta: (String?) -> MediaMeta?,
    onDisappearing: () -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onCreateGroup: () -> Unit,
    onGroupInfo: () -> Unit
) {
    val colors = LNTheme.colors
    val isGroup = chat.type == "group"
    var showLibrary by rememberSaveable { mutableStateOf(false) }

    val visible = remember(messages) { messages.filter { !it.viewOnce && it.deletedAt == null } }
    val media = remember(visible) {
        visible.filter {
            (it.type == "image" || it.type == "video") && parseMeta(it.mediaMetaJson)?.isSticker != true
        }
    }
    val links = remember(visible) {
        visible.flatMap { msg -> LINK_REGEX.findAll(msg.body).map { msg to it.value }.toList() }
    }
    val music = remember(visible) {
        visible.filter {
            val meta = parseMeta(it.mediaMetaJson)
            (it.type == "audio" && meta?.waveform.isNullOrEmpty()) ||
                (it.type == "file" && isMusicFile(meta?.fileName.orEmpty()))
        }
    }
    val docs = remember(visible) { visible.filter { it.type == "file" && it !in music } }

    BackHandler { if (showLibrary) showLibrary = false else onBack() }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Box {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(4.dp)
                ) {
                    IconButton(onClick = { if (showLibrary) showLibrary = false else onBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = colors.textPrimary)
                    }
                    Text(
                        text = if (showLibrary) "Media, tautan & dok" else "Info",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                }

                if (showLibrary) {
                    MediaLibrary(media, links, docs, music, onOpenMedia, onOpenDocument, parseMeta)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        UserAvatar(
                            name = chat.title,
                            avatarKey = chat.peerAvatarKey,
                            size = 120.dp,
                            showOnlineDot = false
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(chat.title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text(
                                text = if (isGroup) "${chat.memberCount} anggota"
                                else chat.peerUsername?.let { "@$it" }.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isGroup && chat.peerUserId != null) {
                                ActionTile(Icons.Rounded.Call, "Call", Modifier.weight(1f)) { onCall(false) }
                                ActionTile(Icons.Rounded.Videocam, "Video", Modifier.weight(1f)) { onCall(true) }
                            }
                            ActionTile(Icons.Rounded.Search, "Cari", Modifier.weight(1f), onSearch)
                        }

                        InfoCard {
                            InfoRow(
                                icon = Icons.Rounded.PhotoLibrary,
                                title = "Media, tautan & dok",
                                value = (media.size + links.size + docs.size + music.size).toString(),
                                onClick = { showLibrary = true }
                            )
                            if (media.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val preview = media.take(4)
                                    preview.forEach { item ->
                                        MediaTile(item, Modifier.weight(1f)) { onOpenMedia(item) }
                                    }
                                    repeat(4 - preview.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }

                        InfoCard {
                            InfoRow(
                                icon = Icons.Rounded.Timer,
                                title = "Pesan sementara",
                                value = disappearingLabel(chat.disappearingSec),
                                onClick = onDisappearing
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleLock(!isLocked) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.iconPrimary)
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    "Kunci obrolan",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(checked = isLocked, onCheckedChange = onToggleLock)
                            }
                            if (isGroup) {
                                InfoRow(Icons.Rounded.Group, "Info grup & anggota", "", onGroupInfo)
                            } else if (chat.peerUserId != null) {
                                InfoRow(Icons.Rounded.GroupAdd, "Buat grup dengan ${chat.title}", "", onCreateGroup)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            ) {
                PillSnackbarHost(snackbarHostState)
            }
        }
    }
}

@Composable
private fun MediaLibrary(
    media: List<MessageEntity>,
    links: List<Pair<MessageEntity, String>>,
    docs: List<MessageEntity>,
    music: List<MessageEntity>,
    onOpenMedia: (MessageEntity) -> Unit,
    onOpenDocument: (MessageEntity) -> Unit,
    parseMeta: (String?) -> MediaMeta?
) {
    val colors = LNTheme.colors
    val uriHandler = LocalUriHandler.current
    var tab by rememberSaveable { mutableIntStateOf(0) }

    TabRow(selectedTabIndex = tab, containerColor = colors.background) {
        listOf("Media", "Tautan", "Dok", "Musik").forEachIndexed { index, label ->
            Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
        }
    }
    val isEmpty = when (tab) {
        0 -> media.isEmpty()
        1 -> links.isEmpty()
        2 -> docs.isEmpty()
        else -> music.isEmpty()
    }
    if (isEmpty) {
        Text(
            text = when (tab) {
                0 -> "Belum ada foto atau video."
                1 -> "Belum ada tautan."
                2 -> "Belum ada dokumen."
                else -> "Belum ada musik."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(24.dp)
        )
        return
    }
    when (tab) {
        0 -> LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
        ) {
            items(media, key = { it.id }) { item ->
                MediaTile(item, Modifier.fillMaxWidth()) { onOpenMedia(item) }
            }
        }
        1 -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(links) { (message, url) ->
                InfoRow(Icons.Rounded.Link, url, message.senderName) {
                    runCatching { uriHandler.openUri(url) }
                }
            }
        }
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(if (tab == 2) docs else music, key = { it.id }) { message ->
                InfoRow(
                    Icons.Rounded.Description,
                    parseMeta(message.mediaMetaJson)?.fileName?.takeIf { it.isNotBlank() } ?: "Berkas",
                    message.senderName
                ) { onOpenDocument(message) }
            }
        }
    }
}

@Composable
private fun MediaTile(message: MessageEntity, modifier: Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.3f))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = mediaModel(message),
            contentDescription = if (message.type == "video") "Video" else "Foto",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (message.type == "video") {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = LNTheme.colors
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = colors.elevated, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = colors.primaryEnd)
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
        }
    }
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = LNTheme.colors.elevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    val colors = LNTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.iconPrimary)
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
    }
}

/** Layar penutup untuk obrolan terkunci: isi chat tidak dirender sama sekali. */
@Composable
fun LockedChatGate(title: String, onUnlock: () -> Unit, onBack: () -> Unit) {
    val colors = LNTheme.colors
    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.primaryEnd, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
            Text("Obrolan ini terkunci", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            Spacer(Modifier.height(24.dp))
            GradientPillButton(text = "Buka Kunci", onClick = onUnlock)
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = colors.textSecondary)
            }
        }
    }
}
