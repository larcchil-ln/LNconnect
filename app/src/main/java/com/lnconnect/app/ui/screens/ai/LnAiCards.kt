package com.lnconnect.app.ui.screens.ai

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lnconnect.app.data.api.AiCardDto
import com.lnconnect.app.data.api.AiNewsItemDto
import com.lnconnect.app.ui.screens.chatroom.LinkPreviewEntryPoint
import com.lnconnect.app.ui.theme.LNTheme
import dagger.hilt.android.EntryPointAccessors

/** Kartu visual yang dikirim server bersama jawaban LN AI (cuaca & berita). Tipe tak dikenal diabaikan. */
@Composable
fun LnAiCard(card: AiCardDto) {
    when (card.type) {
        "weather" -> LnAiWeatherCard(card)
        "news" -> LnAiNewsCard(card)
        else -> Unit
    }
}

private fun formatMm(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(java.util.Locale.US, "%.1f", value)

// ---------------------------------------------------------------- Cuaca

@Composable
private fun LnAiWeatherCard(card: AiCardDto) {
    val colors = LNTheme.colors
    val now = card.current ?: return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.elevated,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                card.location.orEmpty(),
                color = colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(now.emoji, fontSize = 54.sp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("${now.temp}°C", color = colors.textPrimary, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                    Text(now.text, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("Terasa ${now.feels}°C • per ${now.time}", color = colors.textSecondary, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                WeatherStat("💧", "${now.humidity}%", "Lembap", Modifier.weight(1f))
                WeatherStat("💨", "${now.wind} km/j", "Angin", Modifier.weight(1f))
                WeatherStat("☔", "${formatMm(now.rain)} mm", "Hujan", Modifier.weight(1f))
            }
            if (card.days.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
                card.days.forEach { day ->
                    Row(
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            day.label,
                            Modifier.weight(1f),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(day.emoji, fontSize = 20.sp)
                        Text(
                            "${day.min}–${day.max}°",
                            Modifier.width(72.dp),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End
                        )
                        Text(
                            day.rain?.let { "☔ $it%" } ?: "",
                            Modifier.width(60.dp),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherStat(icon: String, value: String, label: String, modifier: Modifier = Modifier) {
    val colors = LNTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 18.sp)
        Text(value, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = colors.textSecondary, fontSize = 11.sp)
    }
}

// ---------------------------------------------------------------- Berita

@Composable
private fun LnAiNewsCard(card: AiCardDto) {
    if (card.items.isEmpty()) return
    val colors = LNTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Text(
            card.title ?: "Berita",
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        card.items.forEach { item ->
            LnAiNewsItem(item)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun LnAiNewsItem(item: AiNewsItemDto) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    val helper = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            LinkPreviewEntryPoint::class.java
        ).linkPreviewHelper()
    }
    // Gambar diambil dari pratinjau tautan artikel (og:image); jika gagal tampil ikon koran.
    val imageUrl by produceState<String?>(initialValue = helper.getCached(item.url)?.imageUrl, key1 = item.url) {
        if (value == null) value = runCatching { helper.fetchPreview(item.url).imageUrl }.getOrNull()
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.elevated)
            .clickable {
                if (item.url.startsWith("http://") || item.url.startsWith("https://")) {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                    } catch (_: ActivityNotFoundException) { /* tidak ada peramban */ }
                }
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).background(colors.outline),
            contentAlignment = Alignment.Center
        ) {
            val url = imageUrl
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(84.dp)
                )
            } else {
                Text("📰", fontSize = 28.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull(item.source.takeIf { it.isNotBlank() }, item.date).joinToString(" • "),
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
