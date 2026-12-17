package com.lnconnect.app.ui.screens.status

import com.lnconnect.app.ui.theme.LocalBottomBarInset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.net.Uri
import java.io.File
import com.lnconnect.app.ui.screens.media.CameraCaptureScreen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import androidx.compose.animation.core.tween
import com.lnconnect.app.data.api.StatusGroupDto
import com.lnconnect.app.ui.components.ButtonMorphState
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.components.LNTextField
import com.lnconnect.app.ui.components.SkeletonShimmer
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme

data class StatusBgPreset(
    val key: String,
    val label: String,
    val colors: List<Color>
)

val StatusBackgroundPresets = listOf(
    StatusBgPreset("forest", "Forest", listOf(Color(0xFF05382A), Color(0xFF0F6B4E))),
    StatusBgPreset("emerald", "Emerald", listOf(Color(0xFF047857), Color(0xFF10B981))),
    StatusBgPreset("mint", "Mint", listOf(Color(0xFF0A6C63), Color(0xFF2DD4BF))),
    StatusBgPreset("deep_teal", "Deep Teal", listOf(Color(0xFF032326), Color(0xFF0D5B62))),
    StatusBgPreset("ocean_mist", "Ocean Mist", listOf(Color(0xFF063B40), Color(0xFF4FD1C5)))
)

