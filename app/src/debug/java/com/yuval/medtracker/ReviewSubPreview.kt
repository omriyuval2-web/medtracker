package com.yuval.medtracker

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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle

/* Debug only: mock-ups for subscribing to the day-end review per recipient. */

private val rKaizy = Recipient("k", "Kaizy", RecipientKind.PET, 2, "", false, null, null, null, emoji = "🐶")
private val rYuval = Recipient("y", "Yuval", RecipientKind.PERSON, 0, "", false, null, null, null)
private val rNoa = Recipient("n", "Noa", RecipientKind.PERSON, 1, "", false, null, null, null)

@Composable
private fun SwitchLine(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** The lower part of Kaizy's page: a "Just for you" section above Archived. */
@Composable
fun ReviewSubPagePreview() {
    var on by remember { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Edit recipient", style = MaterialTheme.typography.titleLarge)
        SectionTitle("Date of birth")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("12 Mar 2023 · 2 years", modifier = Modifier.weight(1f))
            TextButton(onClick = {}) { Text("Set") }
            TextButton(onClick = {}) { Text("Clear") }
        }
        OutlinedTextField(value = "8.5 kg", onValueChange = {}, label = { Text("Weight") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Date of birth and weight are only shown, never used to work out doses.", style = MaterialTheme.typography.bodySmall)

        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        SectionTitle("Just for you")
        SwitchLine(
            "Day-end review",
            "Include Kaizy's unrecorded doses in your day-end review on Home and in your review notification. Other members choose for themselves. Saved straight away.",
            on,
        ) { on = it }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Archived")
                Text("Hidden from Home and lists; history is kept.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = false, onCheckedChange = {})
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Save") }
    }
}

/** Notifications: the review section with a chip per recipient. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewSubNotifPreview() {
    var chosen by remember { mutableStateOf(setOf("k", "y")) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Notifications", style = MaterialTheme.typography.titleLarge)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SwitchLine("Last call", "Shortly before a window closes, for a dose still not recorded.", true) {}
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SwitchLine("Day-end review notification", "At your review time, if any of the day's slots are unrecorded.", true) {}
        AssistChip(onClick = {}, label = { Text("Review time 22:00") })
        Text("Your review time also sets when Home starts listing the day's unrecorded slots for you.", style = MaterialTheme.typography.bodySmall)
        Text("Recipients in your review", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(rKaizy, rNoa, rYuval).forEach { r ->
                FilterChip(
                    selected = r.id in chosen,
                    onClick = { chosen = if (r.id in chosen) chosen - r.id else chosen + r.id },
                    label = { Text(r.name) },
                    leadingIcon = { RecipientAvatar(r, size = 22) },
                )
            }
        }
        Text(
            "Applies to the review on Home and to this notification. You can also change it on each recipient's page.",
            style = MaterialTheme.typography.bodySmall,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SwitchLine("Quiet hours", "Hold notifications until quiet hours end.", false) {}
    }
}


@Composable
private fun HomeTitle(t: String) {
    Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
}

/** Home for Kaizy, scrolled down: the same switch as a last section, after "Recorded in the last 7 days". */
@Composable
fun ReviewSubHomePreview() {
    var on by remember { mutableStateOf(true) }
    Column {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RecipientAvatar(rKaizy, size = 48)
                    Spacer(Modifier.width(12.dp))
                    Column { Text("Kaizy", style = MaterialTheme.typography.titleMedium); Text("2 years · 8.5 kg", style = MaterialTheme.typography.bodySmall) }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {}) { Text("Record") }
                    OutlinedButton(onClick = {}) { Text("Add schedule") }
                }
            }
        }
        HomeTitle("Recorded in the last 7 days")
        listOf("Antibiotic X" to "Last recorded 08:10 by Yuval · 3 h ago", "Ear drops" to "Last recorded yesterday 20:05 by Juli · 15 h ago").forEach { (n, t) ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(n, style = MaterialTheme.typography.bodyLarge)
                    Text(t, style = MaterialTheme.typography.bodySmall)
                    Text("Can be given now", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HomeTitle("Just for you")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                SwitchLine("Day-end review", "Include Kaizy's unrecorded doses in your day-end review and its notification. Other members choose for themselves.", on) { on = it }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
