package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ID_LOCALE = Locale("id", "ID")
private val DAY_NAME = DateTimeFormatter.ofPattern("EEE", ID_LOCALE)
private val MONTH_NAME = DateTimeFormatter.ofPattern("MMM", ID_LOCALE)
val SCHEDULE_SUMMARY_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM 'pukul' HH:mm", ID_LOCALE)

/** Server menerima jadwal maksimal 30 hari ke depan. */
const val SCHEDULE_MAX_DAYS = 30L

/** Strip tanggal + kalender + roda jam dan menit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeSchedulePicker(value: LocalDateTime, onChange: (LocalDateTime) -> Unit) {
    val colors = LNTheme.colors
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val days = remember(today) { (0L..SCHEDULE_MAX_DAYS).map { today.plusDays(it) } }
    val dayState = rememberLazyListState(
        initialFirstVisibleItemIndex = days.indexOf(value.toLocalDate()).coerceAtLeast(0)
    )
    var showCalendar by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(value)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Tanggal",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showCalendar = true }) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = colors.primaryEnd)
                Text(" Buka kalender", color = colors.primaryEnd)
            }
        }
        LazyRow(state = dayState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(days) { index, date ->
                val selected = date == value.toLocalDate()
                val shape = RoundedCornerShape(16.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(62.dp)
                        .clip(shape)
                        .then(
                            if (selected) Modifier.background(colors.primaryBrush, shape)
                            else Modifier.background(colors.elevated, shape)
                        )
                        .clickable { onChange(date.atTime(value.toLocalTime())) }
                        .padding(vertical = 10.dp)
                ) {
                    val main = if (selected) Color.White else colors.textPrimary
                    val sub = if (selected) Color.White.copy(alpha = 0.85f) else colors.textSecondary
                    Text(
                        text = when (index) {
                            0 -> "Hari ini"
                            1 -> "Besok"
                            else -> date.format(DAY_NAME)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = sub,
                        maxLines = 1
                    )
                    Text(
                        text = date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = main
                    )
                    Text(date.format(MONTH_NAME), style = MaterialTheme.typography.labelSmall, color = sub)
                }
            }
        }

        Text("Jam", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.primaryEnd.copy(alpha = 0.16f))
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberWheel(24, value.hour) { onChange(latest.withHour(it)) }
                Text(
                    text = ":",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NumberWheel(60, value.minute) { onChange(latest.withMinute(it)) }
            }
        }
    }

    if (showCalendar) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return date in days
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showCalendar = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        onChange(date.atTime(value.toLocalTime()))
                        scope.launch { dayState.animateScrollToItem(days.indexOf(date).coerceAtLeast(0)) }
                    }
                    showCalendar = false
                }) { Text("Pilih") }
            },
            dismissButton = { TextButton(onClick = { showCalendar = false }) { Text("Batal") } }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumberWheel(count: Int, initial: Int, onSelected: (Int) -> Unit) {
    val colors = LNTheme.colors
    val itemHeight = 48.dp
    val itemPx = with(LocalDensity.current) { itemHeight.toPx() }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initial)
    val scope = rememberCoroutineScope()
    val selected by remember {
        derivedStateOf {
            val extra = if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0
            (state.firstVisibleItemIndex + extra).coerceIn(0, count - 1)
        }
    }
    val callback by rememberUpdatedState(onSelected)
    LaunchedEffect(state) {
        snapshotFlow { selected }.collect { callback(it) }
    }

    LazyColumn(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(vertical = itemHeight),
        modifier = Modifier
            .width(84.dp)
            .height(itemHeight * 3)
    ) {
        items(count) { number ->
            val active = number == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clickable { scope.launch { state.animateScrollToItem(number) } }
            ) {
                Text(
                    text = number.toString().padStart(2, '0'),
                    style = if (active) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.titleMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) colors.textPrimary else colors.textMuted
                )
            }
        }
    }
}
