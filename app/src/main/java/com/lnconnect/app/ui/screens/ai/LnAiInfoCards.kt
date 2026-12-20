package com.lnconnect.app.ui.screens.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnconnect.app.ui.screens.chatroom.MarkdownText
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Kartu informasi yang ditulis model AI sebagai blok ```ln-card { JSON } ``` dan digambar native oleh aplikasi.
 * Jenis: explain (tab gaya bahasa), movie, steps, facts, compare. Jenis tak dikenal atau JSON rusak -> tidak ditampilkan.
 */
@Serializable
data class LnInfoCard(
    val type: String = "",
    val title: String? = null,
    val subtitle: String? = null,
    val emoji: String? = null,
    val tabs: List<LnInfoTab> = emptyList(),
    val items: List<LnInfoItem> = emptyList()
)

@Serializable
data class LnInfoTab(val label: String = "", val emoji: String? = null, val text: String = "")

@Serializable
data class LnInfoItem(
    val title: String = "",
    val meta: String? = null,
    val text: String = "",
    val emoji: String? = null,
    val tag: String? = null
)

object LnInfoCardParser {
    val SUPPORTED = setOf("explain", "movie", "steps", "facts", "compare")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private val LEADING_NUMBER = Regex("^\\s*(?:langkah\\s*)?\\d{1,2}\\s*[.):\\-–]\\s*", RegexOption.IGNORE_CASE)

    /** Model kadang menulis "1. Judul" padahal kartu sudah memberi badge angka -> nomor tampil dobel. */
    fun stripLeadingNumber(title: String): String = title.replace(LEADING_NUMBER, "")

    /** @return kartu valid, atau null bila JSON rusak / jenisnya tidak dikenal / isinya kosong. */
    fun parse(raw: String): LnInfoCard? {
        val card = runCatching { json.decodeFromString(LnInfoCard.serializer(), raw.trim()) }.getOrNull() ?: return null
        val type = card.type.trim().lowercase()
        if (type !in SUPPORTED) return null
        val cleanTabs = card.tabs.filter { it.text.isNotBlank() }.take(4)
        val cleanItems = card.items
            .map { it.copy(title = stripLeadingNumber(it.title).trim(), text = it.text.trim()) }
            .filter { it.title.isNotBlank() || it.text.isNotBlank() }
            .take(8)
        val hasContent = if (type == "explain") cleanTabs.isNotEmpty() else cleanItems.isNotEmpty()
        if (!hasContent) return null
        return card.copy(type = type, tabs = cleanTabs, items = cleanItems)
    }
}

// ---------------------------------------------------------------- Tampilan

@Composable
fun LnAiInfoCardView(rawJson: String) {
    val card = remember(rawJson) { LnInfoCardParser.parse(rawJson) }
    val colors = LNTheme.colors
    if (card == null) {
        Text(
            "Kartunya tidak bisa ditampilkan. Coba minta lagi.",
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall
        )
        return
    }
    Surface(
        color = colors.surface.copy(alpha = 0.7f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.8.dp, colors.outline),
        modifier = Modifier.fillMaxWidth().testTag("ln_ai_info_card")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CardHeader(card)
            when (card.type) {
                "explain" -> ExplainBody(card.tabs)
                "movie" -> MovieBody(card.items)
                "steps" -> StepsBody(card.items)
                "facts" -> FactsBody(card.items)
                "compare" -> CompareBody(card.items)
            }
        }
    }
}

/** Placeholder berdenyut selagi kartu masih ditulis model (JSON belum lengkap). */
@Composable
fun LnAiInfoCardSkeleton() {
    val colors = LNTheme.colors
    val pulse by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.35f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "skeletonAlpha"
    )
    Surface(
        color = colors.surface.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.8.dp, colors.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🃏 Menyiapkan kartu...", color = colors.textSecondary, style = MaterialTheme.typography.labelLarge)
            listOf(0.9f, 0.7f, 0.8f).forEach { w ->
                Box(Modifier.fillMaxWidth(w).height(10.dp).clip(RoundedCornerShape(5.dp)).alpha(pulse).background(colors.shimmerBase))
            }
        }
    }
}

