package com.yuval.medtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material3.SegmentedButton
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.DoseLead
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.MedIconView
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.StatusLine

/* Debug only: mock-ups for the v3.12 batch (About, reminder times, medication page, Record group). */

private val kaizy = Recipient("k", "Kaizy", RecipientKind.PET, 2, "", false, null, null, null, emoji = "🐶")
private val yuval = Recipient("y", "Yuval", RecipientKind.PERSON, 0, "", false, null, null, null)
private val noa = Recipient("n", "Noa", RecipientKind.PERSON, 1, "", false, null, null, null)
private val omri = Recipient("o", "Omri", RecipientKind.PERSON, 3, "", false, null, null, null)

private fun bm(name: String, icon: MedIcon) = Medication(name, name, null, "pill", emptyList(), "", null, null, null, false, true, emptyMap(), icon)
private val kepra = bm("Kepra", MedIcon(IconShape.OVAL, IconSize.LARGE, "orange"))
private val pheno = bm("Phenobarbital", MedIcon(IconShape.ROUND, IconSize.SMALL, "white"))
private val dena = bm("Denamarin (liver)", MedIcon(IconShape.OVAL, IconSize.LARGE, "brown"))
private val urso = bm("Ursolit (gallbladder)", MedIcon(IconShape.ROUND, IconSize.LARGE, "white"))

@Composable
private fun Note(text: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("MOCK-UP NOTE: $text", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(8.dp))
    }
}

