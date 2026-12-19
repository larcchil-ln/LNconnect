package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnconnect.app.ui.theme.LNTheme

private data class AskMode(val key: String, val label: String, val icon: ImageVector)

private val AskModes = listOf(
    AskMode("answer", "Jawab", Icons.Rounded.AutoAwesome),
    AskMode("simple", "Sederhanakan", Icons.Rounded.Lightbulb),
    AskMode("translate", "Terjemahkan", Icons.Rounded.Translate),
    AskMode("reply", "Saran balasan", Icons.AutoMirrored.Rounded.Reply)
)

/**
 * Panel "Tanya LN AI": muncul dari pesan di chat, menampilkan pesan yang ditanyakan,
 * lalu jawaban AI lengkap dengan aksi Salin & Kirim ke chat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskAiSheet(
    state: AskAiState,
    onDismiss: () -> Unit,
    onModeSelected: (String) -> Unit,
    onCustomQuestion: (String) -> Unit,
    onRetry: () -> Unit,
    onSend: (String) -> Unit,
    onCopied: () -> Unit
) {
    val colors = LNTheme.colors
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var custom by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        shape = LNTheme.shapes.sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp)
        ) {
            AskAiHeader(onClose = onDismiss)
            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuotedMessageCard(sender = state.message.senderName, body = state.message.body)

                ModeChips(selected = state.mode, enabled = !state.isLoading, onSelect = onModeSelected)

                AnimatedContent(
                    targetState = when {
                        state.isLoading -> "loading"
                        state.error != null -> "error"
                        else -> "answer"
                    },
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                    label = "ask_ai_content"
                ) { phase ->
                    when (phase) {
                        "loading" -> ThinkingCard()
                        "error" -> ErrorCard(message = state.error.orEmpty(), onRetry = onRetry)
                        else -> {
                            val answer = state.answer.orEmpty()
                            if (state.mode == "reply") {
                                ReplyOptions(answer = answer, onPick = onSend, sent = state.sent)
                            } else {
                                AnswerCard(
                                    answer = answer,
                                    sent = state.sent,
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(answer))
                                        onCopied()
                                    },
                                    onSend = { onSend(answer) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            CustomQuestionField(
                value = custom,
                enabled = !state.isLoading,
                onValueChange = { custom = it },
                onSubmit = {
                    if (custom.isNotBlank()) {
                        onCustomQuestion(custom)
                        custom = ""
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "LN AI bisa keliru. Cek lagi untuk info penting seperti kesehatan, hukum, atau keuangan.",
                color = colors.textMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun AskAiHeader(onClose: () -> Unit) {
    val colors = LNTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.primaryBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Tanya LN AI", color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Jawaban langsung di dalam chat", color = colors.textSecondary, fontSize = 12.sp)
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag("ask_ai_close")) {
            Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = colors.iconSecondary)
        }
    }
}

@Composable
private fun QuotedMessageCard(sender: String, body: String) {
    val colors = LNTheme.colors
    Surface(
        color = colors.elevated,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.primaryBrush)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(sender, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(body, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ModeChips(selected: String, enabled: Boolean, onSelect: (String) -> Unit) {
    val colors = LNTheme.colors
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AskModes.forEach { mode ->
            val isSelected = mode.key == selected
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .then(
                        if (isSelected) Modifier.background(colors.primaryBrush)
                        else Modifier.background(colors.elevated)
                    )
                    .clickable(enabled = enabled) { onSelect(mode.key) }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("ask_mode_${mode.key}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    mode.icon,
                    contentDescription = null,
                    tint = if (isSelected) Color.White else colors.iconSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    mode.label,
                    color = if (isSelected) Color.White else colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ThinkingCard() {
    val colors = LNTheme.colors
    val transition = rememberInfiniteTransition(label = "ask_ai_shimmer")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "ask_ai_pulse"
    )
    Surface(
        color = colors.elevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp).alpha(pulse))
                Spacer(Modifier.width(8.dp))
                Text("LN AI sedang berpikir…", color = colors.textSecondary, fontSize = 13.sp)
            }
            listOf(1f, 0.92f, 0.6f).forEach { w ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth(w)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .alpha(pulse)
                        .background(colors.shimmerBase)
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    val colors = LNTheme.colors
    Surface(
        color = colors.danger.copy(alpha = 0.10f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(message, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp)
            }
            PillAction(label = "Coba lagi", icon = Icons.Rounded.Refresh, filled = false, onClick = onRetry)
        }
    }
}

@Composable
private fun AnswerCard(answer: String, sent: Boolean, onCopy: () -> Unit, onSend: () -> Unit) {
    val colors = LNTheme.colors
    Surface(
        color = colors.elevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Jawaban LN AI", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            MarkdownText(answer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillAction(label = "Salin", icon = Icons.Rounded.ContentCopy, filled = false, onClick = onCopy)
                PillAction(
                    label = if (sent) "Terkirim" else "Kirim ke chat",
                    icon = if (sent) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send,
                    filled = !sent,
                    enabled = !sent,
                    onClick = onSend
                )
            }
        }
    }
}

/** Mode "Saran balasan": tiap pilihan bisa diketuk untuk langsung dikirim ke chat. */
@Composable
private fun ReplyOptions(answer: String, onPick: (String) -> Unit, sent: Boolean) {
    val colors = LNTheme.colors
    val options = remember(answer) {
        answer.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.replace(Regex("^(\\d+[.)]|[-*•])\\s*"), "").replace("**", "").trim().trim('"', '“', '”') }
            .filter { it.isNotEmpty() }
            .take(3)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (sent) "Balasan terkirim ✓" else "Ketuk salah satu untuk mengirim",
            color = colors.textSecondary,
            fontSize = 12.sp
        )
        options.forEach { option ->
            Surface(
                color = colors.elevated,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = !sent) { onPick(option) }
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(option, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim", tint = colors.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PillAction(
    label: String,
    icon: ImageVector,
    filled: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val colors = LNTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(
                if (filled) Modifier.background(colors.primaryBrush)
                else Modifier.background(colors.surface)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) Color.White else colors.iconPrimary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (filled) Color.White else colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CustomQuestionField(value: String, enabled: Boolean, onValueChange: (String) -> Unit, onSubmit: () -> Unit) {
    val colors = LNTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        placeholder = { Text("Tanya hal lain tentang pesan ini…", color = colors.textMuted, fontSize = 14.sp) },
        trailingIcon = {
            IconButton(onClick = onSubmit, enabled = enabled && value.isNotBlank()) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Tanya",
                    tint = if (value.isNotBlank()) colors.accent else colors.iconSecondary
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSubmit() }),
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.outline,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            cursorColor = colors.accent
        ),
        modifier = Modifier.fillMaxWidth().testTag("ask_ai_custom_field")
    )
}

