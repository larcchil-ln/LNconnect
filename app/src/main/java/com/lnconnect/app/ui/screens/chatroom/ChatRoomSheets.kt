package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.theme.LNTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentPickerSheet(
    onDismiss: () -> Unit,
    onPickGallery: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenSchedule: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(spacing.base)
        ) {
            Text(
                text = "Kirim Media & Lainnya",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AttachOptionTile(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "Galeri",
                    tint = colors.primaryStart,
                    tag = "attach_gallery",
                    onClick = {
                        onDismiss()
                        onPickGallery()
                    }
                )
                AttachOptionTile(
                    icon = Icons.Rounded.CameraAlt,
                    label = "Kamera",
                    tint = colors.accent,
                    tag = "attach_camera",
                    onClick = {
                        onDismiss()
                        onOpenCamera()
                    }
                )
                AttachOptionTile(
                    icon = Icons.Rounded.Description,
                    label = "Dokumen",
                    tint = colors.primaryEnd,
                    tag = "attach_document",
                    onClick = {
                        onDismiss()
                        onPickDocument()
                    }
                )
                AttachOptionTile(
                    icon = Icons.Rounded.Image,
                    label = "Wallpaper",
                    tint = colors.online,
                    tag = "attach_wallpaper",
                    onClick = {
                        onDismiss()
                        onOpenWallpaper()
                    }
                )
                AttachOptionTile(
                    icon = androidx.compose.material.icons.Icons.Rounded.ScheduleSend,
                    label = "Jadwal",
                    tint = colors.warning,
                    tag = "attach_schedule",
                    onClick = {
                        onDismiss()
                        onOpenSchedule()
                    }
                )
            }
            Spacer(Modifier.height(spacing.sm))
        }
    }
}

@Composable
private fun AttachOptionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    val colors = LNTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(LNTheme.shapes.medium)
            .clickable { onClick() }
            .padding(8.dp)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textPrimary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingAttachmentSheet(
    draft: PendingMediaDraft,
    onCaptionChange: (String) -> Unit,
    onToggleViewOnce: () -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onCancel,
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
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (draft.type) {
                        "image" -> "Pratinjau Foto"
                        "video" -> "Pratinjau Video"
                        else -> "Pratinjau Dokumen"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                IconButton(onClick = onCancel) {
                    Icon(Icons.Rounded.Close, contentDescription = "Batal", tint = colors.textSecondary)
                }
            }

            when (draft.type) {
                "image" -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.elevated)
                    ) {
                        AsyncImage(
                            model = draft.prepared.file,
                            contentDescription = "Pratinjau gambar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                "video" -> {
                    Surface(
                        color = colors.elevated,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, tint = colors.primaryEnd, modifier = Modifier.size(32.dp))
                            Column {
                                Text(
                                    text = draft.prepared.meta.fileName.ifBlank { "Video" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${MediaHelper.formatDuration(draft.prepared.meta.durationMs)} • ${MediaHelper.formatFileSize(draft.prepared.meta.size)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
                else -> {
                    Surface(
                        color = colors.elevated,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.primaryEnd, modifier = Modifier.size(32.dp))
                            Column {
                                Text(
                                    text = draft.prepared.meta.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = MediaHelper.formatFileSize(draft.prepared.meta.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (draft.type == "image" || draft.type == "video") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = colors.primaryEnd)
                        Column {
                            Text("Sekali Lihat", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                            Text("Media terhapus setelah dibuka penerima", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                    }
                    Switch(checked = draft.viewOnce, onCheckedChange = { onToggleViewOnce() })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft.caption,
                    onValueChange = onCaptionChange,
                    placeholder = { Text("Tambahkan keterangan...", color = colors.textMuted) },
                    maxLines = 3,
                    shape = RoundedCornerShape(22.dp),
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
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.primaryBrush)
                        .clickable { onSend() }
                        .testTag("send_media_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim media", tint = Color.White)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperPickerSheet(
    onDismiss: () -> Unit,
    onPickCustomImage: () -> Unit,
    onSelectPreset: (String?) -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val presets = listOf(
        Triple("preset:aurora", "Aurora", listOf(Color(0xFF1A103D), Color(0xFF0A2438))),
        Triple("preset:midnight", "Midnight", listOf(Color(0xFF0D0E18), Color(0xFF1B1936))),
        Triple("preset:ocean", "Samudra", listOf(Color(0xFF042A3B), Color(0xFF0E4D64))),
        Triple("preset:rose", "Senja", listOf(Color(0xFF2B102E), Color(0xFF42183B)))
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
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Text(
                text = "Wallpaper Chat",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                presets.forEach { (key, label, palette) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectPreset(key)
                                onDismiss()
                            }
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(palette))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPickCustomImage()
                    },
                    shape = LNTheme.shapes.pill,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pilih Foto", fontWeight = FontWeight.Medium)
                }
                OutlinedButton(
                    onClick = {
                        onSelectPreset(null)
                        onDismiss()
                    },
                    shape = LNTheme.shapes.pill,
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Default")
                }
            }
        }
    }
}
