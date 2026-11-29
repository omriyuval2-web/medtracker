package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.data.MedType

import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.activeOrPausedSchedules
import com.yuval.medtracker.ui.effectiveStatus

import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.DefaultDose
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.RuleEngine
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.DropdownField
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.StatusLine
import com.yuval.medtracker.ui.SuggestField
import com.yuval.medtracker.ui.fmtNumber
import com.yuval.medtracker.ui.fmtTime
import com.yuval.medtracker.ui.parseNumber
import com.yuval.medtracker.ui.rememberNow

private val EMPTY_MEDICATION = Medication(
    id = "", name = "", typeId = null, unit = "ml", quickPicks = emptyList(), notes = "",
    intervalHours = null, capCount = null, capHours = null, archived = false, rulesSetUp = true, defaultDoses = emptyMap(),
)

@Composable
fun MedicationEditScreen(nav: NavController, id: String?) {
    val vm = LocalAppViewModel.current
    val medications by vm.medications.collectAsStateWithLifecycle()
    val existing = id?.let { medId -> medications.firstOrNull { it.id == medId } }

    AppScreen(
        title = stringResource(if (id == null) R.string.editmed_title_new else R.string.editmed_title),
        nav = nav,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                id == null -> MedicationForm(
                    EMPTY_MEDICATION.copy(typeId = vm.types.value.firstOrNull()?.id, unit = vm.unitOptions.value.firstOrNull() ?: ""),
                    nav,
                )
                existing != null -> MedicationForm(existing, nav)
                else -> Text(stringResource(R.string.loading))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicationForm(initial: Medication, nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val medications by vm.medications.collectAsStateWithLifecycle()
    val types by vm.types.collectAsStateWithLifecycle()
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val admins by vm.administrations.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val relationships by vm.relationships.collectAsStateWithLifecycle()
    val now = rememberNow()

    var name by rememberSaveable { mutableStateOf(initial.name) }
    var typeId by rememberSaveable { mutableStateOf(initial.typeId) }
    var unit by rememberSaveable { mutableStateOf(initial.unit) }
    val quickPicks = remember { mutableStateListOf<String>().apply { addAll(initial.quickPicks) } }
    var newPick by rememberSaveable { mutableStateOf("") }
    val doseAmounts = remember { mutableStateMapOf<String, String>().apply { initial.defaultDoses.forEach { (k, v) -> put(k, v.amount) } } }
    val doseUnits = remember { mutableStateMapOf<String, String>().apply { initial.defaultDoses.forEach { (k, v) -> put(k, v.unit) } } }
    var interval by rememberSaveable { mutableStateOf(initial.intervalHours?.let { fmtNumber(it) } ?: "") }
    var capCount by rememberSaveable { mutableStateOf(initial.capCount?.toString() ?: "") }
    var capHours by rememberSaveable { mutableStateOf(initial.capHours?.let { fmtNumber(it) } ?: "") }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var archived by rememberSaveable { mutableStateOf(initial.archived) }
    var icon by rememberSaveable(stateSaver = com.yuval.medtracker.ui.MedIconSaver) { mutableStateOf(initial.icon) }
    val givenTo = remember { mutableStateListOf<String>().apply { addAll(initial.recipientIds) } }
    var errors by remember { mutableStateOf(mapOf<String, Int>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var addingType by remember { mutableStateOf(false) }
    var rulesOpen by rememberSaveable { mutableStateOf(false) }

    val type = types.firstOrNull { it.id == typeId }
    val historyCount = if (initial.id.isEmpty()) 0 else admins.count { !it.deleted && it.medicationId == initial.id }
    val noType = stringResource(R.string.editmed_type_none)

    // Per-recipient status: last administration and next time with no set-rule violations.
    // Only recipients who have been given it; the "no set rules would be violated" line only when it has a rule.
    val givenToBefore = recipients.filter { r -> !r.archived && admins.any { !it.deleted && it.recipientId == r.id && it.medicationId == initial.id } }
    val hasRules = initial.intervalHours != null || initial.capCount != null || vm.relatedTo(initial.id, relationships).isNotEmpty()
    if (initial.id.isNotEmpty() && givenToBefore.isNotEmpty()) {
        SectionTitle(stringResource(R.string.editmed_status_title))
        GreyBox {
            givenToBefore.sortedBy { it.name.lowercase() }.forEach { r ->
                val list = vm.adminsFor(r.id, admins)
                val last = list.filter { it.medicationId == initial.id && it.givenAt <= now }.maxByOrNull { it.givenAt }
                val next = RuleEngine.nextClearTime(initial, vm.relatedTo(initial.id, relationships), list, now)
                Row(verticalAlignment = Alignment.Top) {
                    RecipientAvatar(r, size = 28)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(r.name, fontWeight = FontWeight.Medium)
                        Text(
                            if (last == null) stringResource(R.string.editmed_status_never)
                            else stringResource(
                                R.string.editmed_status_last,
                                context.fmtTime(last.givenAt),
                                members.firstOrNull { it.uid == last.recordedByUid }?.name ?: last.recordedByName,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (next != null) StatusLine(stringResource(R.string.status_next_clear, context.fmtTime(next)), violated = true)
                        else if (hasRules) StatusLine(stringResource(R.string.status_clear_now), violated = false)
                    }
                }
            }
        }
    }

    OutlinedTextField(
        value = name, onValueChange = { name = it; errors = errors - "name" },
        label = { Text(stringResource(R.string.editmed_name)) },
        isError = "name" in errors,
        supportingText = { errors["name"]?.let { Text(stringResource(it)) } },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    DropdownField(
        label = stringResource(R.string.editmed_type),
        selectedText = type?.name ?: noType,
        options = types.map { it.id as String? } + listOf(null, NEW_TYPE),
        optionText = { tid ->
            if (tid == NEW_TYPE) stringResource(R.string.newmed_new_type)
            else types.firstOrNull { it.id == tid }?.name ?: noType
        },
        onSelect = { if (it == NEW_TYPE) addingType = true else typeId = it },
        modifier = Modifier.fillMaxWidth(),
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
    SuggestField(
        label = stringResource(R.string.editmed_unit),
        value = unit, suggestions = vm.unitOptions.collectAsStateWithLifecycle().value, onValueChange = { unit = it },
        modifier = Modifier.fillMaxWidth(),
    )

    com.yuval.medtracker.ui.MedIconPicker(name, unit, icon) { icon = it }

    // Who it is usually given to: decides where Record lists it without "Show all".
    SectionTitle(stringResource(R.string.editmed_given_title))
    Text(stringResource(R.string.editmed_given_hint), style = MaterialTheme.typography.bodySmall)
    val activeRecipients = recipients.filter { !it.archived || it.id in givenTo }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        activeRecipients.forEach { r ->
            androidx.compose.material3.FilterChip(
                selected = r.id in givenTo,
                onClick = { if (r.id in givenTo) givenTo.remove(r.id) else givenTo.add(r.id) },
                label = { Text(r.name) },
                leadingIcon = { RecipientAvatar(r, 22) },
            )
        }
    }
    Text(
        if (givenTo.isEmpty()) stringResource(R.string.editmed_given_everyone)
        else stringResource(R.string.editmed_given_only, vm.recipientNames(givenTo)),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
    )

    SectionTitle(stringResource(R.string.editmed_quick_picks))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        quickPicks.forEach { q ->
            InputChip(
                selected = false,
                onClick = { quickPicks.remove(q) },
                label = { Text("$q $unit".trim()) },
                trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.action_remove), Modifier.size(16.dp)) },
            )
        }
    }
    if (quickPicks.size < 4) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newPick, onValueChange = { newPick = it },
                label = { Text(stringResource(R.string.editmed_quick_pick_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = {
                val p = newPick.trim()
                if (p.isNotEmpty() && p !in quickPicks && quickPicks.size < 4) quickPicks.add(p)
                newPick = ""
            }) { Text(stringResource(R.string.action_add)) }
        }
    }

    SectionTitle(stringResource(R.string.editmed_defaults_title))
    Text(stringResource(R.string.editmed_defaults_hint), style = MaterialTheme.typography.bodySmall)
    DefaultDosePicker(recipients, doseAmounts, doseUnits, unit, vm.unitOptions.collectAsStateWithLifecycle().value)

    // Rules: folded by default, with a summary of what is set.
    val relCount = if (initial.id.isEmpty()) 0 else vm.relatedTo(initial.id, relationships).size
    val summaryParts = buildList {
        if (interval.isNotBlank()) add(stringResource(R.string.rules_summary_interval, interval.trim()))
        if (capCount.isNotBlank() && capHours.isNotBlank()) add(stringResource(R.string.rules_summary_cap, capCount.trim(), capHours.trim()))
        if (relCount > 0) add(pluralStringResource(R.plurals.rules_summary_rel, relCount, relCount))
    }
    val ruleCount = (if (interval.isNotBlank()) 1 else 0) + (if (capCount.isNotBlank() && capHours.isNotBlank()) 1 else 0) + relCount
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Row(
            Modifier.clickable { rulesOpen = !rulesOpen }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.editmed_rules_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    if (ruleCount == 0) stringResource(R.string.rules_summary_none)
                    else stringResource(R.string.rules_summary, pluralStringResource(R.plurals.meds_rules_set, ruleCount, ruleCount), summaryParts.joinToString(" · ")),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(
                if (rulesOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                stringResource(if (rulesOpen) R.string.action_fold else R.string.action_unfold),
            )
        }
    }
    if (rulesOpen) {
        Text(stringResource(R.string.editmed_rules_each), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.editmed_rules_apply_note), style = MaterialTheme.typography.bodySmall)

        Text(stringResource(R.string.editmed_interval), style = MaterialTheme.typography.bodyMedium)
        NumberField(interval, { interval = it; errors = errors - "interval" }, stringResource(R.string.editmed_hours), errors["interval"])

        // Relationships need a saved medication, so a new one doesn't show them.
        if (initial.id.isNotEmpty()) RelationshipsSection(initial, typeId)

        Text(stringResource(R.string.editmed_cap), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                NumberField(capCount, { capCount = it; errors = errors - "cap" }, stringResource(R.string.editmed_cap_count), null, decimal = false)
            }
            Column(Modifier.weight(1f)) {
                NumberField(capHours, { capHours = it; errors = errors - "cap" }, stringResource(R.string.editmed_cap_hours), null)
            }
        }
        Text(stringResource(R.string.editmed_cap_example), style = MaterialTheme.typography.bodySmall)
        errors["cap"]?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }

    OutlinedTextField(
        value = notes, onValueChange = { notes = it },
        label = { Text(stringResource(R.string.editmed_notes)) },
        supportingText = { Text(stringResource(R.string.editmed_notes_hint)) },
        modifier = Modifier.fillMaxWidth(),
    )

    Spacer(Modifier.height(8.dp))
    Button(
        onClick = {
            val e = mutableMapOf<String, Int>()
            val n = name.trim()
            if (n.isEmpty()) e["name"] = R.string.error_name_required
            else if (medications.any { it.id != initial.id && it.name.trim().equals(n, ignoreCase = true) }) e["name"] = R.string.error_name_taken
            val iv = if (interval.isBlank()) null else parseNumber(interval)
            if (interval.isNotBlank() && (iv == null || iv <= 0)) e["interval"] = R.string.error_number
            val cc = if (capCount.isBlank()) null else capCount.trim().toIntOrNull()
            val ch = if (capHours.isBlank()) null else parseNumber(capHours)
            if ((capCount.isBlank()) != (capHours.isBlank())) e["cap"] = R.string.editmed_cap_incomplete
            else if (capCount.isNotBlank() && (cc == null || cc <= 0 || ch == null || ch <= 0)) e["cap"] = R.string.error_number
            errors = e
            if ("interval" in e || "cap" in e) rulesOpen = true
            if (e.isEmpty()) {
                // Keep a recipient's row if either the amount or the unit was set (a unit alone still prefills).
                val rids = (doseAmounts.filterValues { it.isNotBlank() }.keys + doseUnits.filterValues { it.isNotBlank() }.keys)
                val doses = rids.associateWith { rid ->
                    DefaultDose(doseAmounts[rid]?.trim().orEmpty(), doseUnits[rid]?.trim()?.ifBlank { null } ?: unit.trim())
                }
                // New units typed here are remembered in the household's unit list.
                (listOf(unit.trim()) + doses.values.map { it.unit }).distinct().forEach { vm.addUnit(it) }
                vm.saveMedication(
                    initial.copy(
                        name = n, typeId = typeId, unit = unit.trim(), quickPicks = quickPicks.toList(), notes = notes.trim(),
                        intervalHours = iv, capCount = cc, capHours = ch, archived = archived,
                        rulesSetUp = true, defaultDoses = doses, icon = icon,
                        recipientIds = givenTo.filter { id -> recipients.any { it.id == id } },
                    ),
                )
                nav.popBackStack()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.action_save)) }

    // Schedules that use this medication.
    if (initial.id.isNotEmpty()) {
        val schedules by vm.schedules.collectAsStateWithLifecycle()
        val mine = schedules.filter { it.medicationId == initial.id }
        SectionTitle(stringResource(R.string.editmed_schedules_title))
        if (mine.isEmpty()) Text(stringResource(R.string.editmed_schedules_none), style = MaterialTheme.typography.bodySmall)
        mine.forEach { sch ->
            val status = vm.effectiveStatus(sch, now)
            TextButton(onClick = { nav.navigate(Routes.schedule(sch.id)) }) {
                Text(
                    stringResource(R.string.schedules_row, vm.recipient(sch.recipientId)?.name ?: "", scheduleStatusLabel(status)),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        TextButton(onClick = { nav.navigate(Routes.scheduleEdit(medicationId = initial.id)) }) { Text(stringResource(R.string.editmed_add_schedule)) }
    }

    if (initial.id.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        // Saved straight away (it sits below Save).
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.editmed_archived))
                Text(stringResource(R.string.editmed_archived_hint), style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = archived, onCheckedChange = {
                archived = it
                vm.saveMedication(initial.copy(archived = it))
            })
        }
        TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.editmed_delete)) }
    }
    Spacer(Modifier.height(24.dp))

    // A medication in an active or paused schedule can't be deleted: name each recipient.
    val blocking = if (confirmDelete) vm.activeOrPausedSchedules(now) { it.medicationId == initial.id } else emptyList()
    if (confirmDelete && blocking.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.editmed_delete_blocked_title, initial.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.editmed_delete_blocked_body))
                    blocking.mapNotNull { vm.recipient(it.recipientId)?.name }.distinct().sorted().forEach { Text("• $it") }
                }
            },
            confirmButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_ok)) } },
        )
    } else if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.editmed_delete_confirm_title, initial.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (historyCount > 0) {
                        Text(pluralStringResource(R.plurals.editmed_delete_with_history, historyCount, historyCount))
                        Text(stringResource(R.string.delete_archive_instead))
                    }
                    Text(stringResource(R.string.delete_cannot_undo))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteMedication(initial.id)
                    nav.popBackStack()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
