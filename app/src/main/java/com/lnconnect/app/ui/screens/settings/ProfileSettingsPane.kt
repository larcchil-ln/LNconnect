package com.lnconnect.app.ui.screens.settings

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LightMode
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.screens.home.HomeUiState
import com.lnconnect.app.ui.theme.AccentPreset
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.ThemeMode
import com.lnconnect.app.ui.theme.paletteFor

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
    var showProfileDetail by remember { mutableStateOf(false) }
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
        // Profile header card (ketuk untuk membuka halaman Profil lengkap)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LNTheme.shapes.card)
                .clickable { showProfileDetail = true }
                .testTag("profile_header_card")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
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
                                .background(colors.iconPrimary)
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
                        color = colors.iconSecondary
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
                        tint = colors.iconPrimary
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
                        Triple(ThemeMode.LIGHT, "Terang", Icons.Rounded.LightMode),
                        Triple(ThemeMode.DARK, "Gelap", Icons.Rounded.DarkMode),
                        Triple(ThemeMode.SYSTEM, "Sistem", Icons.Rounded.BrightnessAuto)
                    ).forEach { (mode, label, modeIcon) ->
                        val selected = uiState.themeMode == mode
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) colors.primaryStart else colors.elevated,
                            animationSpec = tween(200),
                            label = "theme_chip_bg_${mode.name}"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (selected) colors.primaryStart else colors.outline,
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
                                .testTag("theme_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else colors.iconSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else colors.textSecondary
                                )
                            }
                        }
                    }
                }

                HeaderStylePicker(onShowSnackbar)

                Text(
                    text = "Palet Tema",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )

                val presetRows = remember { AccentPreset.entries.chunked(2) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    presetRows.forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                val selected = uiState.accentPreset == preset
                                val previewPalette = remember(preset, colors.isDark) {
                                    paletteFor(preset, isDark = colors.isDark)
                                }
                                val cardScale by animateFloatAsState(
                                    targetValue = if (selected) 1.015f else 1f,
                                    animationSpec = AppMotion.snappySpring(),
                                    label = "theme_card_scale_${preset.key}"
                                )

                                Surface(
                                    onClick = { onSelectAccent(preset) },
                                    shape = LNTheme.shapes.medium,
                                    color = previewPalette.surface,
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) previewPalette.iconPrimary else colors.outline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .scale(cardScale)
                                        .testTag("theme_preset_${preset.key}")
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        // Mini theme preview: background/wallpaper + distinct bubbles + accent check
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(62.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(previewPalette.background)
                                                .border(0.75.dp, previewPalette.outline, RoundedCornerShape(10.dp))
                                        ) {
                                            if (preset.usesWallpaperBackdrop) {
                                                Image(
                                                    painter = painterResource(id = R.drawable.lnconnect_ocean_mist_wallpaper),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            previewPalette.background.copy(
                                                                alpha = if (colors.isDark) 0.28f else 0.14f
                                                            )
                                                        )
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(8.dp),
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                // Incoming bubble preview
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.58f)
                                                        .height(14.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(previewPalette.incomingBubble)
                                                        .border(
                                                            0.6.dp,
                                                            previewPalette.incomingBubbleBorder,
                                                            RoundedCornerShape(7.dp)
                                                        )
                                                )
                                                // Outgoing bubble preview
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.End)
                                                        .fillMaxWidth(0.64f)
                                                        .height(14.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(previewPalette.outgoingBubbleBrush)
                                                )
                                            }

                                            if (selected) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(5.dp)
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(previewPalette.iconPrimary),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "${preset.label} dipilih",
                                                        tint = if (colors.isDark) Color(0xFF042019) else Color.White,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(Modifier.height(8.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.linearGradient(listOf(preset.start, preset.accent))
                                                    )
                                            )
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) previewPalette.iconPrimary else colors.textPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = preset.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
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

        var showKeyBackup by remember { mutableStateOf(false) }
        OutlinedButton(
            onClick = { showKeyBackup = true },
            shape = LNTheme.shapes.input,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Cadangan kunci chat", style = MaterialTheme.typography.labelLarge)
        }
        if (showKeyBackup) {
            com.lnconnect.app.ui.components.KeyBackupDialog(onDismiss = { showKeyBackup = false })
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

    if (showProfileDetail) {
        ProfileDetailScreen(
            uiState = uiState,
            onBack = { showProfileDetail = false },
            onChangeAvatar = onChangeAvatar,
            onShowSnackbar = onShowSnackbar,
            settingsViewModel = settingsViewModel
        )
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
                .background(colors.iconPrimary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.iconPrimary,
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

@Composable
private fun HeaderStylePicker(onShowSnackbar: (String) -> Unit) {
    val context = LocalContext.current
    val colors = LNTheme.colors
    remember { com.lnconnect.app.ui.components.HeaderStyle.load(context) }
    val style = com.lnconnect.app.ui.components.HeaderStyle
    var cropUri by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        cropUri = uri
    }
    cropUri?.let { source ->
        com.lnconnect.app.ui.components.CropDialog(source, aspect = 1.5f, allowDim = true, onDismiss = { cropUri = null }) {
            cropUri = null
            if (!style.setPhoto(context, it)) onShowSnackbar("Foto gagal dimuat")
        }
    }
    val options = listOf("" to listOf(colors.primaryStart, colors.primaryEnd)) + style.presets

    Text("Latar Header", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { (key, gradient) ->
            Box(
                Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(gradient))
                    .border(
                        if (style.value == key) 3.dp else 1.dp,
                        if (style.value == key) colors.textPrimary else colors.outline,
                        androidx.compose.foundation.shape.CircleShape
                    )
                    .clickable(onClickLabel = key.ifEmpty { "Ikut tema" }) { style.set(context, key) }
            )
        }
    }
    androidx.compose.material3.TextButton(
        onClick = {
            picker.launch(
                androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    ) {
        Text(if (style.value.startsWith("photo:")) "Ganti foto latar" else "Pakai foto dari galeri")
    }
    if (style.value.startsWith("photo:")) {
        Text("Efek animasi", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            style.effects.forEach { name ->
                androidx.compose.material3.FilterChip(
                    selected = style.effect == name,
                    onClick = { style.chooseEffect(context, name) },
                    label = { Text(name) }
                )
            }
        }
    }
}