// ---------------- 1. About ----------------
@Composable
fun AboutPreview(open: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Household", style = MaterialTheme.typography.headlineSmall)
        Text("… household settings above …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle("About")
        Text("This app records what you enter and compares it with rules you set. It does not provide medical advice.")
        Text("Version 3.12", fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().clickable {}.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("What's new", color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.primary)
        }
        if (open) {
            listOf(
                "3.12" to listOf("Your own reminder times per day part, and per medication", "Medication page: one recipient at a time for default doses; rules folded", "Clearer movement when recording a group on Home"),
                "3.11" to listOf("Missed groups also go to the top of Today until handled"),
                "3.10" to listOf("Groups due now go to the top of Today"),
                "3.9" to listOf("Dose pictures shown in front of the name"),
                "3.8" to listOf("Medications can be set for specific recipients", "\"Show all\" in the medication list"),
                "3.7" to listOf("Medication icons and dose pictures"),
            ).forEach { (v, items) ->
                Text(v, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                items.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
            Text("… older versions …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Signed in as …", style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------- 2. Reminder times ----------------
@Composable
private fun TimeRow(part: String, time: String, own: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(part, style = MaterialTheme.typography.bodyLarge)
            Text(if (own) "Your time (household: 13:00)" else "Household time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AssistChip(onClick = {}, label = { Text(time, fontWeight = FontWeight.Medium) })
        if (own) TextButton({}) { Text("Reset") } else Spacer(Modifier.width(64.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartTimeLine(part: String, time: String, own: Boolean) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(part, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
        if (own) {
            AssistChip(onClick = {}, label = { Text("$time · own reminder", fontWeight = FontWeight.Medium) })
            Icon(Icons.Filled.Close, "Back to the group time", Modifier.padding(start = 4.dp).size(18.dp))
        } else {
            AssistChip(onClick = {}, label = { Text("$time · with the group") })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Notifications", style = MaterialTheme.typography.headlineSmall)
        Text("… phone permissions above …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle("My reminder times")
        Text("When your reminders for each day part come. Only for you: other members keep their own. Until you change one, the household's time is used.", style = MaterialTheme.typography.bodySmall)
        TimeRow("Morning", "08:00", false)
        TimeRow("Once a day", "20:00", false)
        TimeRow("Midday", "12:30", true)
        TimeRow("Evening", "19:00", false)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle("Remind me")
        Text("Medications in the same day part come in one reminder. Give one its own time to get a separate reminder for it.", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Kaizy · Kepra", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Switch(true, {})
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(true, {}, { Text("Morning") }); FilterChip(true, {}, { Text("Midday") }); FilterChip(true, {}, { Text("Evening") })
        }
        PartTimeLine("Morning", "08:00", false)
        PartTimeLine("Midday", "12:30", false)
        PartTimeLine("Evening", "21:00", true)
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Kaizy · Denamarin (liver)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Switch(true, {})
        }
        PartTimeLine("Once a day", "07:00", true)
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Kaizy · Phenobarbital", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)); Switch(false, {})
        }
        Note("tap a time chip to pick a time. \"with the group\" = the day part time above. Picking a different time makes it \"own reminder\"; ✕ puts it back with the group.")
    }
}

// ---------------- 3. Medication page ----------------
@Composable
private fun FakeDropdown(label: String, value: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, {}, label = { Text(label) }, readOnly = true, singleLine = true, modifier = modifier,
        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) })
}

@Composable
private fun RulesHeader(open: Boolean, summary: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.clickable {}.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Rules", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(summary, style = MaterialTheme.typography.bodySmall)
            }
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) "Fold" else "Unfold")
        }
    }
}

@Composable
fun MedPagePreview(part: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (part == 1) {
            Text("Kepra", style = MaterialTheme.typography.headlineSmall)
            SectionTitle("Per recipient")
            GreyBox {
                Row(verticalAlignment = Alignment.Top) {
                    RecipientAvatar(kaizy, 28); Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Kaizy", fontWeight = FontWeight.Medium)
                        Text("Last: today 08:08, recorded by Omri", style = MaterialTheme.typography.bodySmall)
                        StatusLine("No set rules would be violated now", violated = false)
                    }
                }
            }
            Note("only recipients who have ever been given Kepra are listed (Yuval, Noa, Omri hidden). The \"No set rules…\" line shows only when Kepra has a rule; with no rules, just \"Last: …\".")
            OutlinedTextField("Kepra", {}, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
            Text("… type, unit, appearance, given to, quick picks …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionTitle("Default dose per recipient")
            Text("Filled in when you record. Choose a recipient to see or change theirs.", style = MaterialTheme.typography.bodySmall)
            FakeDropdown("Recipient", "Kaizy · 1 pill", Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField("1", {}, label = { Text("Amount") }, singleLine = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                FakeDropdown("Unit", "pill (same as medication)", Modifier.weight(1.4f))
            }
            Text("When the Recipient list is opened:", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Surface(tonalElevation = 3.dp, shadowElevation = 3.dp, shape = RoundedCornerShape(4.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    listOf(kaizy to "1 pill", yuval to "2 pills", noa to null, omri to null).forEachIndexed { i, (r, d) ->
                        if (i == 2) HorizontalDivider()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            RecipientAvatar(r, 24); Spacer(Modifier.width(10.dp))
                            Text(r.name, modifier = Modifier.weight(1f))
                            Text(d ?: "no default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            RulesHeader(open = false, summary = "2 rules set: 12 hours between doses · 1 relationship")
            Note("Rules start folded. Tap to unfold (next screenshot).")
            OutlinedTextField("Give with food", {}, label = { Text("Notes") }, supportingText = { Text("Shown when recording") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Button({}, Modifier.fillMaxWidth()) { Text("Save") }
            SectionTitle("Schedules")
            Text("Kaizy · Active", style = MaterialTheme.typography.bodyMedium)
            TextButton({}) { Text("+ Add schedule") }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Archived")
                    Text("Hidden from Record and lists. History is kept. Changes straight away.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(false, {})
            }
            TextButton({}) { Text("Delete medication", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
fun MedRulesPreview(isNew: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (isNew) "New medication" else "Kepra", style = MaterialTheme.typography.headlineSmall)
        RulesHeader(open = true, summary = if (isNew) "No rules set" else "2 rules set: 12 hours between doses · 1 relationship")
        Text("Rules apply to each recipient separately.", style = MaterialTheme.typography.bodySmall)
        Text("Minimum time between doses", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(if (isNew) "" else "12", {}, label = { Text("Hours between doses of this medication") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (!isNew) {
            Text("Relationships", style = MaterialTheme.typography.bodyMedium)
            Text("Minimum hours between this medication and another one, either way round.", style = MaterialTheme.typography.bodySmall)
            GreyBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedIconView(pheno.icon!!, 22.dp); Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Phenobarbital", fontWeight = FontWeight.Medium)
                        Text("At least 1 hour apart", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Filled.Close, null)
                }
            }
            OutlinedButton({}) { Text("+ Add relationship") }
        }
        Text("Most doses in a time window", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(if (isNew) "" else "", {}, label = { Text("Most doses") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField("", {}, label = { Text("Within how many hours") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Text("Example: most doses 4, within 24 hours.", style = MaterialTheme.typography.bodySmall)
        if (isNew) Note("New medication: no Relationships section (it appears after the first save).")
        OutlinedTextField("", {}, label = { Text("Notes") }, supportingText = { Text("Shown when recording") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        if (!isNew) Note("Add relationship dialog: the hours field reads \"Hours between doses of the two\".")
    }
}

// ---------------- 4. Record group on Home ----------------
@Composable
private fun TodayLine(m: Medication, amount: String, status: String?, record: Boolean, flash: Float = 0f, tick: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        DoseLead(m, amount, "pill")
        Column(Modifier.weight(1f)) {
            Text("${m.name} · $amount pill", style = MaterialTheme.typography.bodyLarge)
            if (status != null) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (tick) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        else if (record) OutlinedButton({}) { Text("Record") }
    }
}

@Composable
private fun Group(title: String, glow: Float, button: String?, filled: Boolean = false, content: @Composable () -> Unit) {
    val bg = lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primaryContainer, glow)
    Column(Modifier.fillMaxWidth().background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (button != null) { if (filled) Button({}) { Text(button) } else OutlinedButton({}) { Text(button) } }
        }
        content()
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
}

@Composable
fun GroupFramePreview(frame: Int) {
    Column {
        Text(
            when (frame) { 1 -> "1. Before: tap Record group"; 2 -> "2. Right after the tap (about 1 second)"; else -> "3. Then it slides down to its place, still lit, and fades" },
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp),
        )
        Text("Today", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
        val once: @Composable (Float, Boolean) -> Unit = { glow, done ->
            Group("Once a day · until 22:00", glow, if (done) null else "Record group", filled = true) {
                TodayLine(dena, "1", if (done) "Recorded 08:58 by Omri Yuval" else null, !done, tick = frame == 2)
                TodayLine(urso, "1.5", if (done) "Recorded 08:58 by Omri Yuval" else null, !done, tick = frame == 2)
            }
        }
        val morning: @Composable () -> Unit = {
            Group("Morning · 06:00–11:00", 0f, null) {
                TodayLine(kepra, "1", "Recorded 08:08 by Omri Yuval", false)
                TodayLine(pheno, "1", "Recorded 08:08 by Omri Yuval", false)
            }
        }
        when (frame) {
            1 -> { once(0f, false); morning() }
            2 -> { once(0.9f, true); morning() }
            else -> { morning(); once(0.45f, true) }
        }
        Group("Midday · 11:00–16:00", 0f, null) { TodayLine(kepra, "½", null, true) }
        Group("Evening · 14:00–22:00", 0f, "Record group") {
            TodayLine(pheno, "1", null, true)
            TodayLine(kepra, "1", null, true)
        }
        if (frame == 2) Note("the group lights up (like the time ping on Record) and each line gets a tick, while it stays in place for a moment so you can see what was recorded.")
        if (frame == 3) Note("the group then slides (animated) to its usual place below Morning; the light fades out over about 2 seconds. The \"2 recorded · Undo\" message shows at the bottom as today.")
    }
}

// ---------------- Today group colours by state ----------------
@Composable
private fun GroupC(title: String, bg: androidx.compose.ui.graphics.Color, button: String?, filled: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (button != null) { if (filled) Button({}) { Text(button) } else OutlinedButton({}) { Text(button) } }
        }
        content()
    }
    HorizontalDivider(Modifier.padding(vertical = 2.dp))
}

@Composable
private fun AmberLine(m: Medication, amount: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        DoseLead(m, amount, "pill")
        Column(Modifier.weight(1f)) {
            Text("${m.name} · $amount pill", style = MaterialTheme.typography.bodyLarge)
            Text("Slot not recorded", style = MaterialTheme.typography.bodySmall, color = com.yuval.medtracker.ui.theme.LocalStatusColors.current.amber)
        }
        OutlinedButton({}) { Text("Record") }
    }
}

@Composable
fun GroupColorsPreview(scene: Int) {
    val t = tones()
    val surface = t.none; val due = t.due; val recorded = t.recorded; val missed = t.missed; val skipped = t.skipped
    Column {
        Text(if (scene == 1) "Today at 12:30" else "Today at 17:30", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        Text("Today", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 4.dp))
        if (scene == 1) {
            GroupC("Morning · 06:00–11:00", missed, null) { AmberLine(kepra, "1") }
            GroupC("Once a day · until 22:00", due, "Record group", filled = true) {
                TodayLine(dena, "1", null, true)
                TodayLine(urso, "1.5", null, true)
            }
            GroupC("Midday · due now", due, null) { TodayLine(kepra, "½", null, true) }
            GroupC("Evening · 16:00–22:00", surface, "Record group") {
                TodayLine(pheno, "1", "Upcoming 16:00–22:00", true)
                TodayLine(kepra, "1", "Upcoming 16:00–22:00", true)
            }
            Note("missed Morning: halfway to amber · due groups (Once a day, Midday): halfway to blue · not yet due (Evening): no colour.")
        } else {
            GroupC("Evening · due now", due, "Record group", filled = true) {
                TodayLine(pheno, "1", null, true)
                TodayLine(kepra, "1", null, true)
            }
            GroupC("Morning · 06:00–11:00", recorded, null) { TodayLine(kepra, "1", "Recorded 11:40 by Omri Yuval", false) }
            GroupC("Once a day · until 22:00", recorded, null) {
                TodayLine(dena, "1", "Recorded 12:35 by Omri Yuval", false)
                TodayLine(urso, "1.5", "Recorded 12:35 by Juli", false)
            }
            GroupC("Midday · 11:00–16:00", skipped, null) { TodayLine(kepra, "½", "Skipped by Juli", false) }
            Note("due Evening: halfway to blue · recorded groups: full blue, like the light when you tap Record · skipped Midday: halfway to grey.")
        }
    }
}


class Tones(val none: androidx.compose.ui.graphics.Color, val due: androidx.compose.ui.graphics.Color, val recorded: androidx.compose.ui.graphics.Color, val missed: androidx.compose.ui.graphics.Color, val skipped: androidx.compose.ui.graphics.Color)

/** v2: lighter blues in dark; soft pale amber in light. */
@Composable
fun tones(): Tones {
    val c = MaterialTheme.colorScheme
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val amber = com.yuval.medtracker.ui.theme.LocalStatusColors.current
    val recorded = if (dark) lerp(c.primaryContainer, c.primary, 0.2f) else c.primaryContainer
    return Tones(
        none = c.surface,
        due = if (dark) lerp(c.surface, recorded, 0.6f) else lerp(c.surface, recorded, 0.5f),
        recorded = recorded,
        missed = if (dark) lerp(c.surface, amber.amber, 0.5f) else amber.amberContainer,
        skipped = lerp(c.surface, c.outline, 0.5f),
    )
}

@Composable
private fun Combo(caption: String, content: @Composable () -> Unit) {
    Text(caption, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
    content()
}

@Composable
private fun PlainLine(m: Medication, amount: String, status: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        DoseLead(m, amount, "pill")
        Column(Modifier.weight(1f)) {
            Text("${m.name} · $amount pill", style = MaterialTheme.typography.bodyLarge)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Groups whose doses are in different states. All doses in a group share one window, so due and missed never mix. */
@Composable
fun MixedGroupsPreview(page: Int) {
    val t = tones()
    Column {
        if (page == 1) {
            Text("Mixed groups: window open, or not yet open", style = MaterialTheme.typography.titleMedium)
            Combo("1. One recorded, one still to give → due") {
                GroupC("Midday · due now", t.due, null) { PlainLine(kepra, "½", "Recorded 12:10 by Juli"); TodayLine(pheno, "1", null, true) }
            }
            Combo("2. One skipped, one still to give → due") {
                GroupC("Midday · due now", t.due, null) { PlainLine(kepra, "½", "Skipped by Juli"); TodayLine(pheno, "1", null, true) }
            }
            Combo("3. One recorded, one skipped, nothing left → recorded") {
                GroupC("Midday · 11:00–16:00", t.recorded, null) { PlainLine(kepra, "½", "Recorded 12:10 by Juli"); PlainLine(pheno, "1", "Skipped by Juli") }
            }
            Combo("4. Window not open yet, one recorded early → no colour") {
                GroupC("Evening · 16:00–22:00", t.none, null) { PlainLine(kepra, "1", "Recorded 15:40 by Juli"); TodayLine(pheno, "1", "Upcoming 16:00–22:00", true) }
            }
            Note("within a group every dose has the same window, so a group can't be due and missed at once.")
        } else {
            Text("Mixed groups: window closed", style = MaterialTheme.typography.titleMedium)
            Combo("5. One recorded, one missed → missed") {
                GroupC("Morning · 06:00–11:00", t.missed, null) { PlainLine(kepra, "1", "Recorded 08:10 by Juli"); AmberLine(pheno, "1") }
            }
            Combo("6. One skipped, one missed → missed") {
                GroupC("Morning · 06:00–11:00", t.missed, null) { PlainLine(kepra, "1", "Skipped by Juli"); AmberLine(pheno, "1") }
            }
            Combo("7. One recorded, one left as not recorded → recorded") {
                GroupC("Morning · 06:00–11:00", t.recorded, null) { PlainLine(kepra, "1", "Recorded 08:10 by Juli"); PlainLine(pheno, "1", "Not recorded (left as is)") }
            }
            Combo("8. One skipped, one left as not recorded → skipped") {
                GroupC("Morning · 06:00–11:00", t.skipped, null) { PlainLine(kepra, "1", "Skipped by Juli"); PlainLine(pheno, "1", "Not recorded (left as is)") }
            }
            Note("\"left as not recorded\" (answered in the day-end review) counts like skipped. Any recorded dose with none open or missed → blue.")
        }
    }
}

/** Household (settings), lower part: a new Appearance section. */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun ThemeSettingPreview() {
    var choice by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Household", style = MaterialTheme.typography.headlineSmall)
        Text("… members and recipients above …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle("Notifications")
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Your reminders and alerts", Modifier.weight(1f)); TextButton({}) { Text("Open") } }
        SectionTitle("Day parts")
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Windows and reminder times", Modifier.weight(1f)); TextButton({}) { Text("Open") } }
        SectionTitle("Appearance")
        androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Phone setting", "Light", "Dark").forEachIndexed { i, l ->
                SegmentedButton(
                    selected = choice == i, onClick = { choice = i },
                    shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, 3),
                ) { Text(l) }
            }
        }
        Text("Only on this phone. Phone setting follows your phone's light or dark mode.", style = MaterialTheme.typography.bodySmall)
        SectionTitle("About")
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Version 3.17", Modifier.weight(1f)); TextButton({}) { Text("What's new") } }
    }
}


/** A mixed group: header without colour, each row on its own state's colour. */
@Composable
private fun MixedGroup(title: String, button: String? = null, rows: List<Pair<androidx.compose.ui.graphics.Color, @Composable () -> Unit>>) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (button != null) OutlinedButton({}) { Text(button) }
        }
        rows.forEach { (bg, line) ->
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).background(bg, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp)) { line() }
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 2.dp))
}

@Composable
fun MixedRowsPreview(page: Int) {
    val t = tones()
    Column {
        if (page == 1) {
            Text("Mixed groups: each row its own colour", style = MaterialTheme.typography.titleMedium)
            Combo("1. One recorded, one still to give") {
                MixedGroup("Midday · due now", rows = listOf(
                    t.recorded to { PlainLine(kepra, "½", "Recorded 12:10 by Juli") },
                    t.due to { TodayLine(pheno, "1", null, true) },
                ))
            }
            Combo("2. One skipped, one still to give") {
                MixedGroup("Midday · due now", rows = listOf(
                    t.skipped to { PlainLine(kepra, "½", "Skipped by Juli") },
                    t.due to { TodayLine(pheno, "1", null, true) },
                ))
            }
            Combo("3. One recorded, one skipped") {
                MixedGroup("Midday · 11:00–16:00", rows = listOf(
                    t.recorded to { PlainLine(kepra, "½", "Recorded 12:10 by Juli") },
                    t.skipped to { PlainLine(pheno, "1", "Skipped by Juli") },
                ))
            }
            Combo("4. Not open yet, one recorded early") {
                MixedGroup("Evening · 16:00–22:00", rows = listOf(
                    t.recorded to { PlainLine(kepra, "1", "Recorded 15:40 by Juli") },
                    t.none to { TodayLine(pheno, "1", "Upcoming 16:00–22:00", true) },
                ))
            }
        } else {
            Text("Mixed groups after the window closes", style = MaterialTheme.typography.titleMedium)
            Combo("5. One recorded, one missed") {
                MixedGroup("Morning · 06:00–11:00", rows = listOf(
                    t.recorded to { PlainLine(kepra, "1", "Recorded 08:10 by Juli") },
                    t.missed to { AmberLine(pheno, "1") },
                ))
            }
            Combo("6. One skipped, one missed") {
                MixedGroup("Morning · 06:00–11:00", rows = listOf(
                    t.skipped to { PlainLine(kepra, "1", "Skipped by Juli") },
                    t.missed to { AmberLine(pheno, "1") },
                ))
            }
            Combo("7. One recorded, one left as not recorded") {
                MixedGroup("Morning · 06:00–11:00", rows = listOf(
                    t.recorded to { PlainLine(kepra, "1", "Recorded 08:10 by Juli") },
                    t.skipped to { PlainLine(pheno, "1", "Not recorded (left as is)") },
                ))
            }
            Combo("For comparison: all rows the same → one coloured block, as before") {
                GroupC("Once a day · until 22:00", t.recorded, null) {
                    PlainLine(dena, "1", "Recorded 12:35 by Omri Yuval")
                    PlainLine(urso, "1.5", "Recorded 12:35 by Juli")
                }
            }
            Note("\"left as not recorded\" rows are grey, like skipped.")
        }
    }
}


/** Order inside a group: still to give on top, then everything handled, in the order it was handled. */
@Composable
fun RowOrderPreview() {
    val t = tones()
    Column {
        Text("Order inside a group", style = MaterialTheme.typography.titleMedium)
        Combo("Before: 12:30") {
            MixedGroup("Midday · due now", rows = listOf(
                t.due to { TodayLine(pheno, "1", null, true) },
                t.due to { TodayLine(dena, "1", null, true) },
                t.recorded to { PlainLine(kepra, "½", "Recorded 12:10 by Juli") },
                t.skipped to { PlainLine(urso, "1.5", "Skipped by Juli · 12:20") },
            ))
        }
        Combo("After recording Phenobarbital at 12:40") {
            MixedGroup("Midday · due now", rows = listOf(
                t.due to { TodayLine(dena, "1", null, true) },
                t.recorded to { PlainLine(kepra, "½", "Recorded 12:10 by Juli") },
                t.skipped to { PlainLine(urso, "1.5", "Skipped by Juli · 12:20") },
                t.recorded to { PlainLine(pheno, "1", "Recorded 12:40 by Omri Yuval") },
            ))
        }
        Note("doses with a Record button stay on top. Recorded and skipped doses follow in the order they were recorded or skipped (a dose recorded without a schedule takes its place by time too).")
    }
}
