package com.yuval.medtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.ui.theme.LocalStatusColors

/* Debug only: mock-ups for "Record all" in the day-end review. */

@Composable
private fun RNote(text: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("MOCK-UP NOTE: $text", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun RCaption(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

@Composable
private fun RTag(text: String) {
    val c = MaterialTheme.colorScheme
    Text(text, style = MaterialTheme.typography.labelLarge, color = c.onSecondaryContainer,
        modifier = Modifier.background(c.secondaryContainer, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
}

private data class RItem(val who: String, val what: String, val part: String, val time: String, val tag: String? = null)

private val yesterday = listOf(RItem("Juli", "Vitamin D · 1 drop", "Evening", "20:00"))
private val today = listOf(
    RItem("Omri", "Mounjaro · 5 ml", "Morning", "08:00", "#2 right"),
    RItem("Kaizy", "Apoquel · 1 pill", "Morning", "08:00"),
)

@Composable
private fun ReviewCardMock() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Day-end review", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                FilledTonalButton({}) { Text("Record all") }
                Spacer(Modifier.width(6.dp))
                OutlinedButton({}) { Text("Skip all") }
            }
            Text("These slots were not recorded. One person's answers apply for everyone.", style = MaterialTheme.typography.bodySmall)
            listOf("Yesterday" to yesterday, "Today" to today).forEach { (day, list) ->
                Text(day, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                list.forEach { i ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text("${i.who} · ${i.what}", style = MaterialTheme.typography.bodyLarge)
                        i.tag?.let { RTag(it) }
                        Text("${i.part} · Not recorded", style = MaterialTheme.typography.bodySmall, color = LocalStatusColors.current.amber)
                        Row { TextButton({}) { Text("Skip") }; TextButton({}) { Text("Record late") }; TextButton({}) { Text("Leave as not recorded") } }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordAllDialogMock(picked: Boolean, unticked: Int = -1) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Record all", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.padding(4.dp))
            Text("Doses", style = MaterialTheme.typography.titleSmall)
            val all = listOf("Yesterday" to yesterday[0], "Today" to today[0], "Today" to today[1])
            all.forEachIndexed { n, (day, i) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(n != unticked, {})
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i.who} · ${i.what}")
                            i.tag?.let { Spacer(Modifier.width(6.dp)); RTag(it) }
                        }
                        Text("$day · ${i.part}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Time given", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(!picked, {})
                Column {
                    Text("Each at its usual time")
                    Text("Evening 20:00, Morning 08:00", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(picked, {})
                Column(Modifier.weight(1f)) {
                    Text("At a time I pick")
                    Text("Each dose on the day it was due", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (picked) OutlinedButton({}) { Text("09:30") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton({}) { Text("Cancel") }
                TextButton({}) { Text(if (unticked >= 0) "Record 2" else "Record 3") }
            }
        }
    }
}

@Composable
fun ReviewRecordAllPreview(step: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (step == 1) {
            RCaption("Day-end review")
            ReviewCardMock()
            RNote("\"Record all\" appears next to \"Skip all\" when 2 or more doses are waiting.")
        } else if (step == 3) {
            RCaption("Tapping Record all")
            RecordAllDialogMock(picked = false)
            RNote("all doses start ticked. Usual time = each dose's reminder time on the day it was due.")
            RCaption("After recording")
            Snack()
            RNote("the recorded doses leave the review, and Mounjaro's note moves on to #3 left as with any recorded dose.")
        } else {
            RCaption("At a time I pick, one dose unticked")
            RecordAllDialogMock(picked = true, unticked = 2)
            RNote("tapping 09:30 opens the clock picker (time only). Yesterday's dose is recorded at 09:30 yesterday, today's at 09:30 today. Kaizy's Apoquel is unticked, so it stays in the review.")
            RCaption("If a rule you set would be broken")
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Record anyway?", style = MaterialTheme.typography.headlineSmall)
                    Text("Omri · Mounjaro: at least 6 days between doses (last given 4 days before).")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton({}) { Text("Cancel") }; TextButton({}) { Text("Record anyway") }
                    }
                }
            }
            RNote("same question as Record all due on Today. Cancel records none of them.")
            if (false) Surface(color = MaterialTheme.colorScheme.inverseSurface, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recorded 2 doses", color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
                    TextButton({}) { Text("Undo", color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun Snack() {
    Surface(color = MaterialTheme.colorScheme.inverseSurface, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Recorded 3 doses", color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
            TextButton({}) { Text("Undo", color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight.SemiBold) }
        }
    }
}
