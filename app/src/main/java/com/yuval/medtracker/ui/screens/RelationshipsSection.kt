package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.ui.MedIconLead

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.RelatedMed
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.fmtNumber
import com.yuval.medtracker.ui.parseNumber

/**
 * The medication page's relationship rules: each one is with one other medication and has its
 * own hours. A relationship is shared, so adding, changing or removing it here also shows on the
 * other medication's page. Changes are saved straight away (not with the page's Save button).
 * [typeId] is the type chosen on the page, so medications of that type are suggested first.
 */
@Composable
internal fun RelationshipsSection(med: Medication, typeId: String?) {
    val vm = LocalAppViewModel.current
    val relationships by vm.relationships.collectAsStateWithLifecycle()
    val medications by vm.medications.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<RelatedMed?>(null) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<RelatedMed?>(null) }

    Text(stringResource(R.string.rel_title), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.rel_hint), style = MaterialTheme.typography.bodySmall)
    if (med.id.isEmpty()) {
        Text(stringResource(R.string.rel_save_first), style = MaterialTheme.typography.bodySmall)
        return
    }
    val related = vm.relatedTo(med.id, relationships)
    if (related.isNotEmpty()) {
        GreyBox {
            related.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clickable { editing = r },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MedIconLead(medications.firstOrNull { it.id == r.medicationId })
                    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                        Text(r.name, fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.rel_row_hours, fmtNumber(r.hours)), style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { removing = r }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_remove))
                    }
                }
            }
        }
    } else {
        Text(stringResource(R.string.rel_none), style = MaterialTheme.typography.bodySmall)
    }
    val relatedIds = related.map { it.medicationId }.toSet()
    val candidates = medications.filter { it.id != med.id && !it.archived && it.id !in relatedIds }
    if (candidates.isNotEmpty()) {
        OutlinedButton(onClick = { adding = true }) { Text(stringResource(R.string.rel_add)) }
    }

    if (adding || editing != null) {
        RelationshipDialog(
            existing = editing,
            candidates = candidates,
            typeId = typeId,
            onDismiss = { adding = false; editing = null },
            onSave = { otherId, hours ->
                vm.saveRelationship(med.id, otherId, hours)
                adding = false; editing = null
            },
        )
    }
    removing?.let { r ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text(stringResource(R.string.rel_remove_confirm, med.name, r.name)) },
            confirmButton = {
                TextButton(onClick = { vm.deleteRelationship(r.relationshipId); removing = null }) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** Add (choose the other medication, same type first) or edit (hours only) a relationship. */
@Composable
private fun RelationshipDialog(
    existing: RelatedMed?,
    candidates: List<Medication>,
    typeId: String?,
    onDismiss: () -> Unit,
    onSave: (otherId: String, hours: Double) -> Unit,
) {
    val vm = LocalAppViewModel.current
    var otherId by rememberSaveable { mutableStateOf(existing?.medicationId) }
    var hours by rememberSaveable { mutableStateOf(existing?.hours?.let { fmtNumber(it) } ?: "") }
    var hoursError by remember { mutableStateOf(false) }
    val sameType = if (typeId == null) emptyList() else candidates.filter { it.typeId == typeId }
    val others = candidates - sameType.toSet()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.rel_dialog_add else R.string.rel_dialog_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing != null) {
                    Text(stringResource(R.string.rel_with_fixed, existing.name), fontWeight = FontWeight.Medium)
                } else {
                    Text(stringResource(R.string.rel_with), style = MaterialTheme.typography.labelLarge)
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        if (sameType.isNotEmpty()) {
                            item { GroupLabel(stringResource(R.string.rel_same_type, vm.type(typeId)?.name ?: "")) }
                            items(sameType, key = { it.id }) { m -> PickRow(m, otherId == m.id) { otherId = m.id } }
                        }
                        if (others.isNotEmpty()) {
                            if (sameType.isNotEmpty()) item { GroupLabel(stringResource(R.string.rel_other_meds)) }
                            items(others, key = { it.id }) { m -> PickRow(m, otherId == m.id) { otherId = m.id } }
                        }
                    }
                }
                OutlinedTextField(
                    value = hours,
                    onValueChange = { hours = it; hoursError = false },
                    label = { Text(stringResource(R.string.rel_hours)) },
                    isError = hoursError,
                    supportingText = { if (hoursError) Text(stringResource(R.string.error_number)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = otherId != null,
                onClick = {
                    val h = parseNumber(hours)
                    if (h == null || h <= 0) { hoursError = true; return@TextButton }
                    onSave(otherId ?: return@TextButton, h)
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun GroupLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
}

@Composable
private fun PickRow(m: Medication, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        MedIconLead(m)
        Text(m.name)
    }
}
