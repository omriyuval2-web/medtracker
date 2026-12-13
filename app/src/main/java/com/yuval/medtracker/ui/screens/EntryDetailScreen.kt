package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.ui.adminNote
import com.yuval.medtracker.ui.MedIconLead
import com.yuval.medtracker.ui.DoseLead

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.data.EditFields
import com.yuval.medtracker.data.FieldChange
import com.yuval.medtracker.ui.AmberBox
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.GivenByField
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.LabeledValue
import com.yuval.medtracker.ui.LocalAppMessages
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.PickDateDialog
import com.yuval.medtracker.ui.PickTimeDialog
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.SuggestField
import com.yuval.medtracker.ui.fmtClock
import com.yuval.medtracker.ui.fmtTemperature
import com.yuval.medtracker.ui.fmtTime
import com.yuval.medtracker.ui.localDate
import com.yuval.medtracker.ui.parseNumber
import com.yuval.medtracker.ui.snapshotText
import com.yuval.medtracker.ui.SlotPickerDialog
import com.yuval.medtracker.ui.linkCandidates
import com.yuval.medtracker.ui.relink
import com.yuval.medtracker.ui.slotLongLabel
import com.yuval.medtracker.ui.slotView
import androidx.compose.material3.TextButton
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val auditDateTime = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.getDefault())

/** "14:00" when both times are on the same day, otherwise "3 Nov 14:00". */
private fun auditTime(ms: Long, other: Long): String =
    if (localDate(ms) == localDate(other)) fmtClock(ms)
    else auditDateTime.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
