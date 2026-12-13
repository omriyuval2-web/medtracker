package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.ui.adminNote
import com.yuval.medtracker.ui.DoseLead

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.foundation.verticalScroll
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.ui.scheduleName
import com.yuval.medtracker.ui.slotBadge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.MultiSelectDialog
import com.yuval.medtracker.ui.PickDateRangeDialog
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.fmtAgo
import com.yuval.medtracker.ui.fmtClock
import com.yuval.medtracker.ui.fmtDate
import com.yuval.medtracker.ui.fmtDayHeader
import com.yuval.medtracker.ui.fmtTemperature
import com.yuval.medtracker.ui.localDate
import com.yuval.medtracker.ui.rememberNow
import com.yuval.medtracker.ui.theme.LocalStatusColors
import java.time.LocalDate
import java.time.ZoneId

enum class DateRange { TODAY, H24, D7, D30, CUSTOM }

const val OTHER_CAREGIVER_KEY = "__other__"

/** Schedule filter value for "only entries linked to any schedule". */
const val ANY_SCHEDULE_KEY = "__any__"

data class HistoryFilters(
    /** Null = the recipient currently in view; empty = all recipients. */
    val recipientIds: Set<String>? = null,
    val medicationIds: Set<String> = emptySet(),
    val typeIds: Set<String> = emptySet(),
    /** Member uids, plus [OTHER_CAREGIVER_KEY]. Empty = all. */
    val givenBy: Set<String> = emptySet(),
    val range: DateRange = DateRange.D7,
    val customStart: LocalDate? = null,
    val customEnd: LocalDate? = null,
    val flagsOnly: Boolean = false,
    /** Null = off; [ANY_SCHEDULE_KEY] = linked to any schedule; otherwise one schedule id. */
    val schedule: String? = null,
)

