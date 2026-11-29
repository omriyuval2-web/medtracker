package com.yuval.medtracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.ui.DoseLead
import com.yuval.medtracker.ui.MedIconLead
import com.yuval.medtracker.ui.SectionTitle

private fun pm(name: String, unit: String, icon: MedIcon?) =
    Medication(name, name, null, unit, emptyList(), "", null, null, null, false, true, emptyMap(), icon)

private val kepra = pm("Kepra", "pill", MedIcon(IconShape.OVAL, IconSize.LARGE, "orange"))
private val pheno = pm("Phenobarbital", "pill", MedIcon(IconShape.ROUND, IconSize.SMALL, "white"))
private val dena = pm("Denamarin (liver)", "pill", MedIcon(IconShape.OVAL, IconSize.LARGE, "brown"))
private val urso = pm("Ursolit (gallbladder)", "pill", MedIcon(IconShape.ROUND, IconSize.LARGE, "white"))
private val syrup = pm("Paracetamol syrup", "ml", MedIcon(IconShape.BOTTLE, IconSize.MEDIUM, "pink"))
private val eye = pm("Eye drops", "drops", MedIcon(IconShape.DROP, IconSize.LARGE, "blue"))
private val vitd = pm("Vitamin D", "drops", MedIcon(IconShape.DROP, IconSize.LARGE, "blue"))

@Composable
private fun Line(med: Medication, amount: String, unit: String, status: String? = null, record: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        DoseLead(med, amount, unit)
        Column(Modifier.weight(1f)) {
            Text("${med.name} · $amount $unit", style = MaterialTheme.typography.bodyLarge)
            if (status != null) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (record) OutlinedButton({}) { Text("Record") }
    }
}

@Composable
private fun Part(title: String) {
    Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
}

/** Debug only: the dose drawn in front of the name instead of the medication icon. */
@Composable
fun DoseLeadPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Kaizy", style = MaterialTheme.typography.headlineMedium)
        SectionTitle("Today")
        Part("Morning · 06:00–11:00")
        Line(kepra, "1", "pill", "Recorded 08:08 by Omri Yuval", record = false)
        Line(pheno, "1", "pill", "Recorded 08:08 by Omri Yuval", record = false)
        HorizontalDivider()
        Part("Once a day · until 22:00")
        Line(dena, "1", "pill")
        Line(urso, "1.5", "pill")
        HorizontalDivider()
        Part("Midday · 11:00–16:00")
        Line(kepra, "½", "pill")
        HorizontalDivider()
        Part("More doses, for comparison")
        Line(kepra, "2", "pill", record = false)
        Line(kepra, "2½", "pill", record = false)
        Line(pheno, "3", "pill", record = false)
        Line(pheno, "4", "pill", record = false)
        Line(eye, "2", "drops", record = false)
        Line(vitd, "5", "drops", record = false)
        Line(syrup, "5", "ml", "ml: no count, so the medication's own icon", record = false)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Lists with no dose keep the medication icon:", fontWeight = FontWeight.Bold)
        listOf(kepra, pheno, dena, urso).forEach { m ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                MedIconLead(m, 26.dp); Text(m.name, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}