@Composable
private fun CardHeader(card: LnInfoCard) {
    val colors = LNTheme.colors
    val bounce by rememberInfiniteTransition(label = "emoji").animateFloat(
        initialValue = 1f, targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "emojiScale"
    )
    if (card.title.isNullOrBlank() && card.emoji.isNullOrBlank()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!card.emoji.isNullOrBlank()) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(colors.primaryStart.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(card.emoji, fontSize = 22.sp, modifier = Modifier.scale(bounce))
            }
            Box(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            if (!card.title.isNullOrBlank()) {
                Text(card.title, color = colors.textPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (!card.subtitle.isNullOrBlank()) {
                Text(card.subtitle, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Memunculkan isi satu per satu (geser naik + memudar) supaya kartu terasa hidup. */
@Composable
private fun Reveal(index: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(index * 90L); shown = true }
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 4 }
    ) { content() }
}

@Composable
private fun ExplainBody(tabs: List<LnInfoTab>) {
    val colors = LNTheme.colors
    var selected by remember { mutableStateOf(0) }
    val index = selected.coerceIn(0, tabs.lastIndex)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tabs.forEachIndexed { i, tab ->
            val active = i == index
            Row(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (active) colors.primaryStart else androidx.compose.ui.graphics.Color.Transparent)
                    .border(1.dp, if (active) androidx.compose.ui.graphics.Color.Transparent else colors.outline, RoundedCornerShape(50))
                    .clickable { selected = i }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val label = listOfNotNull(tab.emoji?.takeIf { it.isNotBlank() }, tab.label.ifBlank { "Versi ${i + 1}" }).joinToString(" ")
                Text(
                    label,
                    color = if (active) androidx.compose.ui.graphics.Color.White else colors.textSecondary,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    }
    Crossfade(targetState = index, animationSpec = tween(280), label = "explainTab") { i ->
        Box(Modifier.fillMaxWidth().padding(top = 2.dp)) { MarkdownText(tabs[i].text) }
    }
}

@Composable
private fun MovieBody(items: List<LnInfoItem>) {
    val colors = LNTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEachIndexed { i, item ->
            Reveal(i) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.background.copy(alpha = 0.35f)).padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        Modifier.size(width = 46.dp, height = 62.dp).clip(RoundedCornerShape(8.dp))
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(colors.primaryEnd.copy(alpha = 0.55f), colors.primaryStart.copy(alpha = 0.55f)))),
                        contentAlignment = Alignment.Center
                    ) { Text(item.emoji?.takeIf { it.isNotBlank() } ?: "🎬", fontSize = 24.sp) }
                    Box(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.title, color = colors.textPrimary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (!item.meta.isNullOrBlank()) {
                            Text(item.meta, color = colors.textSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                        if (item.text.isNotBlank()) {
                            Text(item.text, color = colors.textPrimary, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!item.tag.isNullOrBlank()) {
                            Text(
                                item.tag,
                                color = colors.primaryStart,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.primaryStart.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepsBody(items: List<LnInfoItem>) {
    val colors = LNTheme.colors
    Column {
        items.forEachIndexed { i, item ->
            Reveal(i) {
                Row(Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(30.dp)) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(colors.primaryStart),
                            contentAlignment = Alignment.Center
                        ) {
                            val mark = item.emoji?.takeIf { it.isNotBlank() }
                            Text(mark ?: "${i + 1}", color = androidx.compose.ui.graphics.Color.White, fontSize = if (mark != null) 14.sp else 13.sp, fontWeight = FontWeight.Bold)
                        }
                        if (i < items.lastIndex) {
                            Box(Modifier.width(2.dp).height(26.dp).background(colors.outline))
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (item.title.isNotBlank()) {
                            Text(item.title, color = colors.textPrimary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        if (item.text.isNotBlank()) {
                            Text(item.text, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FactsBody(items: List<LnInfoItem>) {
    val colors = LNTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { col, item ->
                    Box(Modifier.weight(1f)) {
                        Reveal(row * 2 + col) {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.background.copy(alpha = 0.35f)).padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(listOfNotNull(item.emoji?.takeIf { it.isNotBlank() }, item.title).joinToString(" "), color = colors.textSecondary, style = MaterialTheme.typography.labelMedium)
                                Text(item.text, color = colors.textPrimary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CompareBody(items: List<LnInfoItem>) {
    val colors = LNTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.take(3).forEachIndexed { i, item ->
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Reveal(i) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.background.copy(alpha = 0.35f)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(listOfNotNull(item.emoji?.takeIf { it.isNotBlank() }, item.title).joinToString(" "), color = colors.primaryStart, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        item.text.split('\n').map { it.trim().trimStart('-', '•', '*').trim() }.filter { it.isNotEmpty() }.forEach { point ->
                            Text("• $point", color = colors.textPrimary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
