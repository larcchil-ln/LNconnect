package com.lnconnect.app.ui.screens.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.ButtonMorphState
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.components.LNConnectLogo
import com.lnconnect.app.ui.components.LNTextField
import com.lnconnect.app.ui.components.PasswordStrengthMeter
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    onAuthenticated: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()

    var focusedField by remember { mutableStateOf("") }

    // Haptic feedback on auth errors
    LaunchedEffect(uiState.formError) {
        if (!uiState.formError.isNullOrBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val floatTransition = rememberInfiniteTransition(label = "logo_float")
    val floatPhase by floatTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "logo_bob"
    )
    val logoBobY = if (reducedMotion) 0.dp else (sin(floatPhase) * 5f).dp

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { PillSnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        AuroraBackground(
            enableParticles = true,
            enableTiltSensor = true
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.xl, vertical = spacing.base),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Server connection pill
                Surface(
                    onClick = { viewModel.openServerSheet(true) },
                    shape = LNTheme.shapes.pill,
                    color = colors.elevated.copy(alpha = 0.8f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (uiState.isServerConnected) colors.online.copy(alpha = 0.45f)
                        else colors.warning.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("auth_server_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (uiState.isServerConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (uiState.isServerConnected) colors.online else colors.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.isServerConnected) {
                                stringResource(R.string.auth_server_connected)
                            } else {
                                stringResource(R.string.auth_server_setup)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }

                Spacer(Modifier.height(spacing.lg))

                LNConnectLogo(
                    size = 76.dp,
                    modifier = Modifier.offset(y = logoBobY),
                    contentDescriptionText = stringResource(R.string.cd_app_logo)
                )

                Spacer(Modifier.height(spacing.md))

                Text(
                    text = stringResource(R.string.auth_welcome),
                    style = MaterialTheme.typography.headlineLarge.merge(
                        TextStyle(
                            brush = Brush.linearGradient(
                                listOf(colors.textPrimary, colors.primaryEnd)
                            )
                        )
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(spacing.xs))

                Text(
                    text = stringResource(R.string.auth_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(spacing.xl))

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Segmented Tab Masuk / Daftar with sliding indicator
                        AuthSegmentedTabs(
                            isRegister = uiState.isRegisterMode,
                            onSelect = { register -> viewModel.switchMode(register) }
                        )

                        Spacer(Modifier.height(spacing.lg))

                        // Username Field
                        LNTextField(
                            value = uiState.username,
                            onValueChange = viewModel::onUsernameChange,
                            label = stringResource(R.string.auth_username),
                            errorMessage = uiState.usernameError,
                            isFocused = focusedField == "username",
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AlternateEmail,
                                    contentDescription = null,
                                    tint = colors.textSecondary
                                )
                            },
                            trailingIcon = if (uiState.isRegisterMode) {
                                {
                                    UsernameStatusBadge(uiState.usernameAvailability)
                                }
                            } else null,
                            supportingText = if (uiState.isRegisterMode) {
                                when (val avail = uiState.usernameAvailability) {
                                    is UsernameAvailability.Available -> "Username tersedia"
                                    is UsernameAvailability.Unavailable -> avail.reason
                                    is UsernameAvailability.Invalid -> avail.reason
                                    else -> "3–24 karakter: huruf kecil, angka, titik, _"
                                }
                            } else null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .onFocusChanged { if (it.isFocused) focusedField = "username" }
                                .testTag("auth_username_input")
                        )

                        // Display Name Field (Daftar only)
                        AnimatedVisibility(
                            visible = uiState.isRegisterMode,
                            enter = fadeIn(tween(220)) + expandVertically(),
                            exit = fadeOut(tween(180)) + shrinkVertically()
                        ) {
                            Column {
                                Spacer(Modifier.height(spacing.md))
                                LNTextField(
                                    value = uiState.displayName,
                                    onValueChange = viewModel::onDisplayNameChange,
                                    label = stringResource(R.string.auth_display_name),
                                    errorMessage = uiState.displayNameError,
                                    isFocused = focusedField == "displayName",
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Text,
                                        imeAction = ImeAction.Next
                                    ),
                                    modifier = Modifier
                                        .onFocusChanged { if (it.isFocused) focusedField = "displayName" }
                                        .testTag("auth_display_name_input")
                                )
                            }
                        }

                        Spacer(Modifier.height(spacing.md))

                        // Password Field
                        LNTextField(
                            value = uiState.password,
                            onValueChange = viewModel::onPasswordChange,
                            label = stringResource(R.string.auth_password),
                            errorMessage = uiState.passwordError,
                            isFocused = focusedField == "password",
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = colors.textSecondary
                                )
                            },
                            trailingIcon = {
                                IconButton(onClick = viewModel::togglePasswordVisibility) {
                                    Icon(
                                        imageVector = if (uiState.passwordVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = stringResource(R.string.cd_toggle_password),
                                        tint = colors.textSecondary
                                    )
                                }
                            },
                            visualTransformation = if (uiState.passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    viewModel.submit(onAuthenticated)
                                }
                            ),
                            modifier = Modifier
                                .onFocusChanged { if (it.isFocused) focusedField = "password" }
                                .testTag("auth_password_input")
                        )

                        AnimatedVisibility(visible = uiState.isRegisterMode && uiState.password.isNotEmpty()) {
                            Column {
                                Spacer(Modifier.height(spacing.sm))
                                PasswordStrengthMeter(password = uiState.password)
                            }
                        }

                        // Inline form / rate-limit error
                        AnimatedVisibility(visible = !uiState.formError.isNullOrBlank()) {
                            Surface(
                                color = colors.danger.copy(alpha = 0.14f),
                                shape = LNTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = spacing.md)
                            ) {
                                Text(
                                    text = uiState.formError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.danger,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(spacing.xl))

                        GradientPillButton(
                            text = if (uiState.isRegisterMode) {
                                stringResource(R.string.auth_register_cta)
                            } else {
                                stringResource(R.string.auth_login_cta)
                            },
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.submit(onAuthenticated)
                            },
                            enabled = uiState.rateLimitSeconds == null,
                            morphState = uiState.buttonState,
                            modifier = Modifier.testTag("auth_submit_button")
                        )

                        if (!uiState.isRegisterMode) {
                            Spacer(Modifier.height(spacing.sm))
                            TextButton(
                                onClick = { viewModel.openRecoverSheet(true) },
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .testTag("auth_forgot_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = colors.primaryEnd,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.auth_forgot_password),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryEnd
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(spacing.xl))
            }
        }
    }

    // 1. 12-Word Recovery Phrase Sheet (after registration)
    val phrase = uiState.recoveryPhraseModal
    if (phrase != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { /* Mandatory confirmation before dismiss */ },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = LNTheme.shapes.sheet
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.xl, vertical = spacing.base)
            ) {
                Text(
                    text = stringResource(R.string.recovery_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(spacing.xs))
                Text(
                    text = stringResource(R.string.recovery_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(spacing.base))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    phrase.forEachIndexed { idx, word ->
                        Surface(
                            color = colors.elevated,
                            shape = LNTheme.shapes.small,
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.outline)
                        ) {
                            Text(
                                text = "${idx + 1}. $word",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(spacing.base))

                val copiedMsg = stringResource(R.string.recovery_copied)
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(phrase.joinToString(" ")))
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                    },
                    shape = LNTheme.shapes.input,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("recovery_copy_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.primaryEnd)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.recovery_copy), color = colors.primaryEnd)
                }

                Spacer(Modifier.height(spacing.md))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(LNTheme.shapes.small)
                        .clickable { viewModel.setRecoveryConfirmed(!uiState.recoveryConfirmed) }
                        .padding(vertical = 4.dp)
                ) {
                    Checkbox(
                        checked = uiState.recoveryConfirmed,
                        onCheckedChange = viewModel::setRecoveryConfirmed,
                        colors = CheckboxDefaults.colors(checkedColor = colors.primaryStart)
                    )
                    Text(
                        text = stringResource(R.string.recovery_confirm_check),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }

                Spacer(Modifier.height(spacing.base))

                GradientPillButton(
                    text = stringResource(R.string.recovery_continue),
                    onClick = { viewModel.finishRecoveryModal(onAuthenticated) },
                    enabled = uiState.recoveryConfirmed,
                    modifier = Modifier.testTag("recovery_continue_button")
                )

                Spacer(Modifier.height(spacing.base))
            }
        }
    }

    // 2. Server Setup Sheet ("Hubungkan ke Server")
    if (uiState.showServerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.openServerSheet(false) },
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
                    text = "Hubungkan ke Server Cloudflare",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(spacing.xs))
                Text(
                    text = "Masukkan URL Cloudflare Worker LNConnect milikmu (atau isi LNCONNECT_API_BASE di gradle.properties).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(spacing.base))

                LNTextField(
                    value = uiState.serverInput,
                    onValueChange = viewModel::onServerInputChange,
                    label = "URL Worker (https://...workers.dev)",
                    errorMessage = uiState.serverError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.testTag("server_url_input")
                )

                Spacer(Modifier.height(spacing.lg))

                GradientPillButton(
                    text = "Uji Koneksi & Simpan",
                    onClick = viewModel::saveAndTestServer,
                    morphState = if (uiState.serverChecking) ButtonMorphState.Loading else ButtonMorphState.Idle,
                    modifier = Modifier.testTag("server_save_button")
                )
                Spacer(Modifier.height(spacing.base))
            }
        }
    }

    // 3. Account Recovery Sheet (12-word reset password)
    if (uiState.showRecoverSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.openRecoverSheet(false) },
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
                    text = "Pulihkan Akun",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(spacing.xs))
                Text(
                    text = "Masukkan username, 12 kata kode pemulihan (pisahkan spasi), dan kata sandi baru.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(spacing.base))

                LNTextField(
                    value = uiState.recoverUsername,
                    onValueChange = { viewModel.updateRecoverFields(username = it) },
                    label = "Username",
                    modifier = Modifier.testTag("recover_username_input")
                )
                Spacer(Modifier.height(spacing.sm))
                LNTextField(
                    value = uiState.recoverPhraseInput,
                    onValueChange = { viewModel.updateRecoverFields(phrase = it) },
                    label = "12 Kata Pemulihan",
                    singleLine = false,
                    modifier = Modifier.testTag("recover_phrase_input")
                )
                Spacer(Modifier.height(spacing.sm))
                LNTextField(
                    value = uiState.recoverNewPassword,
                    onValueChange = { viewModel.updateRecoverFields(newPassword = it) },
                    label = "Kata Sandi Baru",
                    visualTransformation = PasswordVisualTransformation(),
                    errorMessage = uiState.recoverError,
                    modifier = Modifier.testTag("recover_password_input")
                )
                Spacer(Modifier.height(spacing.lg))
                GradientPillButton(
                    text = "Reset Kata Sandi & Masuk",
                    onClick = { viewModel.submitRecovery(onAuthenticated) },
                    morphState = if (uiState.recoverLoading) ButtonMorphState.Loading else ButtonMorphState.Idle,
                    modifier = Modifier.testTag("recover_submit_button")
                )
                Spacer(Modifier.height(spacing.base))
            }
        }
    }
}

