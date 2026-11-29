package com.yuval.medtracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.ICON_COLORS
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.ui.DoseIcons
import com.yuval.medtracker.ui.MedIconView
import com.yuval.medtracker.ui.MedName

private fun med(name: String, unit: String, icon: MedIcon?) =
    Medication(name, name, null, unit, emptyList(), "", null, null, null, false, true, emptyMap(), icon)

/** Debug only: a gallery of the medication icon designs, for choosing a design. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconPreview() {
    val kepra = med("Kepra", "tablet", MedIcon(IconShape.OVAL, IconSize.LARGE, "white"))
    val feno = med("Fenobarbitol", "tablet", MedIcon(IconShape.ROUND, IconSize.SMALL, "yellow"))
    val amox = med("Amoxicillin", "capsule", MedIcon(IconShape.CAPSULE, IconSize.MEDIUM, "blue", "white"))
    val syrup = med("Paracetamol syrup", "ml", MedIcon(IconShape.BOTTLE, IconSize.MEDIUM, "pink"))
    val eye = med("Eye drops", "drops", MedIcon(IconShape.DROP, IconSize.MEDIUM, "blue"))
    val plain = med("Vitamin D", "drops", null)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("1. Shapes × sizes (small / medium / large)", fontWeight = FontWeight.Bold)
        IconShape.entries.forEach { shape ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(shape.key, Modifier.width(80.dp))
                IconSize.entries.forEach { size ->
                    MedIconView(MedIcon(shape, size, if (shape == IconShape.BOTTLE) "pink" else "white", if (shape == IconShape.CAPSULE) "blue" else null), 32.dp)
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
        Text("2. Colours", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ICON_COLORS.forEach { c -> MedIconView(MedIcon(IconShape.ROUND, IconSize.LARGE, c), 30.dp) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("blue" to "white", "red" to "yellow", "green" to "black", "orange" to "orange", "purple" to "pink").forEach { (a, b) ->
                MedIconView(MedIcon(IconShape.CAPSULE, IconSize.LARGE, a, b), 30.dp)
            }
        }
        HorizontalDivider()
        Text("3. Next to names (lists)", fontWeight = FontWeight.Bold)
        listOf(kepra, feno, amox, syrup, eye, plain).forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                MedName(m, m.name, Modifier.weight(1f))
                Text(m.unit, style = MaterialTheme.typography.bodySmall)
            }
        }
        HorizontalDivider()
        Text("4. Doses", fontWeight = FontWeight.Bold)
        DoseRow("Kepra (tablet)", kepra, listOf("½", "1", "1½", "2", "2½", "3", "4"))
        DoseRow("Amoxicillin (capsule)", amox, listOf("1", "2", "3"))
        DoseRow("Eye drops", eye, listOf("1", "2", "3", "5"))
        DoseRow("Paracetamol syrup (ml)", syrup, listOf("5", "7.5"))
        HorizontalDivider()
        Text("5. Quick-pick chips on the record screen", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("½", "1", "2").forEachIndexed { i, q ->
                FilterChip(
                    selected = i == 1,
                    onClick = {},
                    leadingIcon = { DoseIcons(kepra, q, "tablet", 16.dp) },
                    label = { Text("$q tablet") },
                )
            }
        }
        Text("6. Home 'Today' line", fontWeight = FontWeight.Bold)
        OutlinedCard {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Midday", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedName(kepra, "Kepra", Modifier.weight(1f))
                    DoseIcons(kepra, "½", "tablet")
                    Spacer(Modifier.width(6.dp))
                    Text("½ tablet")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedName(feno, "Fenobarbitol", Modifier.weight(1f))
                    DoseIcons(feno, "1", "tablet")
                    Spacer(Modifier.width(6.dp))
                    Text("1 tablet")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoseRow(label: String, m: Medication, amounts: List<String>) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        amounts.forEach { a ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DoseIcons(m, a, m.unit, 22.dp)
                Text(a, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Debug only: the medication page's Appearance section, working, as it would appear on the page. */
@Composable
fun IconSetupPreview(start: MedIcon?, name: String, unit: String) {
    var icon by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(start) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        com.yuval.medtracker.ui.MedIconPicker(name, unit, icon) { icon = it }
    }
}
