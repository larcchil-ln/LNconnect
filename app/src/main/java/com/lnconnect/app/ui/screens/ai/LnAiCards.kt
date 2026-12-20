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
        "movies" -> LnAiMoviesCard(card)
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

// ---------------------------------------------------------------- Film bioskop

@Composable
private fun LnAiMoviesCard(card: AiCardDto) {
    if (card.items.isEmpty()) return
    val colors = LNTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Text(
            card.title ?: "Film yang lagi tayang",
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        card.items.forEachIndexed { index, item ->
            LnAiMovieRow(index + 1, item)
            if (index < card.items.lastIndex) {
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(colors.outline))
            }
        }
    }
}

@Composable
private fun LnAiMovieRow(number: Int, item: AiNewsItemDto) {
    val colors = LNTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(width = 92.dp, height = 138.dp).clip(RoundedCornerShape(14.dp)).background(colors.outline),
            contentAlignment = Alignment.Center
        ) {
            if (!item.poster.isNullOrBlank()) {
                AsyncImage(
                    model = item.poster,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 92.dp, height = 138.dp)
                )
            } else {
                Text("🎬", fontSize = 30.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "$number. ${item.title}",
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.genres.isNullOrBlank()) {
                Text(
                    item.genres,
                    color = colors.primaryStart,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(colors.primaryStart.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            val points = buildList {
                if (!item.overview.isNullOrBlank()) add(item.overview)
                item.runtime?.takeIf { it > 0 }?.let { add("Durasi sekitar ${it / 60} jam ${it % 60} menit.") }
                item.rating?.let { add("Rating ${String.format(java.util.Locale.US, "%.1f", it)}/10.") }
            }
            points.forEach { point ->
                Row {
                    Text("•", color = colors.textSecondary, fontSize = 13.sp, modifier = Modifier.width(14.dp))
                    Text(point, color = colors.textSecondary, fontSize = 13.sp)
                }
            }
        }
    }
}
