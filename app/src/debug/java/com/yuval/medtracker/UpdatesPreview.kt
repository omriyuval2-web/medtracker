package com.yuval.medtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.DoseLead
import com.yuval.medtracker.ui.MedIconLead
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle

/* Debug only: mock-ups for v3.18 (Schedules by recipient, Remind me in Today's grid, Settings, new medication, make a schedule). */

private val uKaizy = Recipient("k", "Kaizy", RecipientKind.PET, 2, "", false, null, null, null, emoji = "🐶")
private val uYuval = Recipient("y", "Yuval", RecipientKind.PERSON, 0, "", false, null, null, null)
private val uNoa = Recipient("n", "Noa", RecipientKind.PERSON, 1, "", false, null, null, null)

private fun um(name: String, icon: MedIcon, unit: String = "pill") = Medication(name, name, null, unit, emptyList(), "", null, null, null, false, true, emptyMap(), icon)
private val uKepra = um("Kepra", MedIcon(IconShape.OVAL, IconSize.LARGE, "orange"))
private val uPheno = um("Phenobarbital", MedIcon(IconShape.ROUND, IconSize.SMALL, "white"))
private val uDena = um("Denamarin (liver)", MedIcon(IconShape.OVAL, IconSize.LARGE, "brown"))
private val uVitD = um("Vitamin D", MedIcon(IconShape.ROUND, IconSize.SMALL, "yellow"), "drop")
private val uAmox = um("Amoxicillin", MedIcon(IconShape.CAPSULE, IconSize.MEDIUM, "red", "white"), "ml")

