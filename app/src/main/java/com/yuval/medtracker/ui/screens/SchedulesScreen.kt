package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.ui.nextNote
import com.yuval.medtracker.ui.MedIconLead

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.Schedule
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.ScheduleKind
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.AppViewModel
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.doseText
import com.yuval.medtracker.ui.effectiveStatus
import com.yuval.medtracker.ui.partName
import com.yuval.medtracker.ui.rememberNow
import com.yuval.medtracker.ui.scheduleName
import com.yuval.medtracker.ui.scheduleProgressText
import com.yuval.medtracker.ui.today

/** The recipients picked in the Schedules filter: saved on this phone only. None picked = everyone. */
private object SchedulesFilter {
    private const val PREFS = "medtracker_schedules_filter"
    private const val KEY = "recipients"
    fun load(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet())?.toSet() ?: emptySet()
    fun save(context: Context, ids: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, ids).apply()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchedulesScreen(nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current.applicationContext
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    // Collected so the list updates when entries, slots, names or day parts change.
    vm.administrations.collectAsStateWithLifecycle().value
    vm.slotStates.collectAsStateWithLifecycle().value
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    vm.medications.collectAsStateWithLifecycle().value
    vm.dayParts.collectAsStateWithLifecycle().value
    val now = rememberNow()

    var picked by remember { mutableStateOf(SchedulesFilter.load(context)) }
    fun toggle(id: String) {
        picked = if (id in picked) picked - id else picked + id
        SchedulesFilter.save(context, picked)
    }
    // Chips: every current recipient, plus archived ones that still have schedules.
    val chipRecipients = recipients.filter { r -> !r.archived || schedules.any { it.recipientId == r.id } }
    val validPicked = picked.filter { id -> chipRecipients.any { it.id == id } }.toSet()
    val shown = schedules.filter { validPicked.isEmpty() || it.recipientId in validPicked }
    val byRecipient: List<Pair<Recipient?, List<Schedule>>> = shown.groupBy { it.recipientId }
        .map { (rid, list) -> vm.recipient(rid) to list }
        .sortedBy { it.first?.name?.lowercase() ?: "" }
    val statuses = listOf(
        ScheduleStatus.ACTIVE to null,
        ScheduleStatus.PAUSED to R.string.schedules_paused,
        ScheduleStatus.ENDED to R.string.schedules_ended,
    )

    AppScreen(
        title = stringResource(R.string.schedules_title),
        nav = nav,
        currentTab = Routes.SCHEDULES,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.scheduleEdit()) }) { Text(stringResource(R.string.schedules_add)) }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                TextButton(onClick = { nav.navigate(Routes.DAY_PARTS) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.schedules_day_parts))
                }
            }
            if (schedules.isEmpty()) {
                item { Text(stringResource(R.string.schedules_empty), modifier = Modifier.padding(16.dp)) }
            } else {
                item(key = "filter") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chipRecipients.forEach { r ->
                                FilterChip(
                                    selected = r.id in validPicked,
                                    onClick = { toggle(r.id) },
                                    label = { Text(r.name) },
                                    leadingIcon = { RecipientAvatar(r, 22) },
                                )
                            }
                        }
                        Text(
                            if (validPicked.isEmpty()) stringResource(R.string.schedules_showing_all)
                            else stringResource(R.string.schedules_showing, vm.recipientNames(validPicked.toList())),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (shown.isEmpty()) {
                    item { Text(stringResource(R.string.schedules_none_for_filter), modifier = Modifier.padding(16.dp)) }
                }
            }
            byRecipient.forEach { (r, list) ->
                val rid = list.first().recipientId
                item(key = "r$rid") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    ) {
                        r?.let { RecipientAvatar(it, size = 32) }
                        Spacer(Modifier.width(10.dp))
                        Text(r?.name ?: "", style = MaterialTheme.typography.titleLarge)
                    }
                }
                val byStatus = list.groupBy { vm.effectiveStatus(it, now) }
                statuses.forEach { (status, title) ->
                    val group = byStatus[status].orEmpty().sortedBy { vm.scheduleName(it).lowercase() }
                    if (group.isNotEmpty()) {
                        if (title != null) {
                            item(key = "h$rid$status") {
                                Text(
                                    stringResource(title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                                )
                            }
                        }
                        items(group, key = { it.id }) { s -> ScheduleRow(vm, s, now) { nav.navigate(Routes.schedule(s.id)) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleRow(vm: AppViewModel, s: Schedule, now: Long, onClick: () -> Unit) {
    val context = LocalContext.current
    val med = vm.medication(s.medicationId)
    val version = ScheduleEngine.versionFor(s, today(now)) ?: s.versions.firstOrNull()
    val doses = ScheduleEngine.partsOf(version).joinToString(" · ") { p ->
        context.getString(R.string.schedule_dose_item, context.partName(p), context.doseText(version!!.doses.getValue(p), med?.unit ?: ""))
    }
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MedIconLead(med, 20.dp)
                Text(vm.scheduleName(s), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                val note = vm.nextNote(s)
                if (note.isNotBlank()) {
                    androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                    com.yuval.medtracker.ui.NoteTag(if (com.yuval.medtracker.data.ScheduleNotes.rotates(s)) stringResource(R.string.note_next_tag, note) else note)
                }
            }
            Text(doses, style = MaterialTheme.typography.bodySmall)
            Text(
                when {
                    s.kind == ScheduleKind.COURSE && s.everyDays > 1 ->
                        pluralStringResource(R.plurals.schedules_course_every, s.days ?: 0, s.everyDays, s.days ?: 0)
                    s.kind == ScheduleKind.COURSE -> pluralStringResource(R.plurals.schedules_course_days, s.days ?: 0, s.days ?: 0)
                    s.everyDays > 1 -> stringResource(R.string.schedules_ongoing_every, s.everyDays)
                    else -> stringResource(R.string.schedules_ongoing)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(scheduleProgressText(s, now), style = MaterialTheme.typography.bodySmall)
        }
    }
}
