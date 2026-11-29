package com.yuval.medtracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.MedIconLead
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.StatusLine

/* Debug only: mock-ups of "medications assigned to recipients", for choosing a design. */

private val yuval = Recipient("y", "Yuval", RecipientKind.PERSON, 0, "", false, null, null, null)
private val noa = Recipient("n", "Noa", RecipientKind.PERSON, 1, "", false, null, null, null)
private val kaizy = Recipient("k", "Kaizy", RecipientKind.PET, 2, "", false, null, null, null, emoji = "🐶")
private val people = listOf(yuval, noa, kaizy)

private data class M(val med: Medication, val type: String, val forIds: List<String>)

private fun m(name: String, unit: String, type: String, forIds: List<String>, icon: MedIcon?) =
    M(Medication(name, name, null, unit, emptyList(), "", null, null, null, false, true, emptyMap(), icon), type, forIds)

private val meds = listOf(
    m("Paracetamol", "ml", "Pain relief", emptyList(), MedIcon(IconShape.BOTTLE, IconSize.MEDIUM, "pink")),
    m("Ibuprofen", "tablet", "Pain relief", listOf("y", "n"), MedIcon(IconShape.ROUND, IconSize.MEDIUM, "orange")),
    m("Kepra", "tablet", "Epilepsy", listOf("k"), MedIcon(IconShape.OVAL, IconSize.LARGE, "white")),
    m("Phenobarbital", "tablet", "Epilepsy", listOf("k"), MedIcon(IconShape.ROUND, IconSize.SMALL, "yellow")),
    m("Eye drops", "drops", "Eyes", listOf("n"), MedIcon(IconShape.DROP, IconSize.LARGE, "blue")),
    m("Vitamin D", "drops", "Vitamins", emptyList(), MedIcon(IconShape.DROP, IconSize.LARGE, "blue")),
)

private fun forText(ids: List<String>) = "For " + ids.mapNotNull { id -> people.firstOrNull { it.id == id }?.name }.joinToString(", ")

/** The Record screen's medication list, recording for Yuval. */
@Composable
fun AssignPickerPreview(startExpanded: Boolean) {
    var showAll by remember { mutableStateOf(startExpanded) }
    val me = yuval.id
    fun usual(x: M) = x.forIds.isEmpty() || me in x.forIds
    val recent = listOf(meds[0])
    val rest = meds - recent.toSet()
    val shown = rest.filter { showAll || usual(it) }
    val hiddenCount = meds.count { !usual(it) }
    Surface(tonalElevation = 1.dp, shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text("Choose medication", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Text("For Yuval", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            SectionTitle("Recent", Modifier.padding(horizontal = 16.dp))
            recent.forEach { MockRow(it, usual(it)) }
            shown.groupBy { it.type }.forEach { (type, list) ->
                SectionTitle(type, Modifier.padding(horizontal = 16.dp))
                list.forEach { MockRow(it, usual(it)) }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp))
            TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Text(if (showAll) "Show only Yuval's medications" else "Show all medications ($hiddenCount more)")
            }
            TextButton(onClick = {}, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) { Text("+ New medication") }
        }
    }
}

@Composable
private fun MockRow(x: M, usual: Boolean) {
    Column(
        Modifier.fillMaxWidth().clickable {}.padding(horizontal = 16.dp, vertical = 10.dp).alpha(if (usual) 1f else 0.5f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MedIconLead(x.med)
            Text(x.med.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(x.med.unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!usual) Text(forText(x.forIds), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (x.med.name == "Ibuprofen") StatusLine("Next time with no set-rule violations: 15:40", violated = true)
    }
}

/** The new "Given to" section on the medication page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssignPagePreview() {
    var picked by remember { mutableStateOf(setOf("k")) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Kepra", style = MaterialTheme.typography.headlineSmall)
        Text("… name, type, unit, appearance …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle("Given to")
        Text("Record shows this medication only for the people chosen here. Choose no one to show it for everyone.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            people.forEach { r ->
                FilterChip(
                    selected = r.id in picked,
                    onClick = { picked = if (r.id in picked) picked - r.id else picked + r.id },
                    label = { Text(r.name) },
                    leadingIcon = { RecipientAvatar(r, 22) },
                )
            }
        }
        Text(
            if (picked.isEmpty()) "Shown for everyone" else "Shown only for " + people.filter { it.id in picked }.joinToString(", ") { it.name },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
        SectionTitle("Quick picks")
        Text("…", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.padding(12.dp))
        Text("In the Medications tab list:", fontWeight = FontWeight.Bold)
        meds.forEach { x ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                MedIconLead(x.med)
                Column(Modifier.weight(1f)) {
                    Text(x.med.name, fontWeight = FontWeight.Medium)
                    Text(
                        (if (x.forIds.isEmpty()) "" else forText(x.forIds) + " · ") + "2 rules",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** "+ New medication" while recording for Yuval, after typing "pheno". */
@Composable
fun AssignNewMedPreview() {
    var alsoShow by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("New medication") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField("pheno", {}, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                GreyBox {
                    Text("Already in your list:", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MedIconLead(meds[3].med)
                        Column(Modifier.weight(1f)) {
                            Text("Phenobarbital", fontWeight = FontWeight.Medium)
                            Text("For Kaizy · tablet", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { alsoShow = !alsoShow }) {
                        Checkbox(alsoShow, { alsoShow = it })
                        Text("Also show it for Yuval from now on", style = MaterialTheme.typography.bodyMedium)
                    }
                    OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Use Phenobarbital") }
                }
                Text("Or keep typing to add a new one.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField("Epilepsy", {}, label = { Text("Type") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField("tablet", {}, label = { Text("Unit") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton({}) { Text("Save new") } },
        dismissButton = { TextButton({}) { Text("Cancel") } },
    )
}
