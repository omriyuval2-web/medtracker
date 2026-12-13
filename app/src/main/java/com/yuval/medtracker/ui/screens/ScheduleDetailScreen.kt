package com.yuval.medtracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.ScheduleKind
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.data.SlotStatus
import com.yuval.medtracker.data.SlotView
import com.yuval.medtracker.ui.AddSlotOffer
import com.yuval.medtracker.ui.RemindMeRow
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.Badge
import com.yuval.medtracker.ui.GreyBox
import com.yuval.medtracker.ui.LocalAppMessages
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.ScheduleGrid
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.SkipDialog
import com.yuval.medtracker.ui.SlotActionsDialog
import com.yuval.medtracker.ui.SlotLegend
import com.yuval.medtracker.ui.courseDates
import com.yuval.medtracker.ui.courseDayLabel
import com.yuval.medtracker.ui.courseViews
import com.yuval.medtracker.ui.doseText
import com.yuval.medtracker.ui.effectiveStatus
import com.yuval.medtracker.ui.endSchedule
import com.yuval.medtracker.ui.extendCourse
import com.yuval.medtracker.ui.fmtClock
import com.yuval.medtracker.ui.fmtDate
import com.yuval.medtracker.ui.fmtShortDay
import com.yuval.medtracker.ui.offerPending
import com.yuval.medtracker.ui.partName
import com.yuval.medtracker.ui.pauseSchedule
import com.yuval.medtracker.ui.recordable
import com.yuval.medtracker.ui.rememberNow
import com.yuval.medtracker.ui.rememberSlotRecorder
import com.yuval.medtracker.ui.resumeSchedule
import com.yuval.medtracker.ui.scheduleName
import com.yuval.medtracker.ui.scheduleProgressText
import com.yuval.medtracker.ui.skipSlot
import com.yuval.medtracker.ui.slotStatusText
import com.yuval.medtracker.ui.slotViews
import com.yuval.medtracker.ui.today

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleDetailScreen(nav: NavController, scheduleId: String) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val messages = LocalAppMessages.current
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    vm.administrations.collectAsStateWithLifecycle().value
    vm.slotStates.collectAsStateWithLifecycle().value
    vm.medications.collectAsStateWithLifecycle().value
    vm.dayParts.collectAsStateWithLifecycle().value
    val now = rememberNow()
    val recordSlots = rememberSlotRecorder()
    var actionsFor by remember { mutableStateOf<SlotView?>(null) }
    var skipFor by remember { mutableStateOf<SlotView?>(null) }
    var confirmEnd by remember { mutableStateOf(false) }

    val s = schedules.firstOrNull { it.id == scheduleId }
    if (s == null) {
        AppScreen(title = stringResource(R.string.schedules_title), nav = nav) { padding ->
            Text(stringResource(R.string.schedule_not_found), modifier = Modifier.padding(padding).padding(16.dp))
        }
        return
    }
    val med = vm.medication(s.medicationId)
    val recipient = vm.recipient(s.recipientId)
    val status = vm.effectiveStatus(s, now)
    val isCourse = s.kind == ScheduleKind.COURSE
    val todayDate = today(now)
    val views = if (isCourse) vm.courseViews(s, now) else vm.slotViews(s, todayDate.minusDays(6), todayDate, now)
    val version = ScheduleEngine.versionFor(s, todayDate) ?: s.versions.firstOrNull()
    val parts = if (isCourse) ScheduleEngine.partsOf(s.versions.minByOrNull { it.fromDate })
    else (views.map { it.slot.part } + ScheduleEngine.partsOf(version)).distinct().sortedBy { it.ordinal }
    val current = views.firstOrNull { it.status == SlotStatus.DUE }
        ?: views.filter { it.status == SlotStatus.UPCOMING }.minByOrNull { it.slot.windowStart }

    AppScreen(
        title = stringResource(if (isCourse) R.string.schedule_title_course else R.string.schedule_title_ongoing, vm.scheduleName(s)),
        nav = nav,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val doses = ScheduleEngine.partsOf(version).joinToString(" · ") { p ->
                context.getString(R.string.schedule_dose_item, context.partName(p), context.doseText(version!!.doses.getValue(p), med?.unit ?: ""))
            }
            Text(stringResource(R.string.schedule_subtitle, recipient?.name ?: "", doses), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.schedule_started, fmtDate(s.startDate), context.partName(s.firstPart)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                Text(scheduleProgressText(s, now), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                when (status) {
                    ScheduleStatus.PAUSED -> Badge(stringResource(R.string.schedule_status_paused))
                    ScheduleStatus.ENDED -> Badge(stringResource(R.string.schedule_status_ended))
                    else -> {}
                }
            }
            if (status == ScheduleStatus.PAUSED) Text(stringResource(R.string.pause_body))
            if (status != ScheduleStatus.ENDED) RemindMeRow(s)

            if (!isCourse) SectionTitle(stringResource(R.string.last7_title))
            if (views.isNotEmpty()) {
                ScheduleGrid(
                    parts = parts,
                    dates = if (isCourse) courseDates(views, s.everyDays) else (6 downTo 0).map { todayDate.minusDays(it.toLong()) },
                    views = views,
                    dayLabel = { d -> if (isCourse) courseDayLabel(context, s, d) else fmtShortDay(d).substringBefore(' ') },
                    today = todayDate,
                    onCell = { actionsFor = it },
                    medOf = vm::medication,
                )
                SlotLegend()
            }

            views.filter { offerPending(it) }.forEach { AddSlotOffer(it) }

            if (current != null && status == ScheduleStatus.ACTIVE) {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(
                                R.string.schedule_current_title,
                                current.slot.dayNumber,
                                context.partName(current.slot.part),
                                stringResource(if (current.status == SlotStatus.DUE) R.string.schedule_current_due else R.string.schedule_current_next),
                            ),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(R.string.slot_window_reminder, fmtClock(current.slot.windowStart), fmtClock(current.slot.windowEnd), fmtClock(current.slot.reminderAt)),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(context.slotStatusText(current, vm::nameOf))
                    }
                }
                if (current.recordable() && med != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { recordSlots(listOf(current)) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_record)) }
                        OutlinedButton(onClick = { skipFor = current }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_skip_slot)) }
                    }
                }
            }

            // Actions
            if (s.status != ScheduleStatus.ENDED) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isCourse) {
                        TextButton(onClick = { confirmEnd = true }) { Text(stringResource(R.string.action_end_course)) }
                        TextButton(onClick = {
                            vm.extendCourse(s, 1)
                            messages.show(context.getString(R.string.schedule_extended))
                        }) { Text(stringResource(R.string.action_extend_day)) }
                        TextButton(onClick = { nav.navigate(Routes.scheduleEdit(s.id)) }) { Text(stringResource(R.string.action_edit_doses)) }
                    } else {
                        if (s.status == ScheduleStatus.PAUSED) {
                            TextButton(onClick = { vm.resumeSchedule(s); messages.show(context.getString(R.string.schedule_resumed_msg)) }) {
                                Text(stringResource(R.string.action_resume))
                            }
                        } else {
                            TextButton(onClick = { vm.pauseSchedule(s); messages.show(context.getString(R.string.schedule_paused_msg)) }) {
                                Text(stringResource(R.string.action_pause))
                            }
                        }
                        TextButton(onClick = { nav.navigate(Routes.scheduleEdit(s.id)) }) { Text(stringResource(R.string.action_edit_from)) }
                        TextButton(onClick = { confirmEnd = true }) { Text(stringResource(R.string.action_end_schedule)) }
                    }
                }
            }

            // Slot list (most recent first), so every slot can be opened.
            SectionTitle(stringResource(R.string.schedule_slots_title))
            views.sortedByDescending { it.slot.windowStart }.filter { it.status != SlotStatus.UPCOMING || it.slot.date == todayDate }.forEach { v ->
                GreyBox(Modifier.padding(vertical = 2.dp)) {
                    TextButton(onClick = { actionsFor = v }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                stringResource(R.string.slot_long_label, stringResource(R.string.grid_day, v.slot.dayNumber), context.partName(v.slot.part), fmtShortDay(v.slot.date)),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(context.slotStatusText(v, vm::nameOf), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    actionsFor?.let { v ->
        SlotActionsDialog(
            v = v,
            onDismiss = { actionsFor = null },
            onRecordNow = { recordSlots(listOf(v)) },
            onRecordDetails = { nav.navigate(Routes.record(v.schedule.recipientId, v.schedule.medicationId, v.slot.key, if (v.status == SlotStatus.NOT_RECORDED) v.slot.reminderAt else null)) },
            onOpenEntry = { nav.navigate(Routes.entry(it)) },
        )
    }
    skipFor?.let { v ->
        SkipDialog(
            onSkip = { r, l, u -> vm.skipSlot(v, r, l, u); messages.show(context.getString(R.string.slot_skipped_msg)) },
            onDismiss = { skipFor = null },
            schedule = v.schedule,
        )
    }
    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text(stringResource(if (isCourse) R.string.end_course_title else R.string.end_schedule_title)) },
            text = { Text(stringResource(R.string.end_schedule_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmEnd = false
                    vm.endSchedule(s)
                    messages.show(context.getString(R.string.schedule_ended_msg))
                }) { Text(stringResource(if (isCourse) R.string.action_end_course else R.string.action_end_schedule)) }
            },
            dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