fun statusBrushForKey(key: String?): Brush {
    val normalized = when (key) {
        "ocean" -> "ocean_mist"
        "aurora" -> "mint"
        "rose" -> "deep_teal"
        else -> key
    }
    val preset = StatusBackgroundPresets.firstOrNull { it.key == normalized } ?: StatusBackgroundPresets.first()
    return Brush.linearGradient(preset.colors)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusPane(
    onOpenStatusViewer: (String) -> Unit,
    onShowSnackbar: (String) -> Unit,
    viewModel: StatusViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showAdd by remember { mutableStateOf(false) }
    var showCamera by remember { mutableStateOf(false) }
    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onVisualMediaPicked(uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadStatuses(isRefresh = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            onShowSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.loadStatuses(isRefresh = true) },
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = spacing.base, end = spacing.base, top = spacing.sm,
                    bottom = spacing.sm + LocalBottomBarInset.current
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
            item(key = "status_cards") {
                val mine = uiState.myGroup?.takeIf { it.items.isNotEmpty() }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        StatusCard(mine, if (mine == null) "Tambah status" else "Status saya",
                            onClick = { if (mine != null) onOpenStatusViewer(mine.userId) else showAdd = true },
                            onAdd = { showAdd = true })
                    }
                    items(uiState.recentGroups + uiState.viewedGroups, key = { it.userId }) { group ->
                        StatusCard(group, group.displayName, onClick = { onOpenStatusViewer(group.userId) })
                    }
                }
            }

            if (uiState.isLoading && uiState.recentGroups.isEmpty() && uiState.viewedGroups.isEmpty()) {
                items(3, key = { "status_skeleton_$it" }) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SkeletonShimmer(
                                modifier = Modifier.size(52.dp),
                                shape = CircleShape
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SkeletonShimmer(
                                    modifier = Modifier
                                        .fillMaxWidth(0.55f)
                                        .height(16.dp),
                                    shape = LNTheme.shapes.small
                                )
                                SkeletonShimmer(
                                    modifier = Modifier
                                        .fillMaxWidth(0.38f)
                                        .height(12.dp),
                                    shape = LNTheme.shapes.small
                                )
                            }
                        }
                    }
                }
            }

            if (!uiState.isLoading && uiState.recentGroups.isEmpty() && uiState.viewedGroups.isEmpty()) {
                item(key = "status_empty") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = spacing.sm)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryBrush),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = "Belum ada status kontak",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Status teks, foto, atau video dari kontak yang pernah kamu ajak mengobrol akan muncul di sini selama 24 jam.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(92.dp)) }
        }
        }
    }

    if (showAdd) {
        AddStatusSheet(
            onDismiss = { showAdd = false },
            onText = { showAdd = false; viewModel.openTextComposer(true) },
            onCamera = { showAdd = false; showCamera = true },
            onGallery = {
                showAdd = false
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onPick = { uri, video -> showAdd = false; viewModel.onVisualMediaPicked(uri, video) }
        )
    }
    if (showCamera) {
        Dialog(onDismissRequest = { showCamera = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            CameraCaptureScreen(
                onCaptured = { path, video, _ -> showCamera = false; viewModel.onVisualMediaPicked(Uri.fromFile(File(path)), video) },
                onClose = { showCamera = false }
            )
        }
    }

    if (uiState.showTextComposer) {
        TextStatusComposerSheet(
            isPosting = uiState.isPosting,
            onDismiss = { viewModel.openTextComposer(false) },
            onPublish = { text, bg -> viewModel.postTextStatus(text, bg) }
        )
    }

    uiState.pendingMedia?.let { pending ->
        MediaStatusConfirmSheet(
            pending = pending,
            isPosting = uiState.isPosting,
            onDismiss = viewModel::dismissPendingMedia,
            onPublish = { caption -> viewModel.postPendingMediaStatus(caption) }
        )
    }
}

@Composable
private fun StatusGroupRow(
    group: StatusGroupDto,
    onClick: () -> Unit
) {
    val colors = LNTheme.colors
    Surface(
        onClick = onClick,
        color = colors.surface,
        shape = LNTheme.shapes.medium,
        shadowElevation = if (colors.isDark) 0.dp else 1.5.dp,
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("status_row_${group.userId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusRingAvatar(
                name = group.displayName,
                avatarKey = group.avatarKey,
                itemCount = group.items.size,
                hasUnviewed = group.hasUnviewed,
                showPlusBadge = false,
                size = 52.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${group.items.size} status • ${TimeFormatters.formatChatListTime(group.latestAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (group.hasUnviewed) colors.primaryEnd else colors.textMuted
                )
            }
        }
    }
}

@Composable
fun StatusRingAvatar(
    name: String,
    avatarKey: String?,
    itemCount: Int,
    hasUnviewed: Boolean,
    showPlusBadge: Boolean,
    size: Dp
) {
    val colors = LNTheme.colors
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        val ringModifier = when {
            itemCount > 0 && hasUnviewed -> Modifier
                .matchParentSize()
                .border(2.5.dp, colors.primaryBrush, CircleShape)
            itemCount > 0 -> Modifier
                .matchParentSize()
                .border(2.dp, colors.textMuted.copy(alpha = 0.45f), CircleShape)
            else -> Modifier
                .matchParentSize()
                .border(1.5.dp, colors.outline, CircleShape)
        }
        Box(
            modifier = ringModifier.padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            UserAvatar(
                name = name,
                avatarKey = avatarKey,
                size = size - 8.dp,
                showOnlineDot = false
            )
        }

        if (showPlusBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.iconPrimary)
                    .border(2.dp, colors.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Tambah status",
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextStatusComposerSheet(
    isPosting: Boolean,
    onDismiss: () -> Unit,
    onPublish: (String, String) -> Unit
) {
    val colors = LNTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(StatusBackgroundPresets.first()) }

    ModalBottomSheet(
        onDismissRequest = { if (!isPosting) onDismiss() },
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Buat Status Teks",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                IconButton(onClick = onDismiss, enabled = !isPosting) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = colors.textSecondary)
                }
            }

            // Live Gradient Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(LNTheme.shapes.card)
                    .background(Brush.linearGradient(selectedPreset.colors))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = text.ifBlank { "Ketik ceritamu hari ini..." },
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White.copy(alpha = if (text.isBlank()) 0.6f else 1f),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Background Gradient Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
            ) {
                StatusBackgroundPresets.forEach { preset ->
                    val selected = preset.key == selectedPreset.key
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(preset.colors))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) Color.White else colors.outline,
                                shape = CircleShape
                            )
                            .clickable { selectedPreset = preset },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = preset.label,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 280) text = it },
                placeholder = { Text("Tulis status (maks. 280 karakter)...", color = colors.textMuted) },
                maxLines = 4,
                shape = LNTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.elevated,
                    unfocusedContainerColor = colors.elevated,
                    focusedBorderColor = colors.primaryEnd,
                    unfocusedBorderColor = colors.outline,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("text_status_input")
            )

            GradientPillButton(
                text = "Terbitkan Status",
                onClick = { onPublish(text, selectedPreset.key) },
                enabled = text.isNotBlank() && !isPosting,
                morphState = if (isPosting) ButtonMorphState.Loading else ButtonMorphState.Idle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_text_status_btn")
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaStatusConfirmSheet(
    pending: PendingStatusMedia,
    isPosting: Boolean,
    onDismiss: () -> Unit,
    onPublish: (String) -> Unit
) {
    val colors = LNTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var caption by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = { if (!isPosting) onDismiss() },
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pending.isVideo) "Terbitkan Video Status" else "Terbitkan Foto Status",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                IconButton(onClick = onDismiss, enabled = !isPosting) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = colors.textSecondary)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(LNTheme.shapes.card)
                    .background(colors.elevated),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = pending.uri,
                    contentDescription = "Pratinjau media status",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (pending.isVideo) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = LNTheme.shapes.pill
                    ) {
                        Text(
                            text = "VIDEO",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            LNTextField(
                value = caption,
                onValueChange = { if (it.length <= 200) caption = it },
                label = "Keterangan (opsional)",
                supportingText = "Maksimal 200 karakter"
            )

            GradientPillButton(
                text = "Terbitkan Status",
                onClick = { onPublish(caption) },
                enabled = !isPosting,
                morphState = if (isPosting) ButtonMorphState.Loading else ButtonMorphState.Idle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_media_status_btn")
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}