@Composable
private fun UNote(text: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("MOCK-UP NOTE: $text", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun UCaption(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

// ---------------- 1. Schedules by recipient, with a filter ----------------

@Composable
private fun SchedCard(m: Medication, doses: String, kind: String, progress: String) {
    OutlinedCard(onClick = {}, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MedIconLead(m, 20.dp)
                Text(m.name, fontWeight = FontWeight.SemiBold)
            }
            Text(doses, style = MaterialTheme.typography.bodySmall)
            Text(kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(progress, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RecipientHeading(r: Recipient) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) {
        RecipientAvatar(r, size = 32)
        Spacer(Modifier.width(10.dp))
        Text(r.name, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun StatusHeading(t: String) {
    Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchedulesByRecipientPreview(filtered: Boolean) {
    Column {
        Text("Schedules", style = MaterialTheme.typography.headlineSmall)
        TextButton({}) { Text("Day parts") }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(uKaizy, uYuval, uNoa).forEach { r ->
                FilterChip(
                    selected = if (filtered) r == uKaizy else false,
                    onClick = {},
                    label = { Text(r.name) },
                    leadingIcon = { RecipientAvatar(r, 22) },
                )
            }
        }
        Text(
            if (filtered) "Showing: Kaizy" else "Showing everyone",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
        RecipientHeading(uKaizy)
        SchedCard(uKepra, "Morning · 1 pill · Midday · ½ pill · Evening · 1 pill", "Ongoing", "Next: Evening today")
        SchedCard(uDena, "Once a day · 1 pill", "Ongoing", "Next: today")
        StatusHeading("Paused")
        SchedCard(uPheno, "Morning · 1 pill · Evening · 1 pill", "Ongoing", "Paused since 18 Nov")
        if (!filtered) {
            RecipientHeading(uYuval)
            SchedCard(uVitD, "Once a day · 2 drop", "Ongoing", "Next: today")
            StatusHeading("Ended")
            SchedCard(uAmox, "Morning · 5 ml · Evening · 5 ml", "Course · 7 days", "Ended 12 Nov")
        }
        UNote(
            if (filtered) "with Kaizy picked, only Kaizy's schedules show. The choice is remembered on this phone; with none picked, everyone shows."
            else "nothing picked = everyone. Recipients without schedules (Noa) get no heading. Inside each recipient: active first, then Paused, then Ended."
        )
    }
}

// ---------------- 2. Remind me in Today's grid ----------------

@Composable
private fun FakeGrid() {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(start = 64.dp)) {
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { Text(it, Modifier.width(36.dp), style = MaterialTheme.typography.labelSmall) }
    }
    listOf("Morning", "Midday", "Evening").forEachIndexed { row, part ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(part, Modifier.width(60.dp), style = MaterialTheme.typography.labelSmall)
            (0 until 7).forEach { col ->
                val last = col == 6
                val mod = Modifier.size(width = 36.dp, height = 26.dp)
                Box(
                    if (!last || row == 0) mod.background(c.primaryContainer, shape).border(1.dp, c.primary.copy(alpha = 0.5f), shape)
                    else mod.border(1.dp, c.outlineVariant, shape),
                    contentAlignment = Alignment.Center,
                ) { MedIconLead(uKepra, 12.dp) }
            }
        }
    }
}

@Composable
private fun TimeLine(part: String, text: String, own: Boolean) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(part, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
        AssistChip(onClick = {}, label = { Text(text, fontWeight = if (own) FontWeight.Medium else FontWeight.Normal) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenRow(on: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        DoseLead(uKepra, "1", "pill")
        Column(Modifier.weight(1f)) {
            Text("Kepra · 1 pill", style = MaterialTheme.typography.bodyLarge)
            Text("Upcoming 16:00–22:00", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton({}) { Text("Record") }
        Icon(Icons.Filled.KeyboardArrowUp, null, Modifier.padding(start = 6.dp))
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Last 7 days", style = MaterialTheme.typography.labelLarge)
            FakeGrid()
            Text("■ recorded  ▢ upcoming  ┅ due  – skipped", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Remind me", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(on, {})
            }
            if (on) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(true, {}, { Text("Morning") }); FilterChip(false, {}, { Text("Midday") }); FilterChip(true, {}, { Text("Evening") })
                }
                TimeLine("Morning", "08:00 · with the group", false)
                TimeLine("Evening", "21:00 · own reminder", true)
            }
        }
    }
}

@Composable
fun GridRemindPreview() {
    Column {
        Text("Today · Kaizy", style = MaterialTheme.typography.headlineSmall)
        UCaption("Grid opened, Remind me off")
        OpenRow(false)
        UCaption("Grid opened, Remind me on")
        OpenRow(true)
        UNote("the same Remind me as on the schedule page: turning it on shows the day-part chips and reminder times. It's only yours; other members choose for themselves. Not shown for ended schedules.")
    }
}

// ---------------- 3. Household → Settings ----------------

@Composable
fun SettingsRenamePreview() {
    Column {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField("Yuval home", {}, label = { Text("Household name") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        SectionTitle("Members")
        Text("Omri Yuval (you)")
        Text("Juli")
        SectionTitle("Recipients")
        Text("Kaizy · Yuval · Noa", color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle("Notifications")
        SectionTitle("Day parts")
        SectionTitle("Appearance")
        SectionTitle("About")
        Spacer(Modifier.padding(8.dp))
        NavigationBar {
            NavigationBarItem(false, {}, { Icon(Icons.Filled.Home, null) }, label = { Text("Home") })
            NavigationBarItem(false, {}, { Icon(Icons.Filled.DateRange, null) }, label = { Text("Schedules") })
            NavigationBarItem(false, {}, { Icon(Icons.AutoMirrored.Filled.List, null) }, label = { Text("History") })
            NavigationBarItem(false, {}, { Icon(painterResource(R.drawable.ic_pill), null) }, label = { Text("Medications") })
            NavigationBarItem(true, {}, { Icon(Icons.Filled.Settings, null) }, label = { Text("Settings") })
        }
        UNote("the tab (same gear icon) and the page title say Settings. Everything on the page stays as it is, including \"Household name\". Texts that send you to \"Household\" now say \"Settings\".")
    }
}

// ---------------- 5. New medication from a schedule ----------------

@Composable
private fun PickRow(m: Medication) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        MedIconLead(m)
        Text(m.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(m.unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ScheduleNewMedPreview() {
    Column {
        Text("New schedule · Kaizy", style = MaterialTheme.typography.headlineSmall)
        UCaption("Tapping \"Choose a medication\" opens the list")
        Surface(tonalElevation = 2.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("Choose a medication", style = MaterialTheme.typography.titleLarge)
                SectionTitle("Tablets")
                PickRow(uKepra); PickRow(uPheno); PickRow(uDena)
                HorizontalDivider(Modifier.padding(top = 8.dp))
                TextButton({}, Modifier.fillMaxWidth()) { Text("Show all medications (2 more)") }
                TextButton({}, Modifier.fillMaxWidth()) { Text("+ New medication") }
            }
        }
        UNote("\"+ New medication\" opens the same short form as on Record (name, type, unit, Kaizy's dose; it offers an existing medication if the name matches). After saving, the new medication is chosen for the schedule and its dose fills in.")
    }
}

// ---------------- 6. Make a schedule from Record ----------------

@Composable
fun RecordMakeSchedulePreview() {
    Column {
        Text("Record", style = MaterialTheme.typography.headlineSmall)
        SectionTitle("Recipient")
        Row(verticalAlignment = Alignment.CenterVertically) { RecipientAvatar(uYuval, 28); Spacer(Modifier.width(8.dp)); Text("Yuval") }
        SectionTitle("Medication")
        OutlinedCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                MedIconLead(uAmox, 32.dp)
                Column(Modifier.weight(1f)) {
                    Text("Amoxicillin", style = MaterialTheme.typography.titleMedium)
                    Text("Antibiotics", style = MaterialTheme.typography.bodySmall)
                }
                Text("Change", color = MaterialTheme.colorScheme.primary)
            }
        }
        TextButton({}) { Text("Make a schedule…") }
        SectionTitle("Dose")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField("5", {}, label = { Text("Amount") }, modifier = Modifier.weight(1f))
            OutlinedTextField("ml", {}, label = { Text("Unit") }, modifier = Modifier.weight(1f))
        }
        UCaption("Back on Record after saving the new schedule")
        SectionTitle("Schedule slot")
        Text("Morning (window open, linked automatically)")
        UNote("the link shows only when Yuval has no active schedule for this medication. It opens New schedule with Yuval, Amoxicillin and 5 ml filled in. After saving it you're back here with everything you entered; if a window of the new schedule is open now, the dose links to it.")
    }
}
