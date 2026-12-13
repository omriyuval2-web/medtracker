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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.AmberBox
import com.yuval.medtracker.ui.DoseIcons
import com.yuval.medtracker.ui.DoseLead
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.HoldToRecordButton
import com.yuval.medtracker.ui.MedIconLead
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle

/* Debug only: mock-ups for the simpler Record page (hold to record) and "Record all due" on Today. */

private val fKaizy = Recipient("k", "Kaizy", RecipientKind.PET, 2, "", false, null, null, null, emoji = "🐶")
private val fOmri = Recipient("o", "Omri", RecipientKind.PERSON, 0, "", false, null, null, null, emoji = "👨")
private val fJuli = Recipient("j", "Juli", RecipientKind.PERSON, 1, "", false, null, null, null, emoji = "👩")
private val fOlivia = Recipient("v", "Olivia", RecipientKind.PERSON, 3, "", false, null, null, null, emoji = "👶")

private fun fm(name: String, icon: MedIcon) = Medication(name, name, null, "pill", emptyList(), "", null, null, null, false, true, emptyMap(), icon)
private val fKepra = fm("Kepra", MedIcon(IconShape.OVAL, IconSize.LARGE, "orange"))
private val fPheno = fm("Phenobarbital", MedIcon(IconShape.ROUND, IconSize.SMALL, "white"))
private val fDena = fm("Denamarin (liver)", MedIcon(IconShape.OVAL, IconSize.LARGE, "brown"))
private val fUrso = fm("Ursolit (gallbladder)", MedIcon(IconShape.ROUND, IconSize.LARGE, "white"))

private fun nowMs() = System.currentTimeMillis()