internal fun scheduleStatusLabel(status: ScheduleStatus): String = stringResource(
    when (status) {
        ScheduleStatus.ACTIVE -> R.string.schedule_status_active
        ScheduleStatus.PAUSED -> R.string.schedule_status_paused
        ScheduleStatus.ENDED -> R.string.schedule_status_ended
    },
)

/**
 * Default dose per recipient, one recipient at a time: a recipient dropdown (those with a default
 * first) and that recipient's amount and unit. Every recipient can still have their own default.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun DefaultDosePicker(
    recipients: List<com.yuval.medtracker.data.Recipient>,
    doseAmounts: MutableMap<String, String>,
    doseUnits: MutableMap<String, String>,
    unit: String,
    unitOptions: List<String>,
) {
    fun has(id: String) = !doseAmounts[id].isNullOrBlank() || !doseUnits[id].isNullOrBlank()
    val withDefault = recipients.filter { has(it.id) }.sortedBy { it.name.lowercase() }
    val without = recipients.filter { !it.archived && !has(it.id) }.sortedBy { it.name.lowercase() }
    val all = withDefault + without
    if (all.isEmpty()) return
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val r = all.firstOrNull { it.id == chosen } ?: all.first()
    val noDefault = stringResource(R.string.editmed_dose_none)
    @Composable
    fun doseText(id: String): String = if (!has(id)) noDefault
    else listOf(doseAmounts[id]?.trim().orEmpty(), doseUnits[id]?.trim()?.ifBlank { null } ?: unit.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    var expanded by remember { mutableStateOf(false) }
    androidx.compose.material3.ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = stringResource(R.string.editmed_dose_for, r.name, doseText(r.id)),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.editmed_dose_recipient)) },
            leadingIcon = { RecipientAvatar(r, size = 24) },
            trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(androidx.compose.material3.ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            all.forEachIndexed { i, o ->
                if (i == withDefault.size && i > 0) HorizontalDivider()
                androidx.compose.material3.DropdownMenuItem(
                    leadingIcon = { RecipientAvatar(o, size = 24) },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(o.name, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            Text(doseText(o.id), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { chosen = o.id; expanded = false },
                )
            }
        }
    }
    DefaultDoseRows(listOf(r), doseAmounts, doseUnits, unit, unitOptions, showName = false)
}

/** One row per recipient: default amount and unit for this medication (your setting). */
@Composable
internal fun DefaultDoseRows(
    recipients: List<com.yuval.medtracker.data.Recipient>,
    doseAmounts: MutableMap<String, String>,
    doseUnits: MutableMap<String, String>,
    unit: String,
    unitOptions: List<String>,
    showName: Boolean = true,
) {
    val sameAsDefault = stringResource(R.string.editmed_dose_unit_default, unit)
    recipients
        .filter { !it.archived || !doseAmounts[it.id].isNullOrBlank() || !doseUnits[it.id].isNullOrBlank() }
        .sortedBy { it.name.lowercase() }
        .forEach { r ->
            Column(Modifier.padding(vertical = 4.dp)) {
                if (showName) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RecipientAvatar(r, size = 28)
                        Spacer(Modifier.width(8.dp))
                        Text(r.name, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = doseAmounts[r.id] ?: "",
                        onValueChange = { doseAmounts[r.id] = it },
                        label = { Text(stringResource(R.string.record_amount)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    // "" means: use the medication's default unit.
                    val current = doseUnits[r.id]?.trim().orEmpty()
                    val options = (listOf("") + unitOptions + listOfNotNull(current.takeIf { it.isNotEmpty() }))
                        .distinctBy { it.lowercase() }
                    DropdownField(
                        label = stringResource(R.string.record_unit),
                        selectedText = current.ifEmpty { sameAsDefault },
                        options = options,
                        optionText = { it.ifEmpty { sameAsDefault } },
                        onSelect = { doseUnits[r.id] = it },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, error: Int?, decimal: Boolean = true) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = { error?.let { Text(stringResource(it)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}
