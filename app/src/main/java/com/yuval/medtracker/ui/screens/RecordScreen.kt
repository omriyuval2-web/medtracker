package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.ui.noteNext
import com.yuval.medtracker.ui.MedIconLead
import com.yuval.medtracker.ui.DoseLead
import com.yuval.medtracker.ui.DoseIcons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import com.yuval.medtracker.data.matchingMedications
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.data.NotificationPlanner
import com.yuval.medtracker.data.NotifyClear
import com.yuval.medtracker.data.DefaultDose
import com.yuval.medtracker.data.MedType
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RuleEngine
import com.yuval.medtracker.ui.AmberBox
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.AppViewModel
import com.yuval.medtracker.ui.DropdownField
import com.yuval.medtracker.ui.GivenByField
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.LocalAppMessages
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.PickDateTimeDialog
import com.yuval.medtracker.ui.HoldToRecordButton
import com.yuval.medtracker.ui.fmtClock
import com.yuval.medtracker.ui.fmtAgo
import androidx.compose.runtime.mutableIntStateOf
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.chipOrder
import com.yuval.medtracker.ui.isPipped
import com.yuval.medtracker.ui.effectiveStatus
import com.yuval.medtracker.ui.StatusLine
import com.yuval.medtracker.ui.SuggestField
import com.yuval.medtracker.ui.fmtTime
import com.yuval.medtracker.ui.localDate
import com.yuval.medtracker.ui.parseNumber
import com.yuval.medtracker.ui.rememberNow
import com.yuval.medtracker.ui.ruleLineText
import com.yuval.medtracker.ui.wouldViolateText
import com.yuval.medtracker.ui.SlotPickerDialog
import com.yuval.medtracker.ui.doseText
import com.yuval.medtracker.ui.partName
import com.yuval.medtracker.ui.linkCandidates
import com.yuval.medtracker.ui.slotLongLabel
import com.yuval.medtracker.ui.slotView
import com.yuval.medtracker.ui.theme.LocalStatusColors
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordScreen(
    nav: NavController,
    initialRecipientId: String?,
    initialMedicationId: String?,
    initialSlotKey: String? = null,
    initialAt: Long? = null,
) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val messages = LocalAppMessages.current
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val medications by vm.medications.collectAsStateWithLifecycle()
    val types by vm.types.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val admins by vm.administrations.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val lastSynced by vm.lastSynced.collectAsStateWithLifecycle()
    val selectedInView by vm.selectedRecipientId.collectAsStateWithLifecycle()
    val now = rememberNow()
    val relationships by vm.relationships.collectAsStateWithLifecycle()

    // The same order as the recipient chips on Today (saved order, pipped first, today's drag).
    val activeRecipients = recipients.filter { !it.archived }.let { shown ->
        vm.chipOrder(shown, shown.filter { vm.isPipped(it.id, now, admins, vm.slotStates.value) }.map { it.id }.toSet(), members, now)
    }

    var recipientId by rememberSaveable { mutableStateOf(initialRecipientId ?: selectedInView) }
    var medicationId by rememberSaveable { mutableStateOf(initialMedicationId) }
    var amount by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf("") }
    /** Null = "now" (follows the clock); otherwise the chosen time. */
    var fixedTime by rememberSaveable { mutableStateOf(initialAt) }
    /** Slot link: null = automatic (an open slot), "" = none, otherwise the chosen slot key. */
    var linkChoice by rememberSaveable { mutableStateOf(initialSlotKey) }
    var showSlotPicker by remember { mutableStateOf(false) }
    /** Rule-clear alert: off each time; for me (default) or all members. */
    var notifyOn by rememberSaveable { mutableStateOf(false) }
    var notifyWho by rememberSaveable { mutableStateOf(NotifyClear.ME.name) }
    var askSlot by remember { mutableStateOf(false) }
    var askMissed by remember { mutableStateOf(false) }
    vm.schedules.collectAsStateWithLifecycle().value
    vm.slotStates.collectAsStateWithLifecycle().value
    var givenByUid by rememberSaveable { mutableStateOf<String?>(vm.myUid()) }
    var otherName by rememberSaveable { mutableStateOf("") }
    var temperature by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var showAllRules by rememberSaveable { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    /** The dose fields are open (Change); folded, the dose is one line. */
    var editingDose by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scrollScope = androidx.compose.runtime.rememberCoroutineScope()
    var showNewMed by remember { mutableStateOf(false) }
    var showCustomTime by remember { mutableStateOf(false) }
    /** Which time button is selected: "now", minutes ago ("10"...), or "custom". */
    /** Goes up when a different time button is chosen, to make the clock ping. */
    var confirmLines by remember { mutableStateOf<List<RuleEngine.RuleLine>?>(null) }
    var errors by remember { mutableStateOf(setOf<String>()) }
    /** Recipient+medication pair the dose was last prefilled for. */
    var prefilledFor by rememberSaveable { mutableStateOf<String?>(null) }

    val recipient = activeRecipients.firstOrNull { it.id == recipientId } ?: activeRecipients.firstOrNull()
    LaunchedEffect(recipient?.id) { if (recipient != null) recipientId = recipient.id }
    val medication = medications.firstOrNull { it.id == medicationId }
    val type = types.firstOrNull { it.id == medication?.typeId }

    // The schedule note picked for just this dose (Change), or null for the schedule's next.
    var pickLoc by rememberSaveable { mutableStateOf<Int?>(null) }
    var pickUse by rememberSaveable { mutableStateOf<Int?>(null) }
    var showNoteChange by remember { mutableStateOf(false) }
    LaunchedEffect(medication?.id) { editingDose = false; pickLoc = null; pickUse = null }
    // Dose prefills from this recipient's default whenever recipient or medication changes.
    LaunchedEffect(recipient?.id, medication?.id) {
        val key = "${recipient?.id}|${medication?.id}"
        if (medication != null && recipient != null && prefilledFor != key) {
            // A chosen slot prefills its scheduled dose; otherwise the recipient's default.
            val slot = vm.slotView(linkChoice?.ifEmpty { null })?.takeIf {
                it.schedule.recipientId == recipient.id && it.schedule.medicationId == medication.id
            }
            if (slot != null) {
                amount = slot.slot.dose.amount
                unit = slot.slot.dose.unit.ifBlank { medication.unit }
            } else {
                val d = medication.defaultDoses[recipient.id]
                amount = d?.amount ?: ""
                unit = d?.unit?.ifBlank { medication.unit } ?: medication.unit
            }
            prefilledFor = key
        }
    }
    // A chosen slot belongs to one recipient and medication; changing either goes back to automatic.
    LaunchedEffect(recipient?.id, medication?.id) {
        val p = com.yuval.medtracker.data.ScheduleEngine.parseKey(linkChoice)
        if (p != null) {
            val sch = vm.schedules.value.firstOrNull { it.id == p.scheduleId }
            if (sch == null || sch.recipientId != recipient?.id || sch.medicationId != medication?.id) linkChoice = null
        }
    }

    /** Minutes before the live clock ("10 min ago"), or 0 for Now; not used for a custom time. */
    val at = fixedTime ?: now
    val recipientAdmins = recipient?.let { vm.adminsFor(it.id, admins) } ?: emptyList()
    val lines = if (medication != null && recipient != null) {
        RuleEngine.evaluate(medication, vm.relatedTo(medication.id, relationships), recipientAdmins, at)
    } else emptyList()
    val violated = lines.filter { it.violated }
    val duplicate = medication?.let { RuleEngine.recentDuplicate(it.id, recipientAdmins, now) }
    val slotCandidates = if (recipient != null && medication != null) vm.linkCandidates(recipient.id, medication.id, at) else emptyList()
    val dueSlot = slotCandidates.firstOrNull { at >= it.slot.windowStart && at < it.slot.windowEnd }
    // Doses of this medication earlier the same day that were missed (window closed, not recorded,
    // not answered "leave as not recorded"): saving asks whether this dose is one of them.
    val atDate = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val missedEarlier = slotCandidates.filter {
        it.slot.date == atDate && it.slot.part != com.yuval.medtracker.data.DayPart.ONCE && it.slot.windowEnd <= at &&
            it.status == com.yuval.medtracker.data.SlotStatus.NOT_RECORDED && it.state?.reviewed != true
    }
    val linkedKey: String? = when (linkChoice) {
        null -> dueSlot?.slot?.key
        "" -> null
        else -> linkChoice
    }
    // The schedule note this dose will show: of the linked schedule, or the one it will likely be linked to.
    fun scheduleOfKey(key: String?) = com.yuval.medtracker.data.ScheduleEngine.parseKey(key)?.let { p -> vm.schedules.value.firstOrNull { it.id == p.scheduleId } }
    val noteSchedule = (scheduleOfKey(linkedKey) ?: if (linkChoice == null) slotCandidates.firstOrNull()?.schedule else null)
        ?.takeIf { com.yuval.medtracker.data.ScheduleNotes.hasNote(it) }
    fun notePosFor(s: com.yuval.medtracker.data.Schedule): com.yuval.medtracker.data.ScheduleNotes.Pos? =
        if (com.yuval.medtracker.data.ScheduleNotes.rotates(s)) vm.noteNext(s).let { n -> com.yuval.medtracker.data.ScheduleNotes.norm(s, com.yuval.medtracker.data.ScheduleNotes.Pos(pickLoc ?: n.loc, pickUse ?: n.use)) } else null
    val notePos = noteSchedule?.let { notePosFor(it) }
    val noteText = noteSchedule?.let { com.yuval.medtracker.data.ScheduleNotes.label(it, notePos) } ?: ""
    val nameOf: (String?, String) -> String = { uid, fallback ->
        uid?.let { id -> members.firstOrNull { it.uid == id }?.name?.takeIf { n -> n.isNotBlank() } } ?: fallback
    }

    /** When a rule-clear alert opted into on this entry would fire (null: no set rule would apply). */
    fun clearPreviewFor(time: Long): Long? {
        val r = recipient ?: return null
        val m = medication ?: return null
        val hypo = Administration(
            id = "__new__", recipientId = r.id, medicationId = m.id, medicationName = m.name, typeId = m.typeId,
            amount = "", unit = "", givenAt = time, givenByUid = null, givenByName = "", recordedByUid = "",
            recordedByName = "", recordedAt = time, note = "", temperature = null, violations = emptyList(),
            recordedAnyway = false, deleted = false, edits = emptyList(),
        )
        return NotificationPlanner.clearTimeAfter(hypo, m, vm.relatedTo(m.id, relationships), vm.adminsFor(r.id) + hypo)
    }

    fun finish() {
        messages.show(context.getString(R.string.record_saved))
        nav.popBackStack()
    }

    /** Records the dose; false if a question opened first. From the hold button the page closes after its "Recorded" pulse. */
    fun save(anyway: Boolean, fromHold: Boolean = false): Boolean {
        val r = recipient ?: return false
        val m = medication ?: return false
        val time = fixedTime ?: System.currentTimeMillis()
        // A dose earlier today was missed: the missed one, or the current slot (or none)?
        if (linkChoice == null && missedEarlier.isNotEmpty()) {
            askMissed = true
            return false
        }
        // Outside a window: ask which slot this belongs to, or none.
        if (linkChoice == null && dueSlot == null && slotCandidates.isNotEmpty()) {
            askSlot = true
            return false
        }
        val finalLines = RuleEngine.evaluate(m, vm.relatedTo(m.id, relationships), vm.adminsFor(r.id), time).filter { it.violated }
        if (finalLines.isNotEmpty() && !anyway) {
            confirmLines = finalLines
            return false
        }
        val temp = parseNumber(temperature)?.let { (it * 10).roundToInt() / 10.0 }
        val finalNoteSched = scheduleOfKey(linkedKey)?.takeIf { com.yuval.medtracker.data.ScheduleNotes.hasNote(it) }
        val finalPos = finalNoteSched?.let { notePosFor(it) }
        val givenByName = if (givenByUid == null) otherName.trim()
        else nameOf(givenByUid, if (givenByUid == vm.myUid()) vm.myName() else "")
        vm.addAdministration(
            Administration(
                id = "",
                recipientId = r.id,
                medicationId = m.id,
                medicationName = m.name,
                typeId = m.typeId,
                amount = amount.trim(),
                unit = unit.trim(),
                givenAt = time,
                givenByUid = givenByUid,
                givenByName = givenByName,
                recordedByUid = vm.myUid(),
                recordedByName = vm.myName(),
                recordedAt = System.currentTimeMillis(),
                note = note.trim(),
                temperature = if (type?.offerTemperature == true) temp else null,
                violations = finalLines.map { it.toSnapshot() },
                recordedAnyway = finalLines.isNotEmpty(),
                deleted = false,
                edits = emptyList(),
                slotKey = linkedKey,
                notifyClear = if (notifyOn && clearPreviewFor(time) != null) NotifyClear.valueOf(notifyWho) else null,
                noteLoc = finalPos?.loc?.takeIf { finalNoteSched.noteLocations.isNotEmpty() },
                noteUse = finalPos?.use?.takeIf { finalNoteSched.noteUses > 0 },
                noteText = finalNoteSched?.let { com.yuval.medtracker.data.ScheduleNotes.label(it, finalPos) } ?: "",
            ),
        )
        vm.selectRecipient(r.id)
        if (!fromHold) finish()
        return true
    }

    /** Checks the form before a hold starts; shows what is missing. */
    fun validate(): Boolean {
        val e = mutableSetOf<String>()
        if (recipient == null) e += "recipient"
        if (medication == null) e += "medication"
        if (amount.isBlank()) e += "amount"
        if (givenByUid == null && otherName.isBlank()) e += "other"
        if (temperature.isNotBlank() && parseNumber(temperature) == null) e += "temperature"
        errors = e
        return e.isEmpty()
    }

    AppScreen(title = stringResource(R.string.record_title), nav = nav) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Recipient
            SectionTitle(stringResource(R.string.record_recipient))
            if (activeRecipients.isEmpty()) {
                Text(stringResource(R.string.record_no_recipients))
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(activeRecipients, key = { it.id }) { r ->
                    FilterChip(
                        selected = r.id == recipient?.id,
                        // A new recipient starts with no medication chosen.
                        onClick = { if (r.id != recipient?.id) { recipientId = r.id; medicationId = null; linkChoice = null } },
                        label = { Text(r.name) },
                        leadingIcon = { RecipientAvatar(r, size = 22) },
                    )
                }
            }

            // 2. Medication: the recipient's 4 most recently given, then "Select other…".
            SectionTitle(stringResource(R.string.record_medication))
            val recentMeds = recipientAdmins.sortedByDescending { it.givenAt }.map { it.medicationId }.distinct()
                .mapNotNull { id -> medications.firstOrNull { it.id == id && !it.archived } }.take(4)
            val tiles = listOfNotNull(medication?.takeIf { m -> recentMeds.none { it.id == m.id } }) + recentMeds
            tiles.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { m -> MedTile(m, m.id == medication?.id, Modifier.weight(1f)) { medicationId = m.id } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            TextButton(onClick = { showPicker = true }) { Text(stringResource(R.string.record_select_other)) }
            if (medication == null && "medication" in errors) Text(stringResource(R.string.record_choose_medication), color = MaterialTheme.colorScheme.error)
            // Recent-duplicate notice (separate from rule checks)
            if (duplicate != null) {
                val mins = ((now - duplicate.givenAt.coerceAtMost(now)) / 60_000).toInt()
                val who = nameOf(duplicate.recordedByUid, duplicate.recordedByName)
                GreyBox {
                    Text(
                        if (mins < 1) stringResource(R.string.record_duplicate_now, who)
                        else stringResource(R.string.record_duplicate_min, mins, who),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (medication != null) {
                // 3. Dose
                SectionTitle(stringResource(R.string.record_dose))
                val doseOpen = editingDose || amount.isBlank() || "amount" in errors
                if (doseOpen) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text(stringResource(R.string.record_amount)) },
                        isError = "amount" in errors,
                        supportingText = {
                            val d = recipient?.let { medication.defaultDoses[it.id] }
                            when {
                                "amount" in errors -> Text(stringResource(R.string.record_need_amount))
                                d != null && d.amount.isNotBlank() && d.amount == amount.trim() -> Text(stringResource(R.string.record_default_dose_hint))
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.weight(1f),
                    )
                    SuggestField(
                        label = stringResource(R.string.record_unit),
                        value = unit,
                        suggestions = (listOf(medication.unit) + vm.unitOptions.collectAsStateWithLifecycle().value).filter { it.isNotBlank() }.distinct(),
                        onValueChange = { unit = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (doseOpen && medication.quickPicks.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        medication.quickPicks.forEach { q ->
                            FilterChip(
                                selected = amount.trim() == q,
                                onClick = { amount = q },
                                label = { Text("$q ${medication.unit}".trim()) },
                            )
                        }
                    }
                }
                // The dose once: its picture and text, with Change (or Done while changing).
                if (amount.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DoseIcons(medication, amount, unit, 22.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.dose_value, amount.trim(), unit.trim().ifBlank { medication.unit }).trim(),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { editingDose = !editingDose }) {
                            Text(stringResource(if (editingDose) R.string.record_dose_done else R.string.record_dose_change))
                        }
                    }
                }

                // The schedule's note for this dose ("#2 right"), with Change for just this dose.
                if (noteText.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.yuval.medtracker.ui.NoteTag(noteText)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.note_from_schedule),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (notePos != null) TextButton(onClick = { showNoteChange = true }) { Text(stringResource(R.string.record_dose_change)) }
                    }
                }

                // 5. Medication notes, highlighted
                if (medication.notes.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(stringResource(R.string.record_notes_box_title), style = MaterialTheme.typography.labelMedium)
                            Text(medication.notes, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Rule warning, right above the button that records.
            if (medication != null && recipient != null && violated.isNotEmpty()) {
                AmberBox {
                    Text(stringResource(R.string.rules_panel_title), fontWeight = FontWeight.Bold)
                    violated.forEach { Text(context.ruleLineText(it, at, nameOf)) }
                    if (!online) Text(stringResource(R.string.offline_rule_note, lastSynced?.let { context.fmtTime(it) } ?: "—"), style = MaterialTheme.typography.bodySmall)
                }
            }
            if ("recipient" in errors) Text(stringResource(R.string.record_need_recipient), color = MaterialTheme.colorScheme.error)
            if (initialAt != null && fixedTime == initialAt) Text(stringResource(R.string.record_late_hint), style = MaterialTheme.typography.bodySmall)

            // 4. Hold the time to record (no Save button).
            HoldToRecordButton(
                at = at,
                label = fixedTime?.let { stringResource(R.string.record_hold_at, fmtClock(it)) } ?: stringResource(R.string.record_hold_now),
                onPress = { validate() },
                onHeld = { save(anyway = false, fromHold = true) },
                onDone = { finish() },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showCustomTime = true }) { Text(stringResource(R.string.record_edit_time)) }
                if (fixedTime != null) TextButton(onClick = { fixedTime = null }) { Text(stringResource(R.string.record_back_to_now)) }
                Spacer(Modifier.weight(1f))
                // More options below the fold: one tap scrolls to them.
                if (scroll.canScrollForward) {
                    TextButton(onClick = { scrollScope.launch { scroll.animateScrollTo(scroll.maxValue) } }) {
                        Text(stringResource(R.string.record_more_below), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            androidx.compose.material3.HorizontalDivider()
            // No schedule yet for this recipient and medication: offer to make one, filled in from this form.
            if (recipient != null && medication != null &&
                vm.schedules.value.none { it.recipientId == recipient.id && it.medicationId == medication.id && vm.effectiveStatus(it, now) != com.yuval.medtracker.data.ScheduleStatus.ENDED }
            ) {
                TextButton(onClick = {
                    nav.navigate(Routes.scheduleEdit(recipientId = recipient.id, medicationId = medication.id, amount = amount.trim(), unit = unit.trim()))
                }) { Text(stringResource(R.string.record_make_schedule)) }
            }

            // Schedule slot link
            if (medication != null && (slotCandidates.isNotEmpty() || !linkChoice.isNullOrEmpty())) {
                SectionTitle(stringResource(R.string.record_slot_title))
                GreyBox {
                    val chosenLabel = context.slotLongLabel(vm, linkedKey)
                    Text(
                        when {
                            linkChoice == null && dueSlot != null -> stringResource(R.string.record_slot_auto, chosenLabel ?: "")
                            linkChoice == null -> stringResource(R.string.record_slot_not_chosen)
                            linkedKey == null -> stringResource(R.string.record_slot_none)
                            else -> chosenLabel ?: ""
                        },
                    )
                    vm.slotView(linkedKey)?.let { v ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DoseLead(medication, v.slot.dose.amount, v.slot.dose.unit, keepSpace = false, box = 16.dp)
                            Text(stringResource(R.string.record_slot_dose, context.doseText(v.slot.dose, medication.unit)), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    TextButton(onClick = { showSlotPicker = true }) { Text(stringResource(R.string.record_slot_change)) }
                }
            }

            GivenByField(
                members = members,
                myUid = vm.myUid(),
                myFallbackName = vm.myName(),
                selectedUid = givenByUid,
                otherName = otherName,
                onSelect = { givenByUid = it },
                onOtherName = { otherName = it },
            )
            if ("other" in errors) Text(stringResource(R.string.record_need_other_name), color = MaterialTheme.colorScheme.error)

            if (type?.offerTemperature == true) {
                OutlinedTextField(
                    value = temperature,
                    onValueChange = { temperature = it },
                    label = { Text(stringResource(R.string.record_temperature)) },
                    isError = "temperature" in errors,
                    supportingText = { if ("temperature" in errors) Text(stringResource(R.string.record_temperature_invalid)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.record_note)) },
                modifier = Modifier.fillMaxWidth(),
            )

            // All rules, folded (the warning itself sits above the hold button).
            if (medication != null && recipient != null) {
                val offlineNote = if (!online) {
                    stringResource(R.string.offline_rule_note, lastSynced?.let { context.fmtTime(it) } ?: "—")
                } else null
                val others = lines.filter { !it.violated }
                if (others.isNotEmpty() || lines.isEmpty()) {
                    TextButton(onClick = { showAllRules = !showAllRules }) {
                        Text(stringResource(if (showAllRules) R.string.rules_hide_all else R.string.rules_show_all))
                    }
                    if (showAllRules) {
                        GreyBox {
                            if (lines.isEmpty()) Text(stringResource(R.string.rules_none_set))
                            others.forEach { StatusLine(context.ruleLineText(it, at, nameOf), violated = false) }
                            if (violated.isEmpty()) offlineNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }

            // Rule-clear alert opt-in (only when a set rule would apply after this dose).
            val clearAt = if (medication != null && recipient != null) clearPreviewFor(at) else null
            if (clearAt != null) {
                GreyBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.record_notify_clear))
                            Text(stringResource(R.string.record_notify_clear_at, context.fmtTime(clearAt)), style = MaterialTheme.typography.bodySmall)
                        }
                        androidx.compose.material3.Switch(checked = notifyOn, onCheckedChange = { notifyOn = it })
                    }
                    if (notifyOn) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = notifyWho == NotifyClear.ME.name,
                                onClick = { notifyWho = NotifyClear.ME.name },
                                label = { Text(stringResource(R.string.record_notify_me)) },
                            )
                            FilterChip(
                                selected = notifyWho == NotifyClear.ALL.name,
                                onClick = { notifyWho = NotifyClear.ALL.name },
                                label = { Text(stringResource(R.string.record_notify_all)) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showPicker && recipient != null) {
        MedicationPickerSheet(
            vm = vm,
            recipient = recipient,
            medications = medications,
            types = types,
            admins = admins,
            now = now,
            onPick = { medicationId = it.id; showPicker = false },
            onNew = { showPicker = false; showNewMed = true },
            onDismiss = { showPicker = false },
        )
    }

    if (showNewMed && recipient != null) {
        NewMedicationDialog(
            recipient = recipient,
            types = types,
            medications = medications,
            existingNames = medications.map { it.name.trim().lowercase() }.toSet(),
            onUseExisting = { med, alsoShow ->
                if (alsoShow && !med.isFor(recipient.id)) vm.saveMedication(med.copy(recipientIds = med.recipientIds + recipient.id))
                medicationId = med.id
                showNewMed = false
            },
            onDismiss = { showNewMed = false },
            onSave = { med ->
                vm.addUnit(med.unit) // remembered in the unit list if new
                val id = vm.saveMedication(med)
                if (id != null) medicationId = id
                showNewMed = false
            },
        )
    }

    if (showNoteChange && noteSchedule != null && notePos != null) {
        com.yuval.medtracker.ui.NoteChangeDialog(
            noteSchedule, notePos,
            onPick = { p -> pickLoc = p.loc; pickUse = p.use },
            onDismiss = { showNoteChange = false },
        )
    }
    if (showCustomTime) {
        PickDateTimeDialog(
            initial = at,
            onPicked = { fixedTime = it },
            onDismiss = { showCustomTime = false },
        )
    }

    if (askMissed && medication != null) {
        fun pick(key: String) {
            linkChoice = key
            askMissed = false
            save(anyway = false)
        }
        AlertDialog(
            onDismissRequest = { askMissed = false },
            title = { Text(stringResource(R.string.record_missed_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.record_missed_body, recipient?.name ?: "", medication.name))
                    missedEarlier.sortedByDescending { it.slot.windowStart }.forEach { v ->
                        OutlinedButton(onClick = { pick(v.slot.key) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.record_missed_option, context.partName(v.slot.part), context.doseText(v.slot.dose, medication.unit)))
                        }
                    }
                    val current = dueSlot
                    OutlinedButton(onClick = { pick(current?.slot?.key ?: "") }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (current != null) stringResource(R.string.record_missed_current, context.partName(current.slot.part), context.doseText(current.slot.dose, medication.unit))
                            else stringResource(R.string.record_missed_unlinked),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { askMissed = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showSlotPicker || askSlot) {
        val asking = askSlot
        SlotPickerDialog(
            title = stringResource(R.string.record_slot_ask_title),
            body = if (asking) stringResource(R.string.record_slot_ask_body) else null,
            options = slotCandidates + listOfNotNull(vm.slotView(linkedKey)?.takeIf { v -> slotCandidates.none { it.slot.key == v.slot.key } }),
            selected = linkedKey,
            onPick = { key ->
                linkChoice = key ?: ""
                showSlotPicker = false
                askSlot = false
                if (asking) save(anyway = false)
            },
            onDismiss = { showSlotPicker = false; askSlot = false },
        )
    }

    confirmLines?.let { list ->
        AlertDialog(
            onDismissRequest = { confirmLines = null },
            title = { Text(stringResource(R.string.confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.confirm_body))
                    list.forEach { Text(context.wouldViolateText(it), color = LocalStatusColors.current.amber, fontWeight = FontWeight.Medium) }
                }
            },
            confirmButton = {
                TextButton(onClick = { confirmLines = null; save(anyway = true) }) { Text(stringResource(R.string.confirm_record_anyway)) }
            },
            dismissButton = { TextButton(onClick = { confirmLines = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/**
 * The medication list, grouped by type, with recent ones first. Used by Record and by Add schedule.
 * [showStatus] adds the "next time with no set-rule violations" line (Record only); [onNew] adds
 * "+ New medication" at the end.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MedicationPickerSheet(
    vm: AppViewModel,
    recipient: Recipient?,
    medications: List<Medication>,
    types: List<MedType>,
    admins: List<Administration>,
    now: Long,
    onPick: (Medication) -> Unit,
    onNew: (() -> Unit)?,
    onDismiss: () -> Unit,
    showStatus: Boolean = true,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val active = medications.filter { !it.archived }
    // Medications set for other recipients only are hidden until "Show all", then shown faded.
    var showAll by rememberSaveable { mutableStateOf(false) }
    fun usual(m: Medication) = recipient == null || m.isFor(recipient.id)
    val hiddenCount = active.count { !usual(it) }
    val listed = if (showAll) active else active.filter { usual(it) }
    val recipientAdmins = recipient?.let { vm.adminsFor(it.id, admins) } ?: emptyList()
    val lastGiven = recipientAdmins.groupBy { it.medicationId }.mapValues { (_, l) -> l.maxOf { it.givenAt } }
    val recent = active.filter { usual(it) && it.id in lastGiven }.sortedByDescending { lastGiven[it.id] }.take(5)
    val recentIds = recent.map { it.id }.toSet()
    val rest = listed.filter { it.id !in recentIds }
    val noTypeLabel = stringResource(R.string.picker_no_type)
    val groups: List<Pair<String, List<Medication>>> =
        types.map { t -> t.name to rest.filter { it.typeId == t.id } } +
            listOf(noTypeLabel to rest.filter { m -> types.none { it.id == m.typeId } })

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            stringResource(R.string.picker_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            if (active.isEmpty()) {
                item { Text(stringResource(R.string.picker_empty), modifier = Modifier.padding(16.dp)) }
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.picker_recent), Modifier.padding(horizontal = 16.dp)) }
                items(recent, key = { "r" + it.id }) { m -> PickerRow(vm, m, types, recipientAdmins, now, context, onPick, showStatus, usual = true) }
            }
            groups.filter { it.second.isNotEmpty() }.forEach { (title, meds) ->
                item(key = "h$title") { SectionTitle(title, Modifier.padding(horizontal = 16.dp)) }
                items(meds, key = { it.id }) { m -> PickerRow(vm, m, types, recipientAdmins, now, context, onPick, showStatus, usual(m)) }
            }
            if (recipient != null && hiddenCount > 0) {
                item {
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                    TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        Text(
                            if (showAll) stringResource(R.string.picker_show_usual, recipient.name)
                            else stringResource(R.string.picker_show_all, hiddenCount),
                        )
                    }
                }
            }
            if (onNew != null) {
                item {
                    if (recipient == null || hiddenCount == 0) HorizontalDivider()
                    TextButton(onClick = onNew, modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                        Text(stringResource(R.string.picker_new))
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(
    vm: AppViewModel,
    m: Medication,
    types: List<MedType>,
    recipientAdmins: List<Administration>,
    now: Long,
    context: android.content.Context,
    onPick: (Medication) -> Unit,
    showStatus: Boolean,
    usual: Boolean,
) {
    val relationships by vm.relationships.collectAsStateWithLifecycle()
    val next = if (!showStatus) null else RuleEngine.nextClearTime(m, vm.relatedTo(m.id, relationships), recipientAdmins, now)
    Column(
        Modifier.fillMaxWidth().clickable { onPick(m) }.padding(horizontal = 16.dp, vertical = 10.dp)
            .alpha(if (usual) 1f else 0.5f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MedIconLead(m)
            Text(m.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(m.unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!usual) {
            Text(
                stringResource(R.string.picker_for, vm.recipientNames(m.recipientIds)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Only shown when recording it now would violate a set rule.
        if (next != null) StatusLine(stringResource(R.string.status_next_clear, context.fmtTime(next)), violated = true)
    }
}

@Composable
internal fun NewMedicationDialog(
    recipient: Recipient,
    types: List<MedType>,
    medications: List<Medication>,
    existingNames: Set<String>,
    onUseExisting: (Medication, alsoShow: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Medication) -> Unit,
) {
    var alsoShow by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf("") }
    var typeId by rememberSaveable { mutableStateOf(types.firstOrNull()?.id) }
    val firstUnit = LocalAppViewModel.current.unitOptions.value.firstOrNull() ?: ""
    var unit by rememberSaveable { mutableStateOf(firstUnit) }
    var dose by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<Int?>(null) }
    var addingType by remember { mutableStateOf(false) }
    val vm = LocalAppViewModel.current
    val noType = stringResource(R.string.editmed_type_none)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.newmed_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; nameError = null },
                    label = { Text(stringResource(R.string.editmed_name)) },
                    isError = nameError != null,
                    supportingText = { nameError?.let { Text(stringResource(it)) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Offer an existing medication (often one set for another recipient) instead of a duplicate.
                val matches = matchingMedications(name, medications).take(3)
                if (matches.isNotEmpty()) {
                    GreyBox {
                        Text(stringResource(R.string.newmed_existing), style = MaterialTheme.typography.labelLarge)
                        if (matches.any { !it.isFor(recipient.id) }) {
                            Row(Modifier.fillMaxWidth().clickable { alsoShow = !alsoShow }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(alsoShow, { alsoShow = it })
                                Text(stringResource(R.string.newmed_also_show, recipient.name), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        matches.forEach { m ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MedIconLead(m)
                                Column(Modifier.weight(1f)) {
                                    Text(m.name, fontWeight = FontWeight.Medium)
                                    val forText = if (m.recipientIds.isEmpty()) null else stringResource(R.string.med_for, vm.recipientNames(m.recipientIds))
                                    Text(
                                        if (forText == null) m.unit else stringResource(R.string.newmed_existing_row, forText, m.unit),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            OutlinedButton(onClick = { onUseExisting(m, alsoShow) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.newmed_use, m.name))
                            }
                        }
                    }
                    Text(stringResource(R.string.newmed_or_new), style = MaterialTheme.typography.bodySmall)
                }
                DropdownField(
                    label = stringResource(R.string.editmed_type),
                    selectedText = types.firstOrNull { it.id == typeId }?.name ?: noType,
                    options = types.map { it.id as String? } + listOf(null, NEW_TYPE),
                    optionText = { id ->
                        if (id == NEW_TYPE) stringResource(R.string.newmed_new_type)
                        else types.firstOrNull { it.id == id }?.name ?: noType
                    },
                    onSelect = { if (it == NEW_TYPE) addingType = true else typeId = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                SuggestField(
                    label = stringResource(R.string.editmed_unit),
                    value = unit,
                    suggestions = LocalAppViewModel.current.unitOptions.collectAsStateWithLifecycle().value,
                    onValueChange = { unit = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = it },
                    label = { Text(stringResource(R.string.newmed_dose_for, recipient.name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.newmed_hint), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = name.trim()
                nameError = when {
                    n.isEmpty() -> R.string.error_name_required
                    n.lowercase() in existingNames -> R.string.error_name_taken
                    else -> null
                }
                if (nameError == null) {
                    onSave(
                        Medication(
                            id = "",
                            name = n,
                            typeId = typeId,
                            unit = unit.trim(),
                            quickPicks = emptyList(),
                            notes = "",
                            intervalHours = null,
                            capCount = null,
                            capHours = null,
                            archived = false,
                            rulesSetUp = false,
                            defaultDoses = if (dose.isNotBlank()) mapOf(recipient.id to DefaultDose(dose.trim(), unit.trim())) else emptyMap(),
                        ),
                    )
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )

    // "+ New type": the same form as the Types tab; the new type is selected straight away.
    if (addingType) {
        TypeDialog(
            type = MedType("", "", offerTemperature = false, order = (types.maxOfOrNull { it.order } ?: -1) + 1),
            inUse = false,
            onDismiss = { addingType = false },
            onSave = { t ->
                vm.saveType(t)?.let { typeId = it }
                addingType = false
            },
            onDelete = {},
        )
    }
}

/** Dropdown value for "+ New type" (also used by Edit medication). */
internal const val NEW_TYPE = "__new_type__"

/** One of the recipient's recent medications on Record: icon and name; the chosen one is outlined. */
@Composable
private fun MedTile(m: Medication, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Row(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(if (selected) c.secondaryContainer else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MedIconLead(m, 18.dp)
        Text(
            m.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}
