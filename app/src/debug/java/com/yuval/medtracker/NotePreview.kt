package com.yuval.medtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.HoldToRecordButton
import com.yuval.medtracker.ui.MedIconLead
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.todayPalette

/* Debug only: mock-ups for schedule notes (fixed note, alternate locations, count uses). */

private val nOmri = Recipient("o", "Omri", RecipientKind.PERSON, 0, "", false, null, null, null, emoji = "👨")
private val nJuli = Recipient("j", "Juli", RecipientKind.PERSON, 1, "", false, null, null, null, emoji = "👩")
private fun nm(name: String, icon: MedIcon, unit: String) = Medication(name, name, null, unit, emptyList(), "", null, null, null, false, true, emptyMap(), icon)
private val nMounjaro = nm("Mounjaro", MedIcon(IconShape.BOTTLE, IconSize.MEDIUM, "blue"), "ml")
private val nVitD = nm("Vitamin D", MedIcon(IconShape.ROUND, IconSize.SMALL, "yellow"), "drop")

@Composable
private fun NNote(text: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("MOCK-UP NOTE: $text", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun NCaption(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

/** The schedule note as a small tag next to the dose. */
@Composable
private fun NoteTag(text: String) {
    val c = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = c.onSecondaryContainer,
        modifier = Modifier.background(c.secondaryContainer, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
private fun DoseLine(m: Medication, dose: String, note: String?, sub: String?, button: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        MedIconLead(m, 22.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${m.name} · $dose", fontWeight = FontWeight.SemiBold)
                if (note != null) { Spacer(Modifier.width(8.dp)); NoteTag(note) }
            }
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (button != null) Button({}) { Text(button) }
    }
}

@Composable
private fun Group(title: String, color: Color, content: @Composable () -> Unit) {
    Surface(color = color, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

// ---------------- 1. Setting it up on the schedule ----------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleNoteSetupPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("←   Edit schedule", style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RecipientAvatar(nOmri, 26); Spacer(Modifier.width(8.dp))
            MedIconLead(nMounjaro, 20.dp); Text("Mounjaro · 5 ml · Once a week", fontWeight = FontWeight.SemiBold)
        }
        Text("… recipient, medication, dose, how often (as now) …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        SectionTitle("Note")
        OutlinedTextField("", {}, label = { Text("Fixed note (optional)") }, placeholder = { Text("e.g. with food") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Alternate locations", style = MaterialTheme.typography.titleSmall)
                Text("Moves to the next one with each recorded dose", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(true, {})
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("left", "right").forEach { InputChip(false, {}, label = { Text(it) }, trailingIcon = { Icon(Icons.Filled.Close, null) }) }
            AssistChip({}, label = { Text("Add") }, leadingIcon = { Icon(Icons.Filled.Add, null) })
        }
        OutlinedTextField("left", {}, label = { Text("Next dose") }, readOnly = true, singleLine = true,
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) }, modifier = Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Count uses", style = MaterialTheme.typography.titleSmall)
                Text("#1, #2 … then starts again at #1", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(true, {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField("4", {}, label = { Text("Uses in all") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField("#1", {}, label = { Text("Next dose") }, readOnly = true, singleLine = true,
                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) }, modifier = Modifier.weight(1f))
        }
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp)) {
                Text("Shown as", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NoteTag("#1 left"); Text("→"); NoteTag("#2 right"); Text("→"); NoteTag("#3 left"); Text("→"); NoteTag("#4 right"); Text("→"); NoteTag("#1 left")
                }
            }
        }
        NNote("all three are off on a new schedule. With only a fixed note it shows that text; with all three: \"with food · #1 left\". \"Next dose\" is also how you correct it later, e.g. if someone used the wrong side.")
    }
}

// ---------------- 2. Today, Schedules, reminder ----------------
@Composable
fun ScheduleNoteShownPreview() {
    val t = todayPalette()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Today", style = MaterialTheme.typography.headlineSmall)
        NCaption("Today")
        Group("Morning · due now", t.due) {
            DoseLine(nMounjaro, "5 ml", "#2 right", "Due now", "Record")
            DoseLine(nVitD, "2 drops", "with food", "Due now", "Record")
        }
        NCaption("Schedules")
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedIconLead(nMounjaro, 20.dp); Text("Mounjaro", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp)); NoteTag("next: #2 right")
                }
                Text("5 ml · Once a week · mornings", style = MaterialTheme.typography.bodySmall)
                Text("Ongoing, since 1 Dec", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        NCaption("Reminder")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("MedTracker · now", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Omri: Mounjaro is due", fontWeight = FontWeight.SemiBold)
                Text("Mounjaro 5 ml · #2 right")
                Row { TextButton({}) { Text("Record") }; TextButton({}) { Text("Snooze") } }
            }
        }
        NNote("the note is a small tag next to the dose everywhere it shows: Today, the opened grid, Schedules (as \"next\"), the medication page and reminders.")
    }
}

// ---------------- 3. Record and History ----------------
@Composable
fun ScheduleNoteRecordPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("←   Record", style = MaterialTheme.typography.headlineSmall)
        Text("… recipient Omri, medication Mounjaro …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle("Dose")
        Row(verticalAlignment = Alignment.CenterVertically) {
            MedIconLead(nMounjaro, 22.dp); Spacer(Modifier.width(10.dp))
            Text("5 ml", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton({}) { Text("Change") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NoteTag("#2 right"); Spacer(Modifier.width(8.dp))
            Text("from the schedule", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton({}) { Text("Change") }
        }
        HoldToRecordButton(System.currentTimeMillis(), "Hold to record now", frozenProgress = 0f)
        NNote("the note line only shows when the dose links to a schedule that has one. Change lets you pick another side or count just this time; the next dose then follows on from what you picked.")
        NCaption("History")
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedIconLead(nMounjaro, 20.dp); Text("Mounjaro · 5 ml", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp)); NoteTag("#2 right")
                }
                Text("Sun 13 Dec, 08:05 · given by Omri", style = MaterialTheme.typography.bodySmall)
            }
        }
        NNote("each recorded dose keeps its note, so History shows what was used even after the schedule moves on.")
    }
}

// ---------------- 4. Skipped or missed ----------------
@Composable
fun ScheduleNoteSkipPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NCaption("Skipping a dose")
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Skip Mounjaro?", style = MaterialTheme.typography.headlineSmall)
                Text("Omri · Morning · 5 ml")
                Spacer(Modifier.padding(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(false, {}); Text("Move to the next side (right → left)") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(false, {}); Text("Use up a count (#2 → #3)") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton({}) { Text("Cancel") }; TextButton({}) { Text("Skip") }
                }
            }
        }
        NNote("both unticked by default, so the next dose keeps #2 right. Each line only shows if the schedule uses it.")
        NCaption("Day-end review: a missed dose")
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedIconLead(nMounjaro, 20.dp); Text("Mounjaro · 5 ml", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp)); NoteTag("#2 right")
                }
                Text("Omri · Morning · not recorded", style = MaterialTheme.typography.bodySmall)
                Row { TextButton({}) { Text("It was given") }; TextButton({}) { Text("Leave as not recorded") } }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Leave as not recorded", style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(false, {}); Text("Move to the next side (right → left)") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(false, {}); Text("Use up a count (#2 → #3)") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton({}) { Text("Cancel") }; TextButton({}) { Text("Done") }
                }
            }
        }
        NNote("\"It was given\" records it as usual and moves the note on. \"Leave as not recorded\" asks the same two questions as Skip, only for schedules with these options.")
    }
}
