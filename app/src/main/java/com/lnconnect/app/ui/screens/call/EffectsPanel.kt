package com.lnconnect.app.ui.screens.call

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnconnect.app.call.VideoEffects
import com.lnconnect.app.ui.theme.LNTheme

private class Choice(
    val label: String,
    val symbol: String,
    val color: Long,
    val selected: Boolean,
    val onClick: () -> Unit
)

@Composable
fun EffectsPanel(
    effects: VideoEffects,
    sticker: String,
    onEffects: (VideoEffects) -> Unit,
    onSticker: (String) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val accent = LNTheme.colors.primaryStart

    val choices: List<Choice> = when (tab) {
        0 -> buildList {
            add(Choice("Tanpa", "⊘", 0xFF3A3F45, effects.warp.isEmpty() && sticker.isEmpty()) {
                onEffects(effects.copy(warp = ""))
                onSticker("")
            })
            listOf(
                Triple("goof", "Goof" to "🤪", 0xFF25C46A),
                Triple("mata", "Mata Besar" to "👀", 0xFF3D8BFF),
                Triple("tembem", "Tembem" to "😊", 0xFFFFB238),
                Triple("tirus", "Tirus" to "🙂", 0xFFF4669B),
                Triple("hidung", "Hidung" to "👃", 0xFFE08A5B),
                Triple("mulut", "Mulut" to "👄", 0xFFE5484D),
                Triple("alien", "Alien" to "👽", 0xFF7B61FF)
            ).forEach { (id, text, color) ->
                add(Choice(text.first, text.second, color, effects.warp == id) {
                    onEffects(effects.copy(warp = id))
                    onSticker("")
                })
            }
            val symbols = mapOf(
                "anjing" to "🐶", "kucing" to "🐱", "kelinci" to "🐰", "keren" to "😎",
                "raja" to "👑", "kumis" to "🥸", "badut" to "🤡", "cinta" to "😍"
            )
            FaceFilterOptions.filter { it.first.isNotEmpty() }.forEach { (id, label) ->
                add(Choice(label, symbols[id].orEmpty(), 0xFF4A5058, sticker == id) {
                    onEffects(effects.copy(warp = ""))
                    onSticker(id)
                })
            }
        }
        1 -> buildList {
            add(Choice("Tanpa", "⊘", 0xFF3A3F45, effects.color.isEmpty() && !effects.beauty) {
                onEffects(effects.copy(color = "", beauty = false))
            })
            add(Choice("Percantik", "✨", 0xFFF4669B, effects.beauty) {
                onEffects(effects.copy(beauty = !effects.beauty))
            })
            listOf(
                Triple("cerah", "Cerah" to "☀️", 0xFFFFC94D),
                Triple("hangat", "Hangat" to "🔥", 0xFFE8753A),
                Triple("sejuk", "Sejuk" to "❄️", 0xFF3D8BFF),
                Triple("bw", "Hitam Putih" to "◐", 0xFF6B7078),
                Triple("vintage", "Vintage" to "📷", 0xFF9C7A4F),
                Triple("vivid", "Tajam" to "🌈", 0xFF7B61FF)
            ).forEach { (id, text, color) ->
                add(Choice(text.first, text.second, color, effects.color == id) {
                    onEffects(effects.copy(color = id))
                })
            }
        }
        else -> listOf(
            Triple("", "Tanpa" to "⊘", 0xFF3A3F45),
            Triple("buram", "Buram" to "🌫️", 0xFF7D8894),
            Triple("senja", "Senja" to "🌇", 0xFFFA8C59),
            Triple("laut", "Laut" to "🌊", 0xFF2E8FB8),
            Triple("studio", "Studio" to "💡", 0xFF77777F),
            Triple("hutan", "Hutan" to "🌿", 0xFF4E8A4A)
        ).map { (id, text, color) ->
            Choice(text.first, text.second, color, effects.background == id) {
                onEffects(effects.copy(background = id))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        key(tab) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                choices.forEach { choice ->
                    Column(
                        modifier = Modifier
                            .width(66.dp)
                            .clickable(onClickLabel = choice.label, onClick = choice.onClick),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .border(2.5.dp, if (choice.selected) Color.White else Color.Transparent, CircleShape)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(Color(choice.color)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(choice.symbol, fontSize = 22.sp, color = Color.White)
                        }
                        Text(
                            text = choice.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Efek", "Filter", "Latar belakang").forEachIndexed { index, label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier
                        .clip(LNTheme.shapes.pill)
                        .background(if (tab == index) accent else Color.Transparent)
                        .clickable { tab = index }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}