@Composable
private fun AuthSegmentedTabs(
    isRegister: Boolean,
    onSelect: (Boolean) -> Unit
) {
    val colors = LNTheme.colors
    val haptic = LocalHapticFeedback.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(LNTheme.shapes.pill)
            .background(colors.elevated.copy(alpha = 0.7f))
            .border(1.dp, colors.outline, LNTheme.shapes.pill)
            .padding(4.dp)
    ) {
        val halfWidth = maxWidth / 2
        val indicatorOffset by animateDpAsState(
            targetValue = if (isRegister) halfWidth else 0.dp,
            animationSpec = AppMotion.standardSpring(),
            label = "tab_slide"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .size(width = halfWidth, height = 40.dp)
                .clip(LNTheme.shapes.pill)
                .background(colors.primaryBrush)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            val loginTextColor by animateColorAsState(
                targetValue = if (!isRegister) Color.White else colors.textSecondary,
                label = "login_tab_color"
            )
            val registerTextColor by animateColorAsState(
                targetValue = if (isRegister) Color.White else colors.textSecondary,
                label = "reg_tab_color"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(LNTheme.shapes.pill)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(false)
                    }
                    .testTag("auth_tab_login"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.auth_tab_login),
                    style = MaterialTheme.typography.labelLarge,
                    color = loginTextColor,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(LNTheme.shapes.pill)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(true)
                    }
                    .testTag("auth_tab_register"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.auth_tab_register),
                    style = MaterialTheme.typography.labelLarge,
                    color = registerTextColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun UsernameStatusBadge(status: UsernameAvailability) {
    val colors = LNTheme.colors
    when (status) {
        UsernameAvailability.Idle -> Unit
        UsernameAvailability.Checking -> {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colors.primaryEnd
            )
        }
        UsernameAvailability.Available -> {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Username tersedia",
                tint = colors.online,
                modifier = Modifier.size(20.dp)
            )
        }
        is UsernameAvailability.Unavailable,
        is UsernameAvailability.Invalid -> {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Username tidak tersedia",
                tint = colors.danger,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