/** Render markdown ringan: **tebal**, daftar "- " / "1." dan paragraf. */
@Composable
internal fun MarkdownText(text: String) {
    val colors = LNTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        text.lines().forEach { raw ->
            val line = raw.trimEnd()
            if (line.isBlank()) return@forEach
            val bullet = Regex("^\\s*[-*•]\\s+(.*)$").find(line)
            val numbered = Regex("^\\s*(\\d+[.)])\\s+(.*)$").find(line)
            val heading = Regex("^#{1,6}\\s+(.*)$").find(line)
            when {
                bullet != null -> Row {
                    Text("•", color = colors.accent, fontSize = 15.sp, modifier = Modifier.width(18.dp))
                    Text(inlineBold(bullet.groupValues[1], colors.textPrimary), color = colors.textPrimary, fontSize = 15.sp, lineHeight = 22.sp)
                }
                numbered != null -> Row {
                    Text(numbered.groupValues[1], color = colors.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(26.dp))
                    Text(inlineBold(numbered.groupValues[2], colors.textPrimary), color = colors.textPrimary, fontSize = 15.sp, lineHeight = 22.sp)
                }
                heading != null -> Text(
                    inlineBold(heading.groupValues[1], colors.textPrimary),
                    color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp
                )
                else -> Text(inlineBold(line, colors.textPrimary), color = colors.textPrimary, fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
    }
}

private fun inlineBold(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { index, part ->
        if (index % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = color)) { append(part) }
        else append(part)
    }
}
