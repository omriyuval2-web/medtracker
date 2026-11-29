package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.ui.MedIconLead

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.IconButton
import com.yuval.medtracker.ui.LocalAppMessages
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.MedType
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.Badge
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.fmtNumber
import com.yuval.medtracker.ui.parseNumber

/** Number of set rules that apply to a medication: own interval, window cap, and each of its relationships. */
fun ruleCount(m: Medication, relationships: Int): Int =
    listOf(m.hasIntervalRule, m.hasCapRule).count { it } + relationships

@Composable
fun MedicationsScreen(nav: NavController) {
    val vm = LocalAppViewModel.current
    val medications by vm.medications.collectAsStateWithLifecycle()
    val types by vm.types.collectAsStateWithLifecycle()
    val relationships by vm.relationships.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var editingType by remember { mutableStateOf<MedType?>(null) }
    var addingUnit by remember { mutableStateOf(false) }

    AppScreen(
        title = stringResource(R.string.meds_title),
        nav = nav,
        currentTab = Routes.MEDICATIONS,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = {
                when (tab) {
                    0 -> nav.navigate(Routes.medication(null))
                    1 -> editingType = MedType("", "", false, (types.maxOfOrNull { it.order } ?: -1) + 1)
                    else -> addingUnit = true
                }
            }) {
                Text(stringResource(when (tab) { 0 -> R.string.meds_add; 1 -> R.string.types_add; else -> R.string.units_add }))
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.meds_tab_meds)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.meds_tab_types)) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(stringResource(R.string.meds_tab_units)) })
            }
            if (tab == 0) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(stringResource(R.string.meds_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                val q = query.trim().lowercase()
                val shown = medications.filter { q.isEmpty() || it.name.lowercase().contains(q) }
                val noType = stringResource(R.string.editmed_type_none)
                val groups = types.map { t -> t to shown.filter { it.typeId == t.id } } +
                    listOf(null to shown.filter { m -> types.none { it.id == m.typeId } })
                LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (medications.isEmpty()) {
                        item { Text(stringResource(R.string.meds_empty), modifier = Modifier.padding(16.dp)) }
                    } else if (shown.isEmpty()) {
                        item { Text(stringResource(R.string.meds_no_match), modifier = Modifier.padding(16.dp)) }
                    }
                    groups.filter { it.second.isNotEmpty() }.forEach { (type, meds) ->
                        item(key = "h" + (type?.id ?: "none")) {
                            SectionTitle(type?.name ?: noType, Modifier.padding(horizontal = 16.dp))
                        }
                        items(meds, key = { it.id }) { m ->
                            MedicationRow(m, vm.relatedTo(m.id, relationships).size) { nav.navigate(Routes.medication(m.id)) }
                            HorizontalDivider()
                        }
                    }
                }
            } else if (tab == 1) {
                TypesList(types) { editingType = it }
            } else {
                UnitsList()
            }
        }
    }

    if (addingUnit) AddUnitDialog(onDismiss = { addingUnit = false })

    editingType?.let { t ->
        TypeDialog(
            type = t,
            inUse = t.id.isNotEmpty() && medications.any { it.typeId == t.id },
            onDismiss = { editingType = null },
            onSave = { vm.saveType(it); editingType = null },
            onDelete = { vm.deleteType(t.id); editingType = null },
        )
    }
}

@Composable
private fun MedicationRow(m: Medication, relationships: Int, onClick: () -> Unit) {
    val n = ruleCount(m, relationships)
    val rules = if (n == 0) stringResource(R.string.meds_rules_none) else pluralStringResource(R.plurals.meds_rules_set, n, n)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MedIconLead(m, 26.dp)
        Column(Modifier.weight(1f)) {
            Text(m.name, style = MaterialTheme.typography.bodyLarge)
            val vm = com.yuval.medtracker.ui.LocalAppViewModel.current
            Text(
                if (m.recipientIds.isEmpty()) stringResource(R.string.meds_row_subtitle, m.unit, rules)
                else stringResource(R.string.meds_row_subtitle_for, stringResource(R.string.med_for, vm.recipientNames(m.recipientIds)), m.unit, rules),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!m.rulesSetUp) { Spacer(Modifier.width(8.dp)); Badge(stringResource(R.string.badge_rules_not_set_up), amber = false) }
        if (m.archived) { Spacer(Modifier.width(8.dp)); Badge(stringResource(R.string.badge_archived)) }
    }
}