@Composable
private fun FNote(text: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("MOCK-UP NOTE: $text", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun FCaption(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

@Composable
private fun TopTitle() {
    Text("←   Record", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 6.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientRow() {
    SectionTitle("Recipient")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(fJuli, fKaizy, fOlivia, fOmri).forEach { r ->
            FilterChip(r == fKaizy, {}, label = { Text(r.name) }, leadingIcon = { RecipientAvatar(r, 22) })
        }
    }
}

/** The 4 most recent medications for the recipient as buttons, then "Select other…". */
@Composable
private fun MedTile(m: Medication, selected: Boolean, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .height(56.dp)
            .background(if (selected) c.secondaryContainer else c.surface, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outlineVariant, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MedIconLead(m, 26.dp)
        Text(m.name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2)
    }
}

@Composable
private fun MedButtons(selected: Medication?) {
    SectionTitle("Medication")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MedTile(fKepra, selected == fKepra, Modifier.weight(1f))
            MedTile(fPheno, selected == fPheno, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MedTile(fDena, selected == fDena, Modifier.weight(1f))
            MedTile(fUrso, selected == fUrso, Modifier.weight(1f))
        }
        OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Select other…") }
    }
}

@Composable
private fun DoseSection() {
    SectionTitle("Dose")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField("1", {}, label = { Text("Amount") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField("pill", {}, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SlotSection() {
    SectionTitle("Schedule slot")
    GreyBox {
        Text("Midday (window open, linked automatically)")
        Row(verticalAlignment = Alignment.CenterVertically) {
            DoseLead(fKepra, "½", "pill", keepSpace = false, box = 16.dp)
            Text("Scheduled dose: ½ pill", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RuleWarning() {
    AmberBox {
        Text("Would violate a set rule", fontWeight = FontWeight.Bold)
        Text("Kepra: at least 4 h between doses. Last given 10:20 by Juli, so the next dose is clear from 14:20.")
    }
}

@Composable
private fun GivenByAndNote() {
    OutlinedTextField("Omri Yuval (me)", {}, label = { Text("Given by") }, readOnly = true, singleLine = true,
        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField("", {}, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun TimeAction(customAt: Long? = null, frozen: Float? = 0f) {
    val at = customAt ?: nowMs()
    HoldToRecordButton(
        at = at,
        label = if (customAt == null) "Hold to record now" else "Hold to record ${com.yuval.medtracker.ui.fmtClock(customAt)}",
        frozenProgress = frozen,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({}) { Text("Edit time") }
        if (customAt != null) TextButton({}) { Text("Back to now") }
    }
}

// ---------------- Version A: the button at the bottom ----------------
@Composable
fun RecordVersionAPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopTitle()
        RecipientRow()
        MedButtons(fKepra)
        DoseSection()
        SlotSection()
        GivenByAndNote()
        RuleWarning()
        TimeAction()
        FNote("Version A: the big button is last, after Given by and Note. This is how much shows without scrolling; the warning and the button may need a scroll.")
    }
}

// ---------------- Version B: the button in the middle ----------------
@Composable
fun RecordVersionBPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopTitle()
        RecipientRow()
        MedButtons(fKepra)
        DoseSection()
        RuleWarning()
        TimeAction()
        SlotSection()
        GivenByAndNote()
        FNote("Version B: the rule warning sits right above the big button, straight after the dose. Schedule slot, Given by and Note (rarely changed) move below it.")
    }
}

// ---------------- Holding: still frames ----------------
@Composable
fun HoldFramesPreview(page: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Hold to record", style = MaterialTheme.typography.titleMedium)
        if (page == 1) {
            FCaption("1. Not touched")
            HoldToRecordButton(nowMs(), "Hold to record now", frozenProgress = 0f)
            FCaption("2. Just pressed: a small pulse, the hand starts at 12 o'clock")
            HoldToRecordButton(nowMs(), "Hold to record now", frozenProgress = 0.12f, frozenScale = 1.03f)
            FCaption("3. Half a second: half the button is recorded-blue")
            HoldToRecordButton(nowMs(), "Hold to record now", frozenProgress = 0.5f)
        } else {
            FCaption("4. Almost there")
            HoldToRecordButton(nowMs(), "Hold to record now", frozenProgress = 0.88f)
            FCaption("5. One second: pulse again, \"Recorded\", then the page closes")
            HoldToRecordButton(nowMs(), "Hold to record now", frozenDone = true, frozenScale = 1.05f)
            FNote("let go before the circle closes and the hand winds back to 12 and the blue fades (a quarter of a second); holding again starts from zero. If something's missing (no medication or dose), pressing shows what's missing instead of starting. If a set rule would be broken, \"Record anyway?\" opens when the circle closes, like Save today.")
        }
    }
}

// ---------------- Custom time ----------------
@Composable
fun CustomTimePreview() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopTitle()
        FCaption("After Edit time → 08:30 today")
        val at = java.time.LocalDate.now().atTime(8, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        TimeAction(customAt = at)
        FNote("the button shows the chosen time and stops following the clock; it says \"Hold to record 08:30\". Edit time opens the same picker as Custom does now (time first, date one tap away). Back to now returns to the live clock.")
    }
}

// ---------------- Live: a working button, for a screen recording ----------------
@Composable
fun HoldLivePreview() {
    var key by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TopTitle()
        RecipientRow()
        MedButtons(fKepra)
        DoseSection()
        androidx.compose.runtime.key(key) {
            HoldToRecordButton(nowMs(), "Hold to record now", onDone = { key++ })
        }
        TextButton({}) { Text("Edit time") }
    }
}

// ---------------- Today: record all due ----------------
@Composable
private fun TLine(m: Medication, amount: String, status: String, amber: Boolean = false, record: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        DoseLead(m, amount, "pill")
        Column(Modifier.weight(1f)) {
            Text("${m.name} · $amount pill", style = MaterialTheme.typography.bodyLarge)
            Text(status, style = MaterialTheme.typography.bodySmall,
                color = if (amber) com.yuval.medtracker.ui.theme.LocalStatusColors.current.amber else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (record) OutlinedButton({}) { Text("Record") }
    }
}

@Composable
private fun TGroup(title: String, bg: androidx.compose.ui.graphics.Color, button: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (button != null) Button({}) { Text(button) }
        }
        content()
    }
    HorizontalDivider(Modifier.padding(vertical = 2.dp))
}

@Composable
fun RecordAllDuePreview(page: Int) {
    val t = tones()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Today · Kaizy", style = MaterialTheme.typography.headlineSmall)
        if (page == 1) {
            FCaption("Two groups due and one overdue dose")
            OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Record all due and overdue (4)") }
            Button({}, Modifier.fillMaxWidth()) { Text("Record all due (3)") }
            TGroup("Midday · due now", t.due, "Record group") {
                TLine(fKepra, "½", "Due now · 11:00–16:00")
                TLine(fUrso, "1.5", "Due now · 11:00–16:00")
            }
            TGroup("Once a day · until 22:00", t.due, null) {
                TLine(fDena, "1", "Due now · until 22:00")
            }
            TGroup("Morning · 06:00–11:00", t.missed, null) {
                TLine(fPheno, "1", "Missed · window closed at 11:00", amber = true)
            }
            FNote("both buttons record at the current time, with the same blue glow as Record group, and Undo. If a set rule would be broken, the usual \"Record anyway?\" lists it first. The number is how many doses each button records.")
        } else {
            FCaption("One group due and one overdue dose")
            OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Record all due and overdue (2)") }
            TGroup("Once a day · until 22:00", t.due, null) {
                TLine(fDena, "1", "Due now · until 22:00")
            }
            TGroup("Morning · 06:00–11:00", t.missed, null) {
                TLine(fPheno, "1", "Missed · window closed at 11:00", amber = true)
            }
            FNote("with only one group due, \"Record all due\" isn't needed (its group has its own Record buttons), but \"all due and overdue\" still shows because there are overdue doses. Overdue = missed earlier today and not answered \"leave as not recorded\".")
        }
    }
}

// ---------------- v3.20: compact Record, the button always above the fold ----------------
@Composable
private fun SmallTile(m: Medication, selected: Boolean, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .height(40.dp)
            .background(if (selected) c.secondaryContainer else c.surface, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outlineVariant, shape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MedIconLead(m, 18.dp)
        Text(m.name, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun SmallTitle(t: String) {
    Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactRecordPreview(changing: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TopTitle()
        SmallTitle("Recipient")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(fJuli, fKaizy, fOlivia, fOmri).forEach { r ->
                FilterChip(r == fKaizy, {}, label = { Text(r.name) }, leadingIcon = { RecipientAvatar(r, 22) })
            }
        }
        SmallTitle("Medication")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallTile(fKepra, true, Modifier.weight(1f)); SmallTile(fPheno, false, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallTile(fDena, false, Modifier.weight(1f)); SmallTile(fUrso, false, Modifier.weight(1f))
        }
        TextButton({}, Modifier.height(36.dp)) { Text("Select other…") }
        SmallTitle("Dose")
        if (!changing) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DoseIcons(fKepra, "1", "pill", 22.dp)
                Spacer(Modifier.width(10.dp))
                Text("1 pill", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton({}) { Text("Change") }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField("½", {}, label = { Text("Amount") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField("pill", {}, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("½", "1", "1.5").forEach { q -> FilterChip(q == "½", {}, label = { Text("$q pill") }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                DoseIcons(fKepra, "½", "pill", 22.dp)
                Spacer(Modifier.width(10.dp))
                Text("½ pill", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton({}) { Text("Done") }
            }
        }
        RuleWarning()
        HoldToRecordButton(nowMs(), "Hold to record now", frozenProgress = 0f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({}) { Text("Edit time") }
            Spacer(Modifier.weight(1f))
            Text("More below ⌄", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider()
        TextButton({}) { Text("Make a schedule…") }
        SlotSection()
        GivenByAndNote()
        FNote(if (changing) "after Change: the amount and unit fields and the quick picks open; the picture shows once, next to the text. Done (or recording) folds it back. Without a default dose for this recipient, the fields start open."
              else "smaller medication buttons (one line, smaller text), the dose as one line with Change, and the dose picture only once. \"More below ⌄\" scrolls down to Make a schedule…, the slot, Given by, Note and the other options.")
    }
}
