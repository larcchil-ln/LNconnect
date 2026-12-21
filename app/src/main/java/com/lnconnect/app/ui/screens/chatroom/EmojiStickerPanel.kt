package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lnconnect.app.data.media.StickerItem
import com.lnconnect.app.ui.theme.LNTheme

private val ChatEmojis = listOf(
    "😀", "😂", "🤣", "🥰", "😍", "🤩", "😎", "🥳",
    "🙌", "👍", "👏", "🔥", "❤️", "✨", "🎉", "🙏",
    "🤝", "💯", "😅", "🤔", "😢", "😮", "🤯", "😴",
    "🚀", "☕", "💬", "📞", "🌟", "💚", "🎯", "⚡"
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmojiStickerPanel(
    builtInStickers: List<StickerItem>,
    customStickers: List<StickerItem>,
    onPickEmoji: (String) -> Unit,
    onBackspace: () -> Unit,
    onSendSticker: (StickerItem) -> Unit,
    onOpenStickerMaker: () -> Unit,
    onImportStickerImage: () -> Unit,
    onImportStickerZip: () -> Unit,
    onImportStickerFiles: () -> Unit,
    onImportStickerFolder: () -> Unit,
    onDeleteCustomSticker: (StickerItem) -> Unit
) {
    val colors = LNTheme.colors
    val haptic = LocalHapticFeedback.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Emoji, 1 = Stiker

    Surface(
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .testTag("emoji_sticker_panel")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Tab Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    0 to Pair("Emoji", Icons.Rounded.EmojiEmotions),
                    1 to Pair("Stiker", Icons.Rounded.StickyNote2)
                ).forEach { (tabIdx, info) ->
                    val active = selectedTab == tabIdx
                    Surface(
                        onClick = { selectedTab = tabIdx },
                        shape = LNTheme.shapes.pill,
                        color = if (active) colors.primaryStart else colors.elevated,
                        border = BorderStroke(1.dp, if (active) colors.primaryStart else colors.outline),
                        modifier = Modifier
                            .weight(1f)
                            .testTag(if (tabIdx == 0) "panel_tab_emoji" else "panel_tab_sticker")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = info.second,
                                contentDescription = info.first,
                                tint = if (active) Color.White else colors.iconSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = info.first,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) Color.White else colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (selectedTab == 0) {
                    androidx.compose.material3.IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBackspace()
                    }) {
                        Icon(Icons.Rounded.Backspace, contentDescription = "Hapus", tint = colors.iconPrimary)
                    }
                }
            }

            if (selectedTab == 0) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(ChatEmojis) { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPickEmoji(emoji)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 25.sp)
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Sticker tools bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StickerToolChip(
                            icon = Icons.Rounded.AutoAwesome,
                            label = "Buat",
                            tag = "sticker_create_btn",
                            onClick = onOpenStickerMaker,
                            modifier = Modifier.weight(1f)
                        )
                        StickerToolChip(
                            icon = Icons.Rounded.AddPhotoAlternate,
                            label = "Koleksi Foto",
                            tag = "sticker_import_img_btn",
                            onClick = onImportStickerImage,
                            modifier = Modifier.weight(1f)
                        )
                        StickerToolChip(
                            icon = Icons.Rounded.FolderZip,
                            label = "Impor ZIP",
                            tag = "sticker_import_zip_btn",
                            onClick = onImportStickerZip,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StickerToolChip(
                            icon = Icons.Rounded.AddPhotoAlternate,
                            label = "Pilih Stiker WA",
                            tag = "sticker_import_files_btn",
                            onClick = onImportStickerFiles,
                            modifier = Modifier.weight(1f)
                        )
                        StickerToolChip(
                            icon = Icons.Rounded.FolderZip,
                            label = "Impor Folder",
                            tag = "sticker_import_folder_btn",
                            onClick = onImportStickerFolder,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(76.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (customStickers.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = "Koleksi Saya (${customStickers.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryEnd,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                )
                            }
                            items(customStickers, key = { it.id }) { sticker ->
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSendSticker(sticker)
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onDeleteCustomSticker(sticker)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = sticker.file,
                                        contentDescription = sticker.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable { onDeleteCustomSticker(sticker) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Hapus stiker",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (builtInStickers.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = "Stiker Bawaan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                )
                            }
                            items(builtInStickers, key = { it.id }) { sticker ->
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSendSticker(sticker)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = sticker.file,
                                        contentDescription = sticker.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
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
private fun StickerToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    Surface(
        onClick = onClick,
        shape = LNTheme.shapes.pill,
        color = colors.elevated,
        border = BorderStroke(0.8.dp, colors.outline),
        modifier = modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = colors.iconPrimary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