fun EntryDetailScreen(nav: NavController, id: String) {
    val vm = LocalAppViewModel.current
    val admins by vm.administrations.collectAsStateWithLifecycle()
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val a = admins.firstOrNull { it.id == id }
    var editing by rememberSaveable { mutableStateOf(false) }
    var showSlotPicker by remember { mutableStateOf(false) }
    vm.schedules.collectAsStateWithLifecycle().value
    vm.slotStates.collectAsStateWithLifecycle().value
    val messages = LocalAppMessages.current
    val context = LocalContext.current
    // Soft delete with Undo for 10 seconds, as the spec asks.
    val deleteEntry: (Administration) -> Unit = { entry ->
        vm.setAdministrationDeleted(entry.id, true)
        nav.popBackStack()
        messages.showUndo(context.getString(R.string.history_deleted)) { vm.setAdministrationDeleted(entry.id, false) }
    }

    AppScreen(
        title = stringResource(if (editing) R.string.detail_edit_title else R.string.detail_title),
        nav = nav,
        actions = {
            if (a != null && !a.deleted && !editing) {
                IconButton(onClick = { editing = true }) { Icon(Icons.Filled.Edit, stringResource(R.string.action_edit)) }
                IconButton(onClick = { deleteEntry(a) }) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete)) }
            }
        },
    ) { padding ->
        if (a == null) {
            Text(stringResource(R.string.detail_not_found), modifier = Modifier.padding(padding).padding(16.dp))
            return@AppScreen
        }
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (editing) {
                EditEntryForm(a, onDone = { editing = false })
            } else {
                val recipientName = recipients.firstOrNull { it.id == a.recipientId }?.name ?: ""
                LabeledValue(stringResource(R.string.detail_recipient), recipientName)
                val med = vm.medication(a.medicationId)
                LabeledValue(stringResource(R.string.detail_medication), med?.name ?: a.medicationName) { MedIconLead(med) }
                LabeledValue(stringResource(R.string.detail_dose), "${a.amount} ${a.unit}".trim()) {
                    DoseLead(med, a.amount, a.unit, keepSpace = false)
                }
                LabeledValue(stringResource(R.string.detail_time_given), context.fmtTime(a.givenAt))
                LabeledValue(stringResource(R.string.detail_given_by), vm.nameOf(a.givenByUid, a.givenByName))
                LabeledValue(
                    stringResource(R.string.detail_recorded),
                    stringResource(R.string.detail_recorded_value, context.fmtTime(a.recordedAt), vm.nameOf(a.recordedByUid, a.recordedByName)),
                )
                a.temperature?.let { LabeledValue(stringResource(R.string.detail_temperature), stringResource(R.string.history_temp, fmtTemperature(it))) }
                if (a.note.isNotBlank()) LabeledValue(stringResource(R.string.detail_note), a.note)
                vm.adminNote(a).takeIf { it.isNotBlank() }?.let { LabeledValue(stringResource(R.string.detail_schedule_note), it) }

                // Schedule slot link (editable)
                val candidates = vm.linkCandidates(a.recipientId, a.medicationId, a.givenAt, excludeAdminId = a.id)
                if (a.slotKey != null || candidates.isNotEmpty()) {
                    LabeledValue(
                        stringResource(R.string.detail_slot),
                        context.slotLongLabel(vm, a.slotKey) ?: stringResource(R.string.slot_link_none),
                    )
                    if (!a.deleted) {
                        TextButton(onClick = { showSlotPicker = true }) { Text(stringResource(R.string.detail_slot_change)) }
                    }
                    if (showSlotPicker) {
                        SlotPickerDialog(
                            title = stringResource(R.string.record_slot_ask_title),
                            body = null,
                            options = candidates + listOfNotNull(vm.slotView(a.slotKey)?.takeIf { v -> candidates.none { it.slot.key == v.slot.key } }),
                            selected = a.slotKey,
                            onPick = { key -> vm.relink(a, key, context); showSlotPicker = false },
                            onDismiss = { showSlotPicker = false },
                        )
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionTitle(stringResource(R.string.detail_snapshot_title))
                if (a.violations.isEmpty()) {
                    GreyBox { Text(stringResource(R.string.detail_snapshot_none)) }
                } else {
                    AmberBox {
                        a.violations.forEach { Text(context.snapshotText(it)) }
                        if (a.recordedAnyway) Text(stringResource(R.string.detail_recorded_anyway), style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionTitle(stringResource(R.string.detail_edit_trail))
                if (a.edits.isEmpty()) {
                    Text(stringResource(R.string.detail_edit_trail_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                a.edits.sortedBy { it.at }.forEach { e ->
                    val whenText = context.fmtTime(e.at)
                    e.changes.forEach { c ->
                        val line = when (c.field) {
                            EditFields.DELETED -> stringResource(R.string.audit_deleted, e.byName, whenText)
                            EditFields.RESTORED -> stringResource(R.string.audit_restored, e.byName, whenText)
                            else -> stringResource(
                                R.string.audit_line,
                                fieldLabel(c.field),
                                c.from.ifEmpty { stringResource(R.string.empty_value) },
                                c.to.ifEmpty { stringResource(R.string.empty_value) },
                                e.byName,
                                whenText,
                            )
                        }
                        Text(line, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!a.deleted) {
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = { deleteEntry(a) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.detail_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun fieldLabel(field: String): String = stringResource(
    when (field) {
        EditFields.TIME -> R.string.field_time
        EditFields.AMOUNT -> R.string.field_amount
        EditFields.UNIT -> R.string.field_unit
        EditFields.GIVEN_BY -> R.string.field_given_by
        EditFields.NOTE -> R.string.field_note
        EditFields.SLOT -> R.string.field_slot
        else -> R.string.field_temperature
    },
).replaceFirstChar { it.uppercase() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditEntryForm(a: Administration, onDone: () -> Unit) {
    val vm = LocalAppViewModel.current
    val members by vm.members.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var amount by rememberSaveable { mutableStateOf(a.amount) }
    var unit by rememberSaveable { mutableStateOf(a.unit) }
    var time by rememberSaveable { mutableStateOf(a.givenAt) }
    var givenByUid by rememberSaveable { mutableStateOf(a.givenByUid) }
    var otherName by rememberSaveable { mutableStateOf(if (a.givenByUid == null) a.givenByName else "") }
    var note by rememberSaveable { mutableStateOf(a.note) }
    var temperature by rememberSaveable { mutableStateOf(a.temperature?.let { fmtTemperature(it) } ?: "") }
    var showCustomTime by remember { mutableStateOf(false) }
    var clockPulse by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var tempError by remember { mutableStateOf(false) }
    val offersTemp = a.temperature != null || vm.type(vm.medication(a.medicationId)?.typeId)?.offerTemperature == true

    Text(stringResource(R.string.detail_edit_rules_note), style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = amount, onValueChange = { amount = it },
            label = { Text(stringResource(R.string.record_amount)) }, singleLine = true, modifier = Modifier.weight(1f),
        )
        SuggestField(
            label = stringResource(R.string.record_unit), value = unit,
            suggestions = vm.unitOptions.collectAsStateWithLifecycle().value, onValueChange = { unit = it }, modifier = Modifier.weight(1f),
        )
    }
    SectionTitle(stringResource(R.string.record_time))
    com.yuval.medtracker.ui.TimeClock(at = time, pulse = clockPulse, caption = null)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(onClick = { showCustomTime = true }, label = { Text(stringResource(R.string.record_time_custom)) })
    }
    GivenByField(
        members = members, myUid = vm.myUid(), myFallbackName = vm.myName(),
        selectedUid = givenByUid, otherName = otherName,
        onSelect = { givenByUid = it }, onOtherName = { otherName = it },
    )
    if (offersTemp) {
        OutlinedTextField(
            value = temperature, onValueChange = { temperature = it; tempError = false },
            label = { Text(stringResource(R.string.record_temperature)) },
            isError = tempError,
            supportingText = { if (tempError) Text(stringResource(R.string.record_temperature_invalid)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.record_note)) }, modifier = Modifier.fillMaxWidth())

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
        Button(
            onClick = {
                val temp = if (temperature.isBlank()) null else parseNumber(temperature)?.let { (it * 10).roundToInt() / 10.0 }
                if (temperature.isNotBlank() && temp == null) { tempError = true; return@Button }
                val newGivenByName = if (givenByUid == null) otherName.trim()
                else vm.nameOf(givenByUid, if (givenByUid == a.givenByUid) a.givenByName else "")
                val changes = mutableListOf<FieldChange>()
                val fields = mutableMapOf<String, Any?>()
                if (time != a.givenAt) {
                    changes += FieldChange(EditFields.TIME, auditTime(a.givenAt, time), auditTime(time, a.givenAt))
                    fields["givenAt"] = time
                }
                if (amount.trim() != a.amount) { changes += FieldChange(EditFields.AMOUNT, a.amount, amount.trim()); fields["amount"] = amount.trim() }
                if (unit.trim() != a.unit) { changes += FieldChange(EditFields.UNIT, a.unit, unit.trim()); fields["unit"] = unit.trim() }
                if (givenByUid != a.givenByUid || newGivenByName != a.givenByName) {
                    changes += FieldChange(EditFields.GIVEN_BY, vm.nameOf(a.givenByUid, a.givenByName), newGivenByName)
                    fields["givenByUid"] = givenByUid
                    fields["givenByName"] = newGivenByName
                }
                if (note.trim() != a.note) { changes += FieldChange(EditFields.NOTE, a.note, note.trim()); fields["note"] = note.trim() }
                if (temp != a.temperature) {
                    changes += FieldChange(EditFields.TEMPERATURE, a.temperature?.let { fmtTemperature(it) } ?: "", temp?.let { fmtTemperature(it) } ?: "")
                    fields["temperature"] = temp
                }
                if (changes.isNotEmpty()) vm.editAdministration(a.id, fields, vm.editEntry(changes))
                onDone()
            },
            modifier = Modifier.weight(1f),
        ) { Text(stringResource(R.string.action_save)) }
    }

    if (showCustomTime) {
        com.yuval.medtracker.ui.PickDateTimeDialog(
            initial = time,
            onPicked = { time = it; clockPulse++ },
            onDismiss = { showCustomTime = false },
        )
    }
}