@Composable
private fun TypesList(types: List<MedType>, onEdit: (MedType) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        if (types.isEmpty()) item { Text(stringResource(R.string.types_empty), modifier = Modifier.padding(16.dp)) }
        items(types, key = { it.id }) { t ->
            Column(Modifier.fillMaxWidth().clickable { onEdit(t) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(t.name, style = MaterialTheme.typography.bodyLarge)
                if (t.offerTemperature) {
                    Text(stringResource(R.string.type_temp_on), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun UnitsList() {
    val vm = LocalAppViewModel.current
    val messages = LocalAppMessages.current
    val context = LocalContext.current
    val units by vm.unitOptions.collectAsStateWithLifecycle()
    // Collected so the "Used by" counts update live.
    val medications by vm.medications.collectAsStateWithLifecycle()
    var blocked by remember { mutableStateOf<Pair<String, List<Medication>>?>(null) }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Text(
                stringResource(R.string.units_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        if (units.isEmpty()) item { Text(stringResource(R.string.units_empty), modifier = Modifier.padding(16.dp)) }
        items(units, key = { it }) { unit ->
            val usedBy = medications.count { m ->
                m.unit.trim().equals(unit, ignoreCase = true) || m.defaultDoses.values.any { it.unit.trim().equals(unit, ignoreCase = true) }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(unit, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (usedBy == 0) stringResource(R.string.unit_not_used)
                        else pluralStringResource(R.plurals.unit_used_by, usedBy, usedBy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = {
                    val blocking = vm.removeUnit(unit)
                    if (blocking.isEmpty()) messages.show(context.getString(R.string.unit_removed, unit))
                    else blocked = unit to blocking
                }) { Icon(Icons.Filled.Close, stringResource(R.string.unit_remove_cd, unit)) }
            }
            HorizontalDivider()
        }
    }

    blocked?.let { (unit, meds) ->
        AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text(stringResource(R.string.unit_in_use_title, unit)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.unit_in_use_body))
                    meds.sortedBy { it.name.lowercase() }.forEach { m ->
                        Text(
                            "• " + if (m.archived) stringResource(R.string.household_archived_suffix, m.name) else m.name,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { blocked = null }) { Text(stringResource(R.string.action_ok)) } },
        )
    }
}

@Composable
private fun AddUnitDialog(onDismiss: () -> Unit) {
    val vm = LocalAppViewModel.current
    var unit by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.unit_dialog_title)) },
        text = {
            OutlinedTextField(
                value = unit, onValueChange = { unit = it; error = false },
                label = { Text(stringResource(R.string.unit_name)) },
                isError = error,
                supportingText = { if (error) Text(stringResource(R.string.unit_exists)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = unit.isNotBlank(), onClick = {
                if (vm.addUnit(unit)) onDismiss() else error = true
            }) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
internal fun TypeDialog(type: MedType, inUse: Boolean, onDismiss: () -> Unit, onSave: (MedType) -> Unit, onDelete: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(type.name) }
    var offerTemp by rememberSaveable { mutableStateOf(type.offerTemperature) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (type.id.isEmpty()) R.string.type_dialog_new else R.string.type_dialog_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; nameError = false },
                    label = { Text(stringResource(R.string.type_name)) },
                    isError = nameError,
                    supportingText = { if (nameError) Text(stringResource(R.string.error_name_required)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.type_offer_temperature))
                        Text(stringResource(R.string.type_offer_temperature_hint), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = offerTemp, onCheckedChange = { offerTemp = it })
                }
                if (type.id.isNotEmpty()) {
                    if (inUse) {
                        Text(stringResource(R.string.type_delete_in_use), style = MaterialTheme.typography.bodySmall)
                    } else {
                        TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                nameError = name.isBlank()
                if (!nameError) {
                    onSave(type.copy(name = name.trim(), offerTemperature = offerTemp))
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
