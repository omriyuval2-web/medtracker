package com.yuval.medtracker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * The large clock showing the chosen time, with its day underneath and an optional [caption]
 * ("Now", "15 min ago"). Each time [pulse] changes, the clock gives one soft ping, and a new
 * time slides in.
 */
@Composable
fun TimeClock(at: Long, pulse: Int, caption: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val flash = remember { Animatable(0f) }
    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        // One soft "ping": a quick, light swell that fades back.
        flash.snapTo(0f)
        flash.animateTo(0f, keyframes {
            durationMillis = 500
            1f at 100
            0f at 500
        })
    }
    val f = flash.value
    val scheme = MaterialTheme.colorScheme
    val date = localDate(at)
    val today = LocalDate.now()
    val dayText = when (date) {
        today, today.minusDays(1) -> stringResource(R.string.record_clock_day, context.fmtDayHeader(date), fmtShortDay(date))
        else -> context.fmtDayHeader(date)
    }
    Surface(
        color = lerp(scheme.primaryContainer, scheme.inversePrimary, f * 0.6f),
        contentColor = scheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth().scale(1f + 0.025f * f),
    ) {
        Column(
            Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AnimatedContent(
                targetState = fmtClock(at),
                transitionSpec = {
                    (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
                },
                label = "clock",
            ) { time ->
                Text(time, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Text(dayText, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (caption != null) Text(caption, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

// Material date pickers work in UTC midnight milliseconds.
private fun LocalDate.toUtcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * One "Custom" dialog for both the date and the time. It opens on the time; the date is shown
 * above it as a tappable button that opens a calendar (no later than today) and then returns here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDateTimeDialog(initial: Long, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(initial).atZone(zone)
    var date by remember { mutableStateOf(start.toLocalDate()) }
    var showCalendar by remember { mutableStateOf(false) }
    val timeState = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = true)

    if (showCalendar) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = date.toUtcMillis(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = !utcTimeMillis.utcDate().isAfter(LocalDate.now(zone))
                override fun isSelectableYear(year: Int) = year <= LocalDate.now(zone).year
            },
        )
        DatePickerDialog(
            onDismissRequest = { showCalendar = false },
            confirmButton = {
                TextButton(
                    enabled = dateState.selectedDateMillis != null,
                    onClick = {
                        dateState.selectedDateMillis?.let { date = it.utcDate() }
                        showCalendar = false
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showCalendar = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = dateState) }
    } else {
        val today = LocalDate.now(zone)
        val dateText = when (date) {
            today, today.minusDays(1) -> stringResource(R.string.record_clock_day, context.fmtDayHeader(date), fmtShortDay(date))
            else -> fmtShortDay(date)
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                // The date, tappable: opens the calendar.
                OutlinedButton(onClick = { showCalendar = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.DateRange, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(dateText, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.record_change_date), style = MaterialTheme.typography.labelLarge)
                }
            },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    onPicked(LocalDateTime.of(date, LocalTime.of(timeState.hour, timeState.minute)).atZone(zone).toInstant().toEpochMilli())
                    onDismiss()
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
