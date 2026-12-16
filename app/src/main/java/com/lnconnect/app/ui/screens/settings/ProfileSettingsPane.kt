package com.lnconnect.app.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.BuildConfig
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.screens.home.HomeUiState
import com.lnconnect.app.ui.theme.AccentPreset
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.ThemeMode

@Composable
fun ProfileSettingsPane(
    uiState: HomeUiState,
    onChangeAvatar: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onOpenSessions: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    onLogout: () -> Unit,
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val context = LocalContext.current
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val user = uiState.user

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (!granted) {
            onShowSnackbar("Izin notifikasi ditolak. Anda bisa mengaktifkannya di Pengaturan sistem.")
        }
    }

    androidx.compose.runtime.LaunchedEffect(settingsState.snackbarMessage) {
        val msg = settingsState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            onShowSnackbar(msg)
            settingsViewModel.consumeSnackbar()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.base)
    ) {
        // Profile header card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clickable(enabled = !uiState.isUploadingAvatar) { onChangeAvatar() }
                        .testTag("profile_avatar_button"),
                    contentAlignment = Alignment.Center
                ) {
                    UserAvatar(
                        name = user?.displayName ?: "LNConnect",
                        avatarKey = user?.avatarKey,
                        size = 68.dp,
                        showOnlineDot = false
                    )
                    if (uiState.isUploadingAvatar) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.primaryEnd)
                                .border(2.dp, colors.surface, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Ganti foto profil",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(spacing.base))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user?.displayName ?: "Pengguna LNConnect",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "@${user?.username ?: "unknown"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primaryEnd
                    )
                    val bioText = user?.bio?.takeIf { it.isNotBlank() } ?: "Ketuk ikon pensil untuk menambahkan bio"
                    Text(
                        text = bioText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showEditProfileDialog = true },
                    modifier = Modifier.testTag("edit_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit profil",
                        tint = colors.primaryEnd
                    )
                }
            }
        }

        // Security, Privacy, Blocks & Sessions
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Akun & Keamanan",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                SettingsNavRow(
                    icon = Icons.Rounded.Lock,
                    title = "Privasi & Keamanan",
                    subtitle = "Terakhir dilihat, centang biru, sandi & hapus akun",
                    onClick = onOpenPrivacy,
                    testTag = "settings_privacy_row"
                )
                HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
                SettingsNavRow(
                    icon = Icons.Rounded.Block,
                    title = "Pengguna Diblokir",
                    subtitle = "Kelola kontak yang tidak dapat menghubungi Anda",
                    onClick = onOpenBlockedUsers,
                    testTag = "settings_blocks_row"
                )
                HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
                SettingsNavRow(
                    icon = Icons.Rounded.Devices,
                    title = "Perangkat & Sesi Aktif",
                    subtitle = "Lihat dan cabut login perangkat lain",
                    onClick = onOpenSessions,
                    testTag = "settings_sessions_row"
                )
            }
        }

        // Notifications card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text(
                    text = "Notifikasi",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (hasNotifPermission) colors.online else colors.warning
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (hasNotifPermission) "Notifikasi Aktif" else "Izin Notifikasi Belum Aktif",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (hasNotifPermission) "Pesan masuk & panggilan akan diberitahukan" else "Aktifkan agar tidak ketinggalan panggilan",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                    }

                    if (!hasNotifPermission) {
                        TextButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                        ) {
                            Text("Aktifkan", color = colors.primaryEnd)
                        }
                    }
                }

                HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pratinjau Pesan di Notifikasi",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Tampilkan isi pesan pada notifikasi layar kunci",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                    Switch(
                        checked = settingsState.showNotificationPreview,
                        onCheckedChange = settingsViewModel::setShowNotificationPreview
                    )
                }
            }
        }

        // Theme & Appearance
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text(
                    text = "Tampilan & Tema",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ThemeMode.DARK to "Gelap",
                        ThemeMode.LIGHT to "Terang",
                        ThemeMode.SYSTEM to "Sistem"
                    ).forEach { (mode, label) ->
                        val selected = uiState.themeMode == mode
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) colors.primaryStart.copy(alpha = 0.22f) else colors.elevated,
                            animationSpec = tween(200),
                            label = "theme_chip_bg_${mode.name}"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (selected) colors.primaryEnd else colors.outline,
                            animationSpec = tween(200),
                            label = "theme_chip_border_${mode.name}"
                        )
                        Surface(
                            onClick = { onSelectTheme(mode) },
                            shape = LNTheme.shapes.small,
                            color = chipBg,
                            border = BorderStroke(1.dp, chipBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) colors.textPrimary else colors.textSecondary
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Warna Aksen",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val selected = uiState.accentPreset == preset
                        val circleScale by animateFloatAsState(
                            targetValue = if (selected) 1.08f else 0.96f,
                            animationSpec = AppMotion.snappySpring(),
                            label = "accent_scale_${preset.key}"
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .scale(circleScale)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(preset.start, preset.end)))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else colors.outline,
                                    shape = CircleShape
                                )
                                .clickable { onSelectAccent(preset) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = preset.label,
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dynamic Color (Material You)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Ikuti warna wallpaper sistem Android",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                        Switch(
                            checked = uiState.dynamicColor,
                            onCheckedChange = onToggleDynamicColor
                        )
                    }
                }
            }
        }

        // Server & App Info
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Server & Aplikasi",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                SettingsNavRow(
                    icon = Icons.Rounded.CloudDone,
                    title = "URL Backend Cloudflare",
                    subtitle = uiState.serverBaseUrl.ifBlank { "Belum dikonfigurasi" },
                    onClick = { showServerDialog = true },
                    testTag = "settings_server_row"
                )
                Text(
                    text = "LNConnect v${BuildConfig.VERSION_NAME} • Cloudflare Workers, D1, R2, Durable Objects & TURN",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }

        OutlinedButton(
            onClick = { showLogoutConfirm = true },
            shape = LNTheme.shapes.input,
            border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("logout_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                tint = colors.danger
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Keluar dari Akun",
                style = MaterialTheme.typography.labelLarge,
                color = colors.danger
            )
        }
    }

    if (showEditProfileDialog) {
        var draftName by remember(user?.displayName) { mutableStateOf(user?.displayName.orEmpty()) }
        var draftBio by remember(user?.bio) { mutableStateOf(user?.bio.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit Profil") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { if (it.length <= 40) draftName = it },
                        label = { Text("Nama Tampilan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftBio,
                        onValueChange = { if (it.length <= 160) draftBio = it },
                        label = { Text("Bio") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !settingsState.isBusy,
                    onClick = {
                        settingsViewModel.updateProfile(draftName, draftBio) {
                            showEditProfileDialog = false
                        }
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showServerDialog) {
        var draftUrl by remember(uiState.serverBaseUrl) { mutableStateOf(uiState.serverBaseUrl) }
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            title = { Text("Ubah URL Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Masukkan URL HTTPS Cloudflare Worker Anda:",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    OutlinedTextField(
                        value = draftUrl,
                        onValueChange = { draftUrl = it },
                        placeholder = { Text("https://lnconnect.akun.workers.dev") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !settingsState.isBusy,
                    onClick = {
                        settingsViewModel.updateServerUrl(draftUrl) {
                            showServerDialog = false
                        }
                    }
                ) {
                    Text("Uji & Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Keluar dari LNConnect?") },
            text = { Text("Sesi perangkat ini akan dicabut dan cache lokal akan dibersihkan.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        onLogout()
                    }
                ) {
                    Text("Keluar", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = LNTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LNTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.primaryStart.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primaryEnd,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textMuted
        )
    }
}
