package com.lnconnect.app.ui.screens.calls

import com.lnconnect.app.ui.theme.LocalBottomBarInset
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.tween
import com.lnconnect.app.data.api.PeerUserDto
import com.lnconnect.app.data.db.CallEntity
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme

private data class PendingCallAction(
    val isVideo: Boolean,
    val execute: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsPane(
    onShowSnackbar: (String) -> Unit,
    viewModel: CallsViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var pendingAction by remember { mutableStateOf<PendingCallAction?>(null) }

    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val action = pendingAction
        pendingAction = null
        if (!micOk) {
            viewModel.showMessage("Izin mikrofon diperlukan untuk melakukan panggilan.")
            return@rememberLauncherForActivityResult
        }
        if (action != null) {
            if (action.isVideo &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.showMessage("Izin kamera diperlukan untuk video call.")
                return@rememberLauncherForActivityResult
            }
            action.execute()
        }
    }

    fun launchWithPermissions(isVideo: Boolean, execute: () -> Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            execute()
        } else {
            pendingAction = PendingCallAction(isVideo, execute)
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh(showSpinner = false)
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

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(horizontal = spacing.base, vertical = spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chips = listOf(
                    CallHistoryFilter.ALL to "Semua",
                    CallHistoryFilter.MISSED to "Tak Terjawab",
                    CallHistoryFilter.VOICE to "Suara",
                    CallHistoryFilter.VIDEO to "Video"
                )
                chips.forEach { (filter, label) ->
                    val accent = if (filter == CallHistoryFilter.MISSED) colors.danger else colors.primaryStart
                    FilterChip(
                        selected = uiState.filter == filter,
                        onClick = { viewModel.setFilter(filter) },
                        label = { Text(label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = Color.White,
                            containerColor = colors.surface,
                            labelColor = colors.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = uiState.filter == filter,
                            borderColor = colors.outline,
                            selectedBorderColor = accent
                        )
                    )
                }
            }
            Spacer(Modifier.width(8.dp))

            OutlinedButton(
                onClick = { viewModel.openNewCallSheet(true) },
                shape = LNTheme.shapes.pill,
                border = BorderStroke(1.dp, colors.primaryStart.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("btn_new_call")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddIcCall,
                    contentDescription = null,
                    tint = colors.iconPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Panggil", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = spacing.base, end = spacing.base, top = spacing.sm,
                    bottom = spacing.sm + LocalBottomBarInset.current
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (uiState.calls.isEmpty()) {
                    item(key = "calls_empty") {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = spacing.md)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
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
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = when (uiState.filter) {
                                        CallHistoryFilter.MISSED -> "Tidak ada panggilan tak terjawab"
                                        CallHistoryFilter.VOICE -> "Belum ada panggilan suara"
                                        CallHistoryFilter.VIDEO -> "Belum ada panggilan video"
                                        else -> "Belum ada riwayat panggilan"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Mulai panggilan suara atau video jernih langsung dari sini atau dari ruang chat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    val grouped = uiState.calls.groupBy { TimeFormatters.formatDateSeparator(it.startedAt) }
                    grouped.forEach { (dayLabel, dayCalls) ->
                        item(key = "hdr_$dayLabel") {
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                            )
                        }
                        items(dayCalls, key = { it.id }) { call ->
                            Box(modifier = Modifier.animateItem(fadeInSpec = tween(180), placementSpec = AppMotion.standardSpring())) {
                                CallHistoryRow(
                                    call = call,
                                    onVoiceCall = {
                                        launchWithPermissions(isVideo = false) {
                                            viewModel.startCallFromHistory(call, isVideo = false)
                                        }
                                    },
                                    onVideoCall = {
                                        launchWithPermissions(isVideo = true) {
                                            viewModel.startCallFromHistory(call, isVideo = true)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(92.dp)) }
            }
        }
    }

    if (uiState.showNewCallSheet) {
        NewCallContactSheet(
            query = uiState.contactQuery,
            results = uiState.contactResults,
            isSearching = uiState.isSearchingContacts,
            onQueryChange = viewModel::onContactQueryChange,
            onDismiss = { viewModel.openNewCallSheet(false) },
            onCallUser = { user, isVideo ->
                launchWithPermissions(isVideo = isVideo) {
                    viewModel.startCallWithContact(user, isVideo)
                }
            }
        )
    }
}

@Composable
private fun CallHistoryRow(
    call: CallEntity,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    val colors = LNTheme.colors
    val isMissed = call.state == "missed" || call.state == "rejected" || call.endReason == "missed"

    val (dirIcon, dirTint) = when {
        isMissed -> Icons.AutoMirrored.Rounded.CallMissed to colors.danger
        call.isIncoming -> Icons.AutoMirrored.Rounded.CallReceived to colors.online
        else -> Icons.AutoMirrored.Rounded.CallMade to colors.iconSecondary
    }

    val isVideo = call.kind == "video"
    val kindLabel = if (isVideo) "Video" else "Suara"

    val durationText = if (call.answeredAt != null && call.endedAt != null && call.endedAt > call.answeredAt) {
        val sec = (call.endedAt - call.answeredAt) / 1000L
        val m = sec / 60L
        val s = sec % 60L
        if (m > 0) "$m mnt $s dtk" else "$s dtk"
    } else if (call.state == "rejected") {
        "Ditolak"
    } else if (isMissed) {
        if (call.isIncoming) "Tak terjawab" else "Tidak diangkat"
    } else {
        "Selesai"
    }

    Surface(
        color = colors.surface,
        shape = LNTheme.shapes.medium,
        shadowElevation = if (colors.isDark) 0.dp else 1.5.dp,
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("call_history_${call.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                name = call.peerDisplayName,
                avatarKey = call.peerAvatarKey,
                size = 48.dp,
                showOnlineDot = false
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = call.peerDisplayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isMissed) colors.danger else colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = null,
                        tint = dirTint,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "$kindLabel • ${TimeFormatters.formatBubbleTime(call.startedAt)} • $durationText",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onVoiceCall,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Panggil suara ${call.peerDisplayName}",
                    tint = colors.iconPrimary
                )
            }
            IconButton(
                onClick = onVideoCall,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = "Video call ${call.peerDisplayName}",
                    tint = colors.iconSecondary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewCallContactSheet(
    query: String,
    results: List<PeerUserDto>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onCallUser: (PeerUserDto, Boolean) -> Unit
) {
    val colors = LNTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mulai Panggilan Baru",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = colors.textSecondary)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Cari username atau nama...", color = colors.textMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textSecondary) },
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

            if (isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primaryEnd)
                }
            } else if (query.isBlank()) {
                Text(
                    text = "Ketik username teman untuk menelepon lewat suara atau video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else if (results.isEmpty()) {
                Text(
                    text = "Pengguna tidak ditemukan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(results, key = { it.id }) { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                name = user.displayName,
                                avatarKey = user.avatarKey,
                                size = 44.dp,
                                showOnlineDot = false
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "@${user.username}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.primaryEnd
                                )
                            }
                            IconButton(
                                onClick = { onCallUser(user, false) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = "Panggil suara", tint = colors.iconPrimary)
                            }
                            IconButton(
                                onClick = { onCallUser(user, true) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Videocam, contentDescription = "Video call", tint = colors.iconSecondary)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