@Composable
fun HistoryScreen(nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val medications by vm.medications.collectAsStateWithLifecycle()
    val types by vm.types.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val admins by vm.administrations.collectAsStateWithLifecycle()
    val selectedInView by vm.selectedRecipientId.collectAsStateWithLifecycle()
    val f by vm.historyFilters.collectAsStateWithLifecycle()
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    val now = rememberNow()
    fun update(block: (HistoryFilters) -> HistoryFilters) { vm.historyFilters.value = block(vm.historyFilters.value) }

    var dialog by remember { mutableStateOf<String?>(null) }

    val recipientSet: Set<String> = f.recipientIds ?: setOfNotNull(selectedInView)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val (from, to) = when (f.range) {
        DateRange.TODAY -> today.atStartOfDay(zone).toInstant().toEpochMilli() to Long.MAX_VALUE
        DateRange.H24 -> now - 24 * 3600_000L to Long.MAX_VALUE
        DateRange.D7 -> now - 7 * 24 * 3600_000L to Long.MAX_VALUE
        DateRange.D30 -> now - 30 * 24 * 3600_000L to Long.MAX_VALUE
        DateRange.CUSTOM -> {
            val s = f.customStart ?: today
            val e = f.customEnd ?: s
            s.atStartOfDay(zone).toInstant().toEpochMilli() to e.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        }
    }
    val typeOfMed = medications.associate { it.id to it.typeId }

    fun matchesNonDate(a: Administration): Boolean {
        if (a.deleted) return false
        if (recipientSet.isNotEmpty() && a.recipientId !in recipientSet) return false
        if (f.medicationIds.isNotEmpty() && a.medicationId !in f.medicationIds) return false
        if (f.typeIds.isNotEmpty() && (typeOfMed[a.medicationId] ?: a.typeId) !in f.typeIds) return false
        if (f.givenBy.isNotEmpty()) {
            val key = a.givenByUid ?: OTHER_CAREGIVER_KEY
            if (key !in f.givenBy) return false
        }
        if (f.flagsOnly && !a.recordedAnyway) return false
        if (f.schedule != null) {
            val sid = ScheduleEngine.parseKey(a.slotKey)?.scheduleId ?: return false
            if (f.schedule != ANY_SCHEDULE_KEY && sid != f.schedule) return false
        }
        return true
    }

    val filtered = admins.filter { matchesNonDate(it) && it.givenAt >= from && it.givenAt < to }
    // Summary strip: last 24 h per medication for the filtered recipient(s).
    val summary = admins
        .filter { !it.deleted && (recipientSet.isEmpty() || it.recipientId in recipientSet) && it.givenAt in (now - 24 * 3600_000L)..now }
        .groupBy { it.medicationId }
        .map { (medId, list) -> (medications.firstOrNull { it.id == medId }?.name ?: list.first().medicationName) to list.size }
        .sortedByDescending { it.second }

    fun label(title: String, ids: Set<String>, nameOf: (String) -> String?): String = when {
        ids.isEmpty() -> context.getString(R.string.filter_all, title)
        ids.size == 1 -> context.getString(R.string.filter_one, title, nameOf(ids.first()) ?: "?")
        else -> context.getString(R.string.filter_many, title, ids.size)
    }
    val memberName: (String) -> String? = { key ->
        if (key == OTHER_CAREGIVER_KEY) context.getString(R.string.record_given_by_other)
        else members.firstOrNull { it.uid == key }?.name
    }
    val rangeLabel = when (f.range) {
        DateRange.TODAY -> stringResource(R.string.range_today)
        DateRange.H24 -> stringResource(R.string.range_24h)
        DateRange.D7 -> stringResource(R.string.range_7d)
        DateRange.D30 -> stringResource(R.string.range_30d)
        DateRange.CUSTOM -> stringResource(
            R.string.range_custom_value, fmtDate(f.customStart ?: today), fmtDate(f.customEnd ?: f.customStart ?: today),
        )
    }

    AppScreen(title = stringResource(R.string.history_title), nav = nav, currentTab = Routes.HISTORY) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val recipientTitle = stringResource(R.string.filter_recipient)
                FilterChip(
                    selected = recipientSet.isNotEmpty(),
                    onClick = { dialog = "recipient" },
                    label = { Text(label(recipientTitle, recipientSet) { id -> recipients.firstOrNull { it.id == id }?.name }) },
                )
                val medTitle = stringResource(R.string.filter_medication)
                FilterChip(
                    selected = f.medicationIds.isNotEmpty(),
                    onClick = { dialog = "medication" },
                    label = { Text(label(medTitle, f.medicationIds) { id -> medications.firstOrNull { it.id == id }?.name }) },
                )
                val typeTitle = stringResource(R.string.filter_type)
                FilterChip(
                    selected = f.typeIds.isNotEmpty(),
                    onClick = { dialog = "type" },
                    label = { Text(label(typeTitle, f.typeIds) { id -> types.firstOrNull { it.id == id }?.name }) },
                )
                val givenTitle = stringResource(R.string.filter_given_by)
                FilterChip(
                    selected = f.givenBy.isNotEmpty(),
                    onClick = { dialog = "givenBy" },
                    label = { Text(label(givenTitle, f.givenBy, memberName)) },
                )
                FilterChip(
                    selected = f.range != DateRange.D7,
                    onClick = { dialog = "date" },
                    label = { Text(stringResource(R.string.filter_one, stringResource(R.string.filter_date), rangeLabel)) },
                )
                FilterChip(
                    selected = f.flagsOnly,
                    onClick = { update { it.copy(flagsOnly = !it.flagsOnly) } },
                    leadingIcon = { Icon(Icons.Filled.Warning, null, Modifier.size(18.dp), tint = LocalStatusColors.current.amber) },
                    label = { Text(stringResource(R.string.filter_flags)) },
                )
                val scheduleTitle = stringResource(R.string.filter_schedule)
                FilterChip(
                    selected = f.schedule != null,
                    onClick = { dialog = "schedule" },
                    leadingIcon = { Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp)) },
                    label = {
                        Text(
                            stringResource(
                                R.string.filter_one,
                                scheduleTitle,
                                when (f.schedule) {
                                    null -> stringResource(R.string.filter_schedule_off)
                                    ANY_SCHEDULE_KEY -> stringResource(R.string.filter_schedule_any)
                                    else -> scheduleOptionName(f.schedule!!)
                                },
                            ),
                        )
                    },
                )
            }

            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(stringResource(R.string.history_summary_title), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    if (summary.isEmpty()) stringResource(R.string.history_summary_none)
                    else summary.joinToString("   ") { (name, n) -> context.getString(R.string.history_summary_item, name, n) },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HorizontalDivider()

            if (filtered.isEmpty()) {
                Text(stringResource(R.string.history_empty), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val byDay = filtered.groupBy { localDate(it.givenAt) }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                byDay.forEach { (day, list) ->
                    item(key = "d$day") {
                        Text(
                            context.fmtDayHeader(day),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { it.id }) { a ->
                        HistoryRow(
                            a = a,
                            med = medications.firstOrNull { it.id == a.medicationId },
                            medName = medications.firstOrNull { it.id == a.medicationId }?.name ?: a.medicationName,
                            recipientName = if (recipientSet.size == 1) null else recipients.firstOrNull { it.id == a.recipientId }?.name,
                            givenBy = vm.nameOf(a.givenByUid, a.givenByName).also { members.size },
                            slotBadge = context.slotBadge(vm, a.slotKey).also { schedules.size },
                            note = vm.adminNote(a),
                            now = now,
                        ) { nav.navigate(Routes.entry(a.id)) }
                    }
                }
            }
        }
    }

    when (dialog) {
        "recipient" -> MultiSelectDialog(
            title = stringResource(R.string.filter_recipient),
            options = recipients.sortedBy { it.name.lowercase() }.map { it.id to it.name },
            selected = recipientSet,
            onDone = { s -> update { it.copy(recipientIds = s) } },
            onDismiss = { dialog = null },
        )
        "medication" -> MultiSelectDialog(
            title = stringResource(R.string.filter_medication),
            options = medications.map { it.id to it.name },
            selected = f.medicationIds,
            onDone = { s -> update { it.copy(medicationIds = s) } },
            onDismiss = { dialog = null },
        )
        "type" -> MultiSelectDialog(
            title = stringResource(R.string.filter_type),
            options = types.map { it.id to it.name },
            selected = f.typeIds,
            onDone = { s -> update { it.copy(typeIds = s) } },
            onDismiss = { dialog = null },
        )
        "givenBy" -> MultiSelectDialog(
            title = stringResource(R.string.filter_given_by),
            options = members.sortedBy { it.name.lowercase() }.map { it.uid to it.name.ifBlank { it.email } } +
                listOf(OTHER_CAREGIVER_KEY to stringResource(R.string.record_given_by_other)),
            selected = f.givenBy,
            onDone = { s -> update { it.copy(givenBy = s) } },
            onDismiss = { dialog = null },
        )
        "date" -> DateRangeDialog(
            current = f.range,
            onPick = { r ->
                if (r == DateRange.CUSTOM) dialog = "custom"
                else { update { it.copy(range = r) }; dialog = null }
            },
            onDismiss = { dialog = null },
        )
        "schedule" -> ScheduleFilterDialog(
            current = f.schedule,
            options = schedules.sortedWith(compareBy({ vm.recipient(it.recipientId)?.name?.lowercase() }, { vm.scheduleName(it).lowercase() }))
                .map { it.id to scheduleOptionName(it.id) },
            onPick = { v -> update { it.copy(schedule = v) }; dialog = null },
            onDismiss = { dialog = null },
        )
        "custom" -> PickDateRangeDialog(
            onPicked = { s, e -> update { it.copy(range = DateRange.CUSTOM, customStart = s, customEnd = e) } },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun scheduleOptionName(id: String): String {
    val vm = LocalAppViewModel.current
    val s = vm.schedules.value.firstOrNull { it.id == id } ?: return stringResource(R.string.schedule_deleted_name)
    return stringResource(R.string.schedules_row, vm.recipient(s.recipientId)?.name ?: "", vm.scheduleName(s))
}

@Composable
private fun ScheduleFilterDialog(current: String?, options: List<Pair<String, String>>, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val all = listOf<Pair<String?, String>>(null to stringResource(R.string.filter_schedule_off), ANY_SCHEDULE_KEY to stringResource(R.string.filter_schedule_any)) + options
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.filter_schedule)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                all.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(key) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = key == current, onClick = { onPick(key) })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun DateRangeDialog(current: DateRange, onPick: (DateRange) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(
        DateRange.TODAY to R.string.range_today,
        DateRange.H24 to R.string.range_24h,
        DateRange.D7 to R.string.range_7d,
        DateRange.D30 to R.string.range_30d,
        DateRange.CUSTOM to R.string.range_custom,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.filter_date)) },
        text = {
            Column {
                options.forEach { (r, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(r) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = r == current, onClick = { onPick(r) })
                        Text(stringResource(label))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun HistoryRow(a: Administration, med: com.yuval.medtracker.data.Medication?, medName: String, recipientName: String?, givenBy: String, slotBadge: String?, note: String, now: Long, onClick: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.width(64.dp)) {
            Text(fmtClock(a.givenAt), fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DoseLead(med, a.amount, a.unit, box = 20.dp)
                Text(
                    if (recipientName != null) "$medName · $recipientName" else medName,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (note.isNotBlank()) { Spacer(Modifier.width(6.dp)); com.yuval.medtracker.ui.NoteTag(note) }
                if (a.recordedAnyway) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = stringResource(R.string.history_flag_cd),
                        tint = LocalStatusColors.current.amber,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(stringResource(R.string.history_row_dose_by, a.amount, a.unit, givenBy), style = MaterialTheme.typography.bodySmall)
            if (slotBadge != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.DateRange,
                        contentDescription = stringResource(R.string.history_slot_cd),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(slotBadge, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Row {
                Text(context.fmtAgo(a.givenAt, now), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                a.temperature?.let {
                    Text(
                        "  ·  " + stringResource(R.string.history_temp, fmtTemperature(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
