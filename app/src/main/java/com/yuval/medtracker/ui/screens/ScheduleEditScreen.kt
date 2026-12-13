package com.yuval.medtracker.ui.screens

import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import com.yuval.medtracker.ui.saveScheduleNote
import com.yuval.medtracker.ui.noteNext
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.DayPart
import com.yuval.medtracker.data.Schedule
import com.yuval.medtracker.data.ScheduleDose
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.ScheduleKind
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.data.ScheduleVersion
import com.yuval.medtracker.data.step
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.DropdownField
import com.yuval.medtracker.ui.LocalAppMessages
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.PickDateDialog
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.editScheduleFrom
import com.yuval.medtracker.ui.fmtDate
import com.yuval.medtracker.ui.fmtMinutes
import com.yuval.medtracker.ui.partName
import com.yuval.medtracker.ui.saveSchedule
import com.yuval.medtracker.ui.scheduleName
import com.yuval.medtracker.ui.today

private val FRACTIONS = listOf("¼", "½", "¾", "1", "1½", "2")

/**
 * Add a schedule (recipient, medication, day parts with doses, start date + first slot, end),
 * or, with [scheduleId], edit its doses and day parts from a chosen date.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditScreen(
    nav: NavController,
    scheduleId: String?,
    initialRecipientId: String?,
    initialMedicationId: String?,
    initialAmount: String? = null,
    initialUnit: String? = null,
) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val messages = LocalAppMessages.current
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val medications by vm.medications.collectAsStateWithLifecycle()
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    val unitOptions by vm.unitOptions.collectAsStateWithLifecycle()
    val settings by vm.dayParts.collectAsStateWithLifecycle()

    val existing: Schedule? = schedules.firstOrNull { it.id == scheduleId }
    val editing = scheduleId != null
    val todayDate = today()

    var recipientId by rememberSaveable { mutableStateOf(initialRecipientId) }
    var medicationId by rememberSaveable { mutableStateOf(initialMedicationId) }
    var startDate by rememberSaveable { mutableStateOf(todayDate.toString()) }
    var firstPart by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf(ScheduleKind.COURSE.name) }
    var days by rememberSaveable { mutableStateOf("5") }
    // Once every few days (Once a day only).
    var everyOn by rememberSaveable { mutableStateOf(false) }
    var everyText by rememberSaveable { mutableStateOf("2") }
    var fromDate by rememberSaveable { mutableStateOf(todayDate.toString()) }
    var showDate by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var showNewMed by remember { mutableStateOf(false) }
    val types by vm.types.collectAsStateWithLifecycle()
    val admins by vm.administrations.collectAsStateWithLifecycle()
    var errors by remember { mutableStateOf(setOf<String>()) }
    val chosen = remember { mutableStateMapOf<DayPart, Boolean>() }
    val amounts = remember { mutableStateMapOf<DayPart, String>() }
    val units = remember { mutableStateMapOf<DayPart, String>() }
    var loaded by rememberSaveable { mutableStateOf(false) }
    // Schedule note: a fixed text, places to rotate through (one per line here), uses to count.
    var fixedNote by rememberSaveable { mutableStateOf("") }
    var locOn by rememberSaveable { mutableStateOf(false) }
    var locText by rememberSaveable { mutableStateOf("") }
    var locNext by rememberSaveable { mutableStateOf(0) }
    var useOn by rememberSaveable { mutableStateOf(false) }
    var usesText by rememberSaveable { mutableStateOf("4") }
    var useNext by rememberSaveable { mutableStateOf(0) }
    var addingLoc by remember { mutableStateOf(false) }
    val locList = locText.split("\n").filter { it.isNotBlank() }
    val defaultLeft = stringResource(R.string.note_default_left)
    val defaultRight = stringResource(R.string.note_default_right)

    // Editing: start from the doses that apply on the chosen date.
    LaunchedEffect(existing?.id) {
        if (existing != null && !loaded) {
            recipientId = existing.recipientId
            medicationId = existing.medicationId
            kind = existing.kind.name
            everyOn = existing.step > 1
            everyText = existing.step.toString()
            val v = ScheduleEngine.versionFor(existing, todayDate) ?: existing.versions.lastOrNull()
            v?.doses?.forEach { (p, d) -> chosen[p] = true; amounts[p] = d.amount; units[p] = d.unit }
            fixedNote = existing.fixedNote
            locOn = existing.noteLocations.isNotEmpty()
            locText = existing.noteLocations.joinToString("\n")
            useOn = existing.noteUses > 0
            if (existing.noteUses > 0) usesText = existing.noteUses.toString()
            val n = vm.noteNext(existing)
            locNext = n.loc
            useNext = n.use
            loaded = true
        }
    }

    val activeRecipients = recipients.filter { !it.archived }.sortedBy { it.name.lowercase() }
    val activeMeds = medications.filter { !it.archived || it.id == medicationId }
    val recipient = recipients.firstOrNull { it.id == recipientId }
    val medication = medications.firstOrNull { it.id == medicationId }
    val isCourse = kind == ScheduleKind.COURSE.name
    // A course keeps its day parts; only their doses change.
    // A course keeps its day parts; only their doses change. Once every few days is always Once a day.
    val partsLocked = editing && (existing?.kind == ScheduleKind.COURSE || (existing?.step ?: 1) > 1)
    val everyN = if (everyOn) everyText.trim().toIntOrNull() else 1
    val parts = DayPart.entries.filter { chosen[it] == true }
    val usesMidday = DayPart.MIDDAY in parts

    fun prefill(p: DayPart) {
        if (amounts[p].isNullOrBlank()) {
            // Opened from Record: the dose on that form; otherwise the recipient's default.
            if (!initialAmount.isNullOrBlank() && recipientId == initialRecipientId && medicationId == initialMedicationId) {
                amounts[p] = initialAmount
                units[p] = initialUnit?.takeIf { it.isNotBlank() && it != medication?.unit } ?: ""
                return
            }
            val d = recipient?.let { r -> medication?.defaultDoses?.get(r.id) }
            amounts[p] = d?.amount ?: ""
            units[p] = d?.unit?.takeIf { it != medication?.unit } ?: ""
        }
    }

    val usesN = usesText.trim().toIntOrNull()

    /** [base] with the note settings from this page, starting where "Next dose" says. */
    fun noted(base: Schedule): Schedule {
        val locs = if (locOn) locList else emptyList()
        val uses = if (useOn) usesN ?: 0 else 0
        return base.copy(
            fixedNote = fixedNote.trim(),
            noteLocations = locs,
            noteUses = uses,
            noteStartLoc = if (locs.isEmpty()) 0 else locNext.coerceIn(0, locs.size - 1),
            noteStartUse = if (uses <= 0) 0 else useNext.coerceIn(0, uses - 1),
            noteSetAt = System.currentTimeMillis(),
        )
    }

    fun save() {
        val e = mutableSetOf<String>()
        if (useOn && (usesN == null || usesN !in 2..99)) e += "uses"
        if (recipient == null) e += "recipient"
        if (medication == null) e += "medication"
        if (parts.isEmpty()) e += "parts"
        if (parts.any { amounts[it].isNullOrBlank() }) e += "dose"
        val n = days.trim().toIntOrNull()
        if (!editing && isCourse && (n == null || n < 1)) e += "days"
        if (!editing && everyOn && (everyN == null || everyN < 2)) e += "every"
        errors = e
        if (e.isNotEmpty()) return
        val doses = parts.associateWith { ScheduleDose(amounts[it]!!.trim(), units[it]?.trim().orEmpty()) }
        if (existing != null) {
            vm.editScheduleFrom(existing, java.time.LocalDate.parse(fromDate), doses)
            // The note is saved only if something in it changed (so it doesn't restart for nothing).
            val updated = noted(existing)
            val n = vm.noteNext(existing)
            val same = updated.fixedNote == existing.fixedNote && updated.noteLocations == existing.noteLocations &&
                updated.noteUses == existing.noteUses &&
                (updated.noteLocations.isEmpty() || updated.noteStartLoc == n.loc) &&
                (updated.noteUses <= 0 || updated.noteStartUse == n.use)
            if (!same) vm.saveScheduleNote(updated)
        } else {
            val start = java.time.LocalDate.parse(startDate)
            val first = DayPart.of(firstPart)?.takeIf { it in parts } ?: parts.first()
            vm.saveSchedule(
                noted(Schedule(
                    id = "",
                    recipientId = recipient!!.id,
                    medicationId = medication!!.id,
                    medicationName = medication.name,
                    kind = if (isCourse) ScheduleKind.COURSE else ScheduleKind.ONGOING,
                    days = if (isCourse) n else null,
                    startDate = start,
                    firstPart = first,
                    versions = listOf(ScheduleVersion(start, doses)),
                    status = ScheduleStatus.ACTIVE,
                    pauses = emptyList(),
                    endedAt = null,
                    extraSlots = 0,
                    createdAt = System.currentTimeMillis(),
                    createdByName = vm.myName(),
                    everyDays = if (everyOn) everyN!! else 1,
                )),
            )
        }
        messages.show(context.getString(R.string.editsched_saved))
        nav.popBackStack()
    }

    AppScreen(title = stringResource(if (editing) R.string.editsched_title_edit else R.string.editsched_title_new), nav = nav) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (editing && existing != null) {
                Text(
                    stringResource(R.string.schedules_row, recipient?.name ?: "", vm.scheduleName(existing)),
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                SectionTitle(stringResource(R.string.editsched_recipient))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeRecipients.forEach { r ->
                        FilterChip(
                            selected = r.id == recipientId,
                            onClick = { recipientId = r.id },
                            label = { Text(r.name) },
                            leadingIcon = { RecipientAvatar(r, size = 22) },
                        )
                    }
                }
                if ("recipient" in errors) Text(stringResource(R.string.editsched_need_recipient), color = MaterialTheme.colorScheme.error)

                SectionTitle(stringResource(R.string.editsched_medication))
                OutlinedCard(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                medication?.name ?: stringResource(R.string.editsched_choose),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (medication == null && "medication" in errors) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            types.firstOrNull { it.id == medication?.typeId }?.let { Text(it.name, style = MaterialTheme.typography.bodySmall) }
                        }
                        Text(stringResource(R.string.record_change), color = MaterialTheme.colorScheme.primary)
                    }
                }
                if ("medication" in errors) Text(stringResource(R.string.editsched_need_medication), color = MaterialTheme.colorScheme.error)
            }

            if (editing) {
                SectionTitle(stringResource(R.string.editsched_from))
                OutlinedCard(onClick = { showDate = "from" }, modifier = Modifier.fillMaxWidth()) {
                    Text(fmtDate(java.time.LocalDate.parse(fromDate)), modifier = Modifier.padding(16.dp))
                }
                Text(stringResource(R.string.editsched_from_hint), style = MaterialTheme.typography.bodySmall)
            }

            if (!editing) {
                SectionTitle(stringResource(R.string.editsched_often))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !everyOn, onClick = { everyOn = false })
                    Text(stringResource(R.string.editsched_every_day))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = everyOn, onClick = {
                        everyOn = true
                        DayPart.entries.forEach { if (it != DayPart.ONCE) chosen[it] = false }
                        chosen[DayPart.ONCE] = true
                        prefill(DayPart.ONCE)
                    })
                    Text(stringResource(R.string.editsched_every_n))
                }
                if (everyOn) {
                    OutlinedTextField(
                        value = everyText,
                        onValueChange = { everyText = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text(stringResource(R.string.editsched_every_label)) },
                        isError = "every" in errors,
                        supportingText = { if ("every" in errors) Text(stringResource(R.string.editsched_need_every)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
                    )
                }
            }

            // Once every few days is always Once a day: just its dose, no day parts.
            if (everyOn) {
                SectionTitle(stringResource(R.string.editsched_dose))
            } else {
                SectionTitle(stringResource(R.string.editsched_parts))
                Text(
                    stringResource(if (partsLocked) R.string.editsched_course_parts_fixed else R.string.editsched_parts_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            DayPart.entries.forEach { p ->
                val on = chosen[p] == true
                if (partsLocked && !on) return@forEach
                if (everyOn && p != DayPart.ONCE) return@forEach
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = if (everyOn) 8.dp else 4.dp)) {
                        if (!everyOn) Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = on,
                                enabled = !partsLocked,
                                onCheckedChange = { c -> chosen[p] = c; if (c) prefill(p) },
                            )
                            Column(Modifier.weight(1f)) {
                                Text(context.partName(p), style = MaterialTheme.typography.bodyLarge)
                                val (ws, we) = settings.window(p)
                                Text(
                                    stringResource(R.string.editsched_window, fmtMinutes(ws), fmtMinutes(we)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (on) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 8.dp, end = 8.dp)) {
                                OutlinedTextField(
                                    value = amounts[p] ?: "",
                                    onValueChange = { amounts[p] = it },
                                    label = { Text(stringResource(R.string.editsched_amount)) },
                                    isError = "dose" in errors && amounts[p].isNullOrBlank(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                    modifier = Modifier.weight(1f),
                                )
                                val medUnit = medication?.unit ?: ""
                                val current = units[p] ?: ""
                                DropdownField(
                                    label = stringResource(R.string.editsched_unit),
                                    selectedText = if (current.isBlank()) stringResource(R.string.editmed_dose_unit_default, medUnit) else current,
                                    options = (listOf("") + unitOptions + listOf(current)).distinct(),
                                    optionText = { u -> if (u.isBlank()) stringResource(R.string.editmed_dose_unit_default, medUnit) else u },
                                    onSelect = { units[p] = it },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)) {
                                FRACTIONS.forEach { f -> AssistChip(onClick = { amounts[p] = f }, label = { Text(f) }) }
                            }
                        }
                    }
                }
            }
            if ("parts" in errors) Text(stringResource(R.string.editsched_need_part), color = MaterialTheme.colorScheme.error)
            if ("dose" in errors) Text(stringResource(R.string.editsched_need_dose), color = MaterialTheme.colorScheme.error)

            if (!editing) {
                SectionTitle(stringResource(R.string.editsched_start))
                OutlinedCard(onClick = { showDate = "start" }, modifier = Modifier.fillMaxWidth()) {
                    Text(fmtDate(java.time.LocalDate.parse(startDate)), modifier = Modifier.padding(16.dp))
                }
                if (parts.size > 1) {
                    val first = DayPart.of(firstPart)?.takeIf { it in parts } ?: parts.first()
                    DropdownField(
                        label = stringResource(R.string.editsched_first_slot),
                        selectedText = context.partName(first),
                        options = parts,
                        optionText = { context.partName(it) },
                        onSelect = { firstPart = it.key },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                SectionTitle(stringResource(R.string.editsched_end))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = isCourse, onClick = { kind = ScheduleKind.COURSE.name })
                    Text(stringResource(if (everyOn) R.string.editsched_course_doses else R.string.editsched_course))
                }
                if (isCourse) {
                    OutlinedTextField(
                        value = days,
                        onValueChange = { days = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text(stringResource(if (everyOn) R.string.editsched_doses else R.string.editsched_days)) },
                        isError = "days" in errors,
                        supportingText = {
                            val n = days.toIntOrNull()
                            when {
                                "days" in errors -> Text(stringResource(R.string.editsched_need_days))
                                everyOn && n != null && n > 0 && everyN != null && everyN > 1 -> Text(
                                    stringResource(R.string.editsched_last_dose, fmtDate(java.time.LocalDate.parse(startDate).plusDays((n - 1).toLong() * everyN))),
                                )
                                !everyOn && n != null && parts.isNotEmpty() -> Text(stringResource(R.string.editsched_course_total, n * parts.size))
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !isCourse, onClick = { kind = ScheduleKind.ONGOING.name })
                    Text(stringResource(R.string.editsched_ongoing))
                }
            }

            // Note: shown next to each dose (Today, Schedules, Record, History, reminders).
            SectionTitle(stringResource(R.string.note_section))
            OutlinedTextField(
                value = fixedNote,
                onValueChange = { fixedNote = it.take(40) },
                label = { Text(stringResource(R.string.note_fixed)) },
                placeholder = { Text(stringResource(R.string.note_fixed_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            NoteSwitch(stringResource(R.string.note_locations), stringResource(R.string.note_locations_hint), locOn) {
                locOn = it
                if (it && locList.isEmpty()) { locText = "$defaultLeft\n$defaultRight"; locNext = 0 }
            }
            if (locOn) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    locList.forEachIndexed { i, l ->
                        androidx.compose.material3.InputChip(
                            selected = false,
                            onClick = {
                                locText = locList.filterIndexed { j, _ -> j != i }.joinToString("\n")
                                if (i < locNext) locNext -= 1
                                locNext = locNext.coerceIn(0, (locList.size - 2).coerceAtLeast(0))
                            },
                            label = { Text(l) },
                            trailingIcon = {
                                androidx.compose.material3.Icon(
                                    androidx.compose.material.icons.Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.note_remove, l),
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                    }
                    AssistChip(
                        onClick = { addingLoc = true },
                        label = { Text(stringResource(R.string.note_add)) },
                        leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Add, null, Modifier.size(18.dp)) },
                    )
                }
                if (locList.isNotEmpty()) {
                    DropdownField(
                        label = stringResource(R.string.note_next),
                        selectedText = locList[locNext.coerceIn(0, locList.size - 1)],
                        options = locList.indices.toList(),
                        optionText = { locList[it] },
                        onSelect = { locNext = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            NoteSwitch(stringResource(R.string.note_uses), stringResource(R.string.note_uses_hint), useOn) { useOn = it }
            if (useOn) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = usesText,
                        onValueChange = { usesText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(stringResource(R.string.note_uses_total)) },
                        isError = "uses" in errors,
                        supportingText = { if ("uses" in errors) Text(stringResource(R.string.note_need_uses)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    val total = usesN?.takeIf { it in 1..99 } ?: 1
                    DropdownField(
                        label = stringResource(R.string.note_next),
                        selectedText = "#" + (useNext.coerceIn(0, total - 1) + 1),
                        options = (0 until total).toList(),
                        optionText = { "#" + (it + 1) },
                        onSelect = { useNext = it },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val previewLocs = if (locOn) locList else emptyList()
            val previewUses = if (useOn) usesN?.takeIf { it in 2..99 } ?: 0 else 0
            if (previewLocs.isNotEmpty() || previewUses > 0) {
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.note_shown_as), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val labels = com.yuval.medtracker.data.ScheduleNotes.previewLabels(previewLocs, previewUses, locNext, useNext, 5)
                            labels.forEachIndexed { i, t ->
                                com.yuval.medtracker.ui.NoteTag(t)
                                if (i < labels.size - 1) Text("→")
                            }
                        }
                    }
                }
            }

            Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_save)) }
            Spacer(Modifier.height(24.dp))
        }
    }

    // Prefill doses when the recipient or medication changes (new schedules only).
    LaunchedEffect(recipientId, medicationId, medication != null) {
        if (!editing) DayPart.entries.filter { chosen[it] == true }.forEach { p -> amounts[p] = ""; prefill(p) }
    }

    if (addingLoc) {
        var newLoc by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { addingLoc = false },
            title = { Text(stringResource(R.string.note_add_title)) },
            text = {
                OutlinedTextField(
                    value = newLoc,
                    onValueChange = { newLoc = it.take(20) },
                    label = { Text(stringResource(R.string.note_location)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newLoc.isNotBlank()) locText = (locList + newLoc.trim()).joinToString("\n")
                    addingLoc = false
                }) { Text(stringResource(R.string.note_add)) }
            },
            dismissButton = { TextButton(onClick = { addingLoc = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showPicker) {
        MedicationPickerSheet(
            vm = vm,
            recipient = recipient,
            medications = activeMeds,
            types = types,
            admins = admins,
            now = System.currentTimeMillis(),
            onPick = { medicationId = it.id; showPicker = false },
            onNew = if (recipient != null) ({ showPicker = false; showNewMed = true }) else null,
            onDismiss = { showPicker = false },
            showStatus = false,
        )
    }

    // "+ New medication": the same short form as on Record; the new medication is chosen straight away.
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
                vm.addUnit(med.unit)
                val id = vm.saveMedication(med)
                if (id != null) medicationId = id
                showNewMed = false
            },
        )
    }

    when (showDate) {
        "start" -> PickDateDialog(
            initial = java.time.LocalDate.parse(startDate),
            onPicked = { startDate = it.toString() },
            onDismiss = { showDate = null },
            maxDate = null,
            minDate = todayDate.minusDays(7),
        )
        "from" -> PickDateDialog(
            initial = java.time.LocalDate.parse(fromDate),
            onPicked = { fromDate = it.toString() },
            onDismiss = { showDate = null },
            maxDate = null,
            minDate = todayDate,
        )
    }
}

/** A switch with a title and a one-line hint, for the schedule note options. */
@Composable
private fun NoteSwitch(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked, onChange)
    }
}
