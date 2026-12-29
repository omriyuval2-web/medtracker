package com.yuval.medtracker.ui

import androidx.compose.material3.FilterChip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuval.medtracker.R
import com.yuval.medtracker.data.needsAction
import com.yuval.medtracker.data.tone
import com.yuval.medtracker.data.waiting
import com.yuval.medtracker.data.DayPart
import androidx.compose.material.icons.filled.Check
import com.yuval.medtracker.data.ownTime
import com.yuval.medtracker.data.reviews
import com.yuval.medtracker.data.partTime
import androidx.compose.material.icons.filled.Close
import com.yuval.medtracker.data.Schedule
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.ScheduleKind
import com.yuval.medtracker.data.lengthDays
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.data.SlotStatus
import com.yuval.medtracker.data.SlotView
import com.yuval.medtracker.ui.theme.LocalStatusColors
import com.yuval.medtracker.data.remindedParts
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun SlotView.recordable() = status == SlotStatus.UPCOMING || status == SlotStatus.DUE || status == SlotStatus.NOT_RECORDED

// ---- One-tap recording with Undo and the Record anyway confirmation ----

/**
 * Returns a function that records the scheduled dose of each slot now. If any would violate a set
 * rule, one confirmation lists only those doses first. Afterwards a snackbar offers Undo.
 */
@Composable
fun rememberSlotRecorder(onCommitted: (List<SlotView>) -> Unit = {}): (List<SlotView>) -> Unit {
    val record = rememberSlotRecorderAt(onCommitted)
    return { views -> val now = System.currentTimeMillis(); record(views) { now } }
}

/** Like [rememberSlotRecorder], with each slot recorded at the time the second argument gives it. */
@Composable
fun rememberSlotRecorderAt(onCommitted: (List<SlotView>) -> Unit = {}): (List<SlotView>, (SlotView) -> Long) -> Unit {
    val vm = LocalAppViewModel.current
    val messages = LocalAppMessages.current
    val context = LocalContext.current
    var pending by remember { mutableStateOf<List<PlannedRecord>?>(null) }

    fun commit(plan: List<PlannedRecord>) {
        val ids = vm.commitPlanned(plan)
        val msg = if (plan.size == 1) context.getString(R.string.record_saved)
        else context.resources.getQuantityString(R.plurals.home_recorded_n, plan.size, plan.size)
        messages.showUndo(msg) { ids.forEach { vm.setAdministrationDeleted(it, true) } }
        onCommitted(plan.map { it.view })
    }

    pending?.let { plan ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (plan.size == 1) R.string.confirm_body else R.string.confirm_group_body))
                    plan.filter { it.violated.isNotEmpty() }.forEach { p ->
                        p.violated.forEach { line ->
                            Text(
                                if (plan.size == 1) context.wouldViolateText(line)
                                else stringResource(R.string.confirm_group_line, p.medication.name, context.wouldViolateText(line)),
                                color = LocalStatusColors.current.amber,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pending = null; commit(plan) }) { Text(stringResource(R.string.confirm_record_anyway)) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    return { views, atFor ->
        val plan = vm.planSlotRecords(views.filter { it.recordable() }, atFor)
        if (plan.isNotEmpty()) {
            if (plan.any { it.violated.isNotEmpty() }) pending = plan else commit(plan)
        }
    }
}

// ---- Today on a recipient's Home ----

/**
 * Today's "just recorded" highlight on Home: the groups that light up, the slots that get a tick,
 * and the group order held for a moment so the recording is seen before the group moves.
 */
class TodayFlash {
    var parts by mutableStateOf<Set<DayPart>>(emptySet())
    var slotKeys by mutableStateOf<Set<String>>(emptySet())
    var heldOrder by mutableStateOf<List<DayPart>?>(null)
    var token by mutableStateOf(0)
    /** The order last shown (not state: only read when a recording starts). */
    var lastOrder: List<DayPart> = emptyList()

    fun start(views: List<SlotView>) {
        parts = views.map { it.slot.part }.toSet()
        slotKeys = views.map { it.slot.key }.toSet()
        heldOrder = lastOrder
        token++
    }
}

private const val FLASH_HOLD_MS = 1000L
private const val FLASH_FADE_MS = 2000

/** Runs a [TodayFlash]: holds the order for a second, then lets the groups move while the light fades. */
@Composable
fun rememberTodayFlash(): TodayFlash {
    val flash = remember { TodayFlash() }
    androidx.compose.runtime.LaunchedEffect(flash.token) {
        if (flash.token == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(FLASH_HOLD_MS)
        flash.heldOrder = null
        kotlinx.coroutines.delay(FLASH_FADE_MS + 300L)
        flash.parts = emptySet()
        flash.slotKeys = emptySet()
    }
    return flash
}

/**
 * Today's slots by day part, each group its own list item so it slides to its new place; groups
 * with a slot due or missed (not handled) first. Tapping a line opens that schedule's grid right
 * there (last 7 days, or the whole course); only one line is open at a time ([expandedKey]), and
 * the minimise icon closes it. Tapping a grid cell calls [onOpen] for that slot's actions.
 */
fun androidx.compose.foundation.lazy.LazyListScope.todayGroups(
    views: List<SlotView>,
    flash: TodayFlash,
    onRecord: (List<SlotView>) -> Unit,
    onOpen: (SlotView) -> Unit,
    expandedKey: String? = null,
    onExpand: (String?) -> Unit = {},
    extras: Map<DayPart, List<com.yuval.medtracker.data.Administration>> = emptyMap(),
    onOpenEntry: (com.yuval.medtracker.data.Administration) -> Unit = {},
) {
    val present = views.map { it.slot.part }.toSet() + extras.keys
    // Groups with something due or missed (not yet handled) go first; the rest keep the usual order.
    // Right after a recording the previous order is held for a moment.
    val usual = com.yuval.medtracker.data.duePartsFirst(views.map { it.slot.part to it.needsAction() } + extras.keys.map { it to false })
    val order = flash.heldOrder?.takeIf { it.toSet() == present } ?: usual
    flash.lastOrder = order
    order.forEach { part ->
        val lines = views.filter { it.slot.part == part }
        val more = extras[part].orEmpty()
        if (lines.isEmpty() && more.isEmpty()) return@forEach
        item(key = "today_" + part.key) {
            TodayGroup(
                part, lines, more, flash, onRecord, onOpen, onOpenEntry, expandedKey, onExpand,
                Modifier.animateItem(placementSpec = androidx.compose.animation.core.tween(700)),
            )
        }
    }
}

@Composable
private fun TodayGroup(
    part: DayPart,
    lines: List<SlotView>,
    more: List<com.yuval.medtracker.data.Administration>,
    flash: TodayFlash,
    onRecord: (List<SlotView>) -> Unit,
    onOpen: (SlotView) -> Unit,
    onOpenEntry: (com.yuval.medtracker.data.Administration) -> Unit,
    expandedKey: String?,
    onExpand: (String?) -> Unit,
    modifier: Modifier,
) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    // Lit up straight after recording, then fading while it moves.
    val glow = remember { androidx.compose.animation.core.Animatable(0f) }
    val lit = part in flash.parts
    androidx.compose.runtime.LaunchedEffect(flash.token, lit) {
        if (lit) {
            glow.snapTo(1f)
            kotlinx.coroutines.delay(FLASH_HOLD_MS)
            glow.animateTo(0f, androidx.compose.animation.core.tween(FLASH_FADE_MS))
        } else {
            glow.snapTo(0f)
        }
    }
    val palette = todayPalette()
    val rows = com.yuval.medtracker.data.todayRows(lines, more)
    // All rows in one state: the whole group takes its colour. Mixed: each row its own, header none.
    val uniform = rows.map { it.tone }.distinct().size == 1
    val base = if (uniform) palette.of(rows.first().tone) else palette.none
    val bg = androidx.compose.ui.graphics.lerp(base, palette.recorded, glow.value)
    run {
        val first = lines.firstOrNull()?.slot
        val header = when {
            part == DayPart.ONCE && first != null -> stringResource(R.string.home_group_until, context.partName(part), fmtClock(first.windowEnd))
            lines.any { it.status == SlotStatus.DUE } -> stringResource(R.string.home_group_due, context.partName(part))
            first != null -> stringResource(R.string.home_group_window, context.partName(part), fmtClock(first.windowStart), fmtClock(first.windowEnd))
            else -> {
                val (a, b) = vm.dayParts.value.window(part)
                stringResource(R.string.home_group_window, context.partName(part), fmtMinutes(a), fmtMinutes(b))
            }
        }
        val open = lines.filter { it.waiting() }
        Column(
            modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)
                .background(bg, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    header,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (lines.map { it.schedule.medicationId }.distinct().size >= 2 && open.isNotEmpty()) {
                    val due = lines.any { it.status == SlotStatus.DUE }
                    if (due) Button(onClick = { onRecord(open) }) { Text(stringResource(R.string.home_record_group)) }
                    else OutlinedButton(onClick = { onRecord(open) }) { Text(stringResource(R.string.home_record_group)) }
                }
            }
            // Doses still to give on top, then everything handled, in the order it was handled.
            rows.forEach { row ->
              val rowModifier = if (uniform) Modifier.fillMaxWidth()
              else Modifier.fillMaxWidth().padding(vertical = 2.dp).background(palette.of(row.tone), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp)
              Column(rowModifier) {
                if (row is com.yuval.medtracker.data.TodayRow.Extra) {
                    UnslottedLine(row.a, onOpenEntry)
                } else {
                val v = (row as com.yuval.medtracker.data.TodayRow.OfSlot).v
                val med = vm.medication(v.schedule.medicationId)
                val expanded = expandedKey == v.slot.key
                Row(
                    Modifier.fillMaxWidth().clickable { onExpand(v.slot.key) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DoseLead(med, v.slot.dose.amount, v.slot.dose.unit)
                    Column(Modifier.weight(1f)) {
                        val note = vm.slotNote(v)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.home_line, vm.scheduleName(v.schedule), context.doseText(v.slot.dose, med?.unit ?: "")),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (note.isNotBlank()) { Spacer(Modifier.width(6.dp)); NoteTag(note) }
                        }
                        if (v.status != SlotStatus.UPCOMING && v.status != SlotStatus.DUE) {
                            Text(
                                context.slotStatusText(v, vm::nameOf),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (v.tone() == com.yuval.medtracker.data.RowTone.MISSED) LocalStatusColors.current.amber else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (v.waiting() && med != null) {
                        OutlinedButton(onClick = { onRecord(listOf(v)) }) { Text(stringResource(R.string.home_record_one)) }
                    } else if (glow.value > 0f && v.slot.key in flash.slotKeys && v.status == SlotStatus.RECORDED) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.Check,
                            contentDescription = stringResource(R.string.record_saved),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    if (expanded) {
                        androidx.compose.material3.IconButton(onClick = { onExpand(null) }) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.home_minimise_grid),
                            )
                        }
                    }
                }
                if (expanded) InlineScheduleGrid(v.schedule, onOpen)
                }
              }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    }
}

/** Background colours of Today's rows and groups, by state; a little lighter blues in dark, a pale amber in light. */
class TodayPalette(val none: Color, val due: Color, val recorded: Color, val missed: Color, val skipped: Color) {
    fun of(t: com.yuval.medtracker.data.RowTone): Color = when (t) {
        com.yuval.medtracker.data.RowTone.NONE -> none
        com.yuval.medtracker.data.RowTone.DUE -> due
        com.yuval.medtracker.data.RowTone.RECORDED -> recorded
        com.yuval.medtracker.data.RowTone.MISSED -> missed
        com.yuval.medtracker.data.RowTone.SKIPPED -> skipped
    }
}

@Composable
fun todayPalette(): TodayPalette =
    todayPalette(MaterialTheme.colorScheme, com.yuval.medtracker.ui.theme.LocalIsDark.current, LocalStatusColors.current)

fun todayPalette(c: androidx.compose.material3.ColorScheme, dark: Boolean, status: com.yuval.medtracker.ui.theme.StatusColors): TodayPalette {
    val recorded = if (dark) androidx.compose.ui.graphics.lerp(c.primaryContainer, c.primary, 0.2f) else c.primaryContainer
    return TodayPalette(
        none = c.surface,
        due = androidx.compose.ui.graphics.lerp(c.surface, recorded, if (dark) 0.6f else 0.5f),
        recorded = recorded,
        missed = if (dark) androidx.compose.ui.graphics.lerp(c.surface, status.amber, 0.5f) else status.amberContainer,
        skipped = androidx.compose.ui.graphics.lerp(c.surface, c.outline, 0.5f),
    )
}

/** A dose given today that fills no slot shown on Today (no schedule, or an extra dose). Opens the entry. */
@Composable
private fun UnslottedLine(a: com.yuval.medtracker.data.Administration, onOpen: (com.yuval.medtracker.data.Administration) -> Unit) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val med = vm.medication(a.medicationId)
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(a) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DoseLead(med, a.amount, a.unit)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.home_line, med?.name ?: a.medicationName, context.getString(R.string.dose_value, a.amount, a.unit.ifBlank { med?.unit ?: "" }).trim()),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(R.string.slot_recorded, fmtClock(a.givenAt), vm.nameOf(a.recordedByUid, a.recordedByName)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Day-end review" for this member and one recipient: saved straight away; other members choose for themselves. */
@Composable
fun ReviewForMeSwitch(r: com.yuval.medtracker.data.Recipient, modifier: Modifier = Modifier) {
    val vm = LocalAppViewModel.current
    val s by vm.myNotificationSettings.collectAsStateWithLifecycle()
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.forme_review), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.forme_review_hint, r.name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.Switch(checked = s.reviews(r.id), onCheckedChange = { vm.setReviewFor(r.id, it) })
    }
}

/** A schedule's grid shown inside Home: the last 7 days for an ongoing schedule, the whole course for a course. */
@Composable
private fun InlineScheduleGrid(s: Schedule, onOpen: (SlotView) -> Unit) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val todayDate = today(now)
    val isCourse = s.kind == ScheduleKind.COURSE
    val views = if (isCourse) vm.courseViews(s, now) else vm.slotViews(s, todayDate.minusDays(6), todayDate, now)
    val parts = (views.map { it.slot.part } + scheduleParts(s)).distinct().sortedBy { it.ordinal }
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (isCourse) scheduleProgressText(s, now) else stringResource(R.string.last7_title),
                style = MaterialTheme.typography.labelLarge,
            )
            ScheduleGrid(
                parts = parts,
                dates = if (isCourse) courseDates(views, s.everyDays) else (6 downTo 0).map { todayDate.minusDays(it.toLong()) },
                views = views,
                dayLabel = { d -> if (isCourse) courseDayLabel(context, s, d) else fmtShortDay(d).substringBefore(' ') },
                today = todayDate,
                onCell = onOpen,
                medOf = vm::medication,
            )
            SlotLegend()
            if (vm.effectiveStatus(s, now) != ScheduleStatus.ENDED) {
                HorizontalDivider()
                RemindMeRow(s)
            }
        }
    }
}

// ---- Grid of slots (course: days × parts; ongoing: last 7 days) ----

@Composable
fun SlotCell(v: SlotView?, highlight: Boolean, onClick: (() -> Unit)?, med: com.yuval.medtracker.data.Medication? = null) {
    val c = LocalStatusColors.current
    val shape = RoundedCornerShape(6.dp)
    val primary = MaterialTheme.colorScheme.primary
    val base = Modifier.size(width = 40.dp, height = 30.dp)
    val mod = when (v?.status) {
        null -> base
        SlotStatus.RECORDED -> base.background(MaterialTheme.colorScheme.primaryContainer, shape).border(1.dp, primary.copy(alpha = 0.5f), shape)
        SlotStatus.NOT_RECORDED -> base.background(c.amberContainer, shape).border(1.dp, c.amber, shape)
        SlotStatus.SKIPPED -> base.background(c.clearContainer, shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
        SlotStatus.DUE -> base.drawBehind {
            drawRoundRect(
                color = primary,
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))),
                cornerRadius = CornerRadius(6.dp.toPx()),
            )
        }
        SlotStatus.UPCOMING -> base.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    }
    Box(
        mod.then(if (v != null && onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (v?.status == SlotStatus.SKIPPED) Text("–", color = c.clear)
        else if (v != null) DosePictureOnly(med, v.slot.dose.amount, v.slot.dose.unit, 10.dp)
        if (highlight && v == null) Spacer(Modifier)
    }
}

@Composable
fun ScheduleGrid(
    parts: List<DayPart>,
    dates: List<LocalDate>,
    views: List<SlotView>,
    dayLabel: (LocalDate) -> String,
    today: LocalDate,
    onCell: (SlotView) -> Unit,
    /** The medication of a schedule, so each cell can show its dose picture. */
    medOf: (String) -> com.yuval.medtracker.data.Medication? = { null },
) {
    val context = LocalContext.current
    val byCell = views.associateBy { it.slot.date to it.slot.part }
    Row {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Spacer(Modifier.height(18.dp))
            parts.forEach { p ->
                Box(Modifier.height(30.dp).width(84.dp), contentAlignment = Alignment.CenterStart) {
                    Text(context.partName(p), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            dates.forEach { d ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        dayLabel(d),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.height(18.dp),
                    )
                    parts.forEach { p ->
                        val v = byCell[d to p]
                        SlotCell(v, d == today, if (v != null) ({ onCell(v) }) else null, med = v?.let { medOf(it.schedule.medicationId) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SlotLegend() {
    val c = LocalStatusColors.current
    val primary = MaterialTheme.colorScheme.primary
    @Composable
    fun item(label: Int, swatch: Modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(swatch.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
        }
    }
    val shape = RoundedCornerShape(3.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item(R.string.legend_recorded, Modifier.background(MaterialTheme.colorScheme.primaryContainer, shape).border(1.dp, primary.copy(alpha = 0.5f), shape))
        item(R.string.legend_due, Modifier.drawBehind {
            drawRoundRect(primary, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))))
        })
        item(R.string.legend_not_recorded, Modifier.background(c.amberContainer, shape).border(1.dp, c.amber, shape))
        item(R.string.legend_upcoming, Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
        item(R.string.legend_skipped, Modifier.background(c.clearContainer, shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
    }
}

/** Course grid columns: every date the course spans. */
fun courseDates(views: List<SlotView>, step: Int = 1): List<LocalDate> {
    // Once every few days: only the dose days.
    if (step > 1) return views.map { it.slot.date }.distinct().sorted()
    val first = views.minOfOrNull { it.slot.date } ?: return emptyList()
    val last = views.maxOf { it.slot.date }
    return generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
}

// ---- Schedule summary cards (Home and lists) ----

/** "Day 3 of 5 · 4 of 10 recorded" for a course; "Today: 1 of 3 recorded" for an ongoing schedule. */
@Composable
fun scheduleProgressText(s: Schedule, now: Long): String {
    val vm = LocalAppViewModel.current
    return if (s.kind == ScheduleKind.COURSE) {
        val views = vm.courseViews(s, now)
        val recorded = views.count { it.status == SlotStatus.RECORDED }
        if (vm.effectiveStatus(s, now) == ScheduleStatus.ENDED) {
            stringResource(R.string.course_progress_ended, recorded, views.size)
        } else {
            val length = s.lengthDays ?: 0
            val day = (ChronoUnit.DAYS.between(s.startDate, today(now)).toInt() + 1).coerceIn(1, length.coerceAtLeast(1))
            stringResource(R.string.course_progress, day, length, recorded, views.size)
        }
    } else {
        val views = vm.slotViews(s, today(now), today(now), now)
        if (views.isEmpty() && s.everyDays > 1) stringResource(R.string.ongoing_next_dose, fmtShortDay(ScheduleEngine.nextDoseDate(s, today(now))))
        else if (views.isEmpty()) stringResource(R.string.ongoing_today_none)
        else stringResource(R.string.ongoing_today, views.count { it.status == SlotStatus.RECORDED }, views.size)
    }
}

@Composable
fun ScheduleSummaryCard(s: Schedule, now: Long, onClick: () -> Unit) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val status = vm.effectiveStatus(s, now)
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MedIconLead(vm.medication(s.medicationId))
                Text(
                    when {
                        s.everyDays > 1 -> stringResource(
                            if (s.kind == ScheduleKind.COURSE) R.string.course_card_title_every else R.string.ongoing_card_title_every,
                            vm.scheduleName(s), s.everyDays,
                        )
                        else -> stringResource(if (s.kind == ScheduleKind.COURSE) R.string.course_card_title else R.string.ongoing_card_title, vm.scheduleName(s))
                    },
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                when (status) {
                    ScheduleStatus.PAUSED -> Badge(stringResource(R.string.schedule_status_paused))
                    ScheduleStatus.ENDED -> Badge(stringResource(R.string.schedule_status_ended))
                    else -> {}
                }
            }
            Text(scheduleProgressText(s, now), style = MaterialTheme.typography.bodySmall)
            if (status != ScheduleStatus.ENDED) RemindMeRow(s)
            if (status == ScheduleStatus.ACTIVE) {
                val todays = vm.slotViews(s, today(now), today(now), now)
                val current = todays.firstOrNull { it.status == SlotStatus.DUE } ?: todays.firstOrNull { it.status == SlotStatus.UPCOMING }
                current?.let { v ->
                    Text(stringResource(R.string.card_slot_line, context.partName(v.slot.part), context.slotStatusText(v, vm::nameOf)), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (s.kind == ScheduleKind.COURSE) {
                vm.courseViews(s, now).firstOrNull { offerPending(it) }?.let { AddSlotOffer(it) }
            }
        }
    }
}

/**
 * "Remind me": this member's schedule reminders for one schedule (off by default). With more than
 * one day part, chips pick which parts, e.g. only the midday half pill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindMeRow(s: Schedule, title: String? = null) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val settings by vm.myNotificationSettings.collectAsStateWithLifecycle()
    val dayParts by vm.dayParts.collectAsStateWithLifecycle()
    val parts = scheduleParts(s)
    val on = settings.remindedParts(s.id, parts)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(title ?: stringResource(R.string.remind_me), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = on.isNotEmpty(), onCheckedChange = { vm.setRemindMe(s.id, it) })
        }
        if (on.isNotEmpty() && parts.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                parts.forEach { p ->
                    androidx.compose.material3.FilterChip(
                        selected = p in on,
                        onClick = { vm.setRemindPart(s.id, p, p !in on, parts) },
                        label = { Text(context.partName(p)) },
                    )
                }
            }
        }
        // When each chosen part's reminder comes: with the day part's group, or at this medication's own time.
        var picking by remember { mutableStateOf<DayPart?>(null) }
        parts.filter { it in on }.forEach { p ->
            val own = settings.ownTime(s.id, p)
            val time = own ?: settings.partTime(p, dayParts)
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(context.partName(p), Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.AssistChip(
                    onClick = { picking = p },
                    label = {
                        if (own != null) Text(stringResource(R.string.remind_time_own, fmtMinutes(time)), fontWeight = FontWeight.Medium)
                        else Text(stringResource(R.string.remind_time_group, fmtMinutes(time)))
                    },
                )
                if (own != null) {
                    androidx.compose.material3.IconButton(onClick = { vm.setOwnTime(s.id, p, null) }, modifier = Modifier.size(36.dp)) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.Close,
                            stringResource(R.string.remind_time_back),
                            Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        picking?.let { p ->
            val t = settings.ownTime(s.id, p) ?: settings.partTime(p, dayParts)
            PickTimeDialog(t / 60, t % 60, onPicked = { h, m -> vm.setOwnTime(s.id, p, h * 60 + m) }, onDismiss = { picking = null })
        }
    }
}

/** The day parts a schedule uses (a course keeps its first parts; an ongoing one uses today's version). */
fun scheduleParts(s: Schedule): List<DayPart> = when (s.kind) {
    ScheduleKind.COURSE -> ScheduleEngine.partsOf(s.versions.minByOrNull { it.fromDate })
    ScheduleKind.ONGOING -> ScheduleEngine.partsOf(ScheduleEngine.versionFor(s, today()) ?: s.versions.maxByOrNull { it.fromDate })
}

/** The optional, dismissible course offer when a slot turned to "Slot not recorded". */
@Composable
fun AddSlotOffer(v: SlotView) {
    val vm = LocalAppViewModel.current
    val messages = LocalAppMessages.current
    val context = LocalContext.current
    AmberBox {
        Text(stringResource(R.string.offer_add_slot_text, v.slot.dayNumber, context.partName(v.slot.part)))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                vm.acceptAddSlotOffer(v)
                messages.show(context.getString(R.string.offer_added))
            }) { Text(stringResource(R.string.offer_add_slot)) }
            TextButton(onClick = { vm.dismissAddSlotOffer(v) }) { Text(stringResource(R.string.offer_dismiss)) }
        }
    }
}

// ---- Day-end review ----

@Composable
fun ReviewCard(items: List<SlotView>, onRecordLate: (SlotView) -> Unit) {
    val vm = LocalAppViewModel.current
    val messages = LocalAppMessages.current
    val context = LocalContext.current
    val unanswered = items.filter { it.state?.reviewed != true }
    // Skip or leave as not recorded on a schedule with a rotating note: ask whether it still moves on.
    var asking by remember { mutableStateOf<Pair<SlotView, Boolean>?>(null) }
    var recordingAll by remember { mutableStateOf(false) }
    val recordAt = rememberSlotRecorderAt()
    if (recordingAll) RecordAllDialog(unanswered, onRecord = { views, atFor -> recordAt(views, atFor) }, onDismiss = { recordingAll = false })
    asking?.let { (v, skip) ->
        if (skip) SkipDialog(
            onSkip = { r, l, u -> vm.skipSlot(v, r, l, u) },
            onDismiss = { asking = null },
            schedule = v.schedule,
        ) else LeaveNotRecordedDialog(v.schedule, onDone = { l, u -> vm.leaveNotRecorded(v, l, u) }, onDismiss = { asking = null })
    }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.review_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (unanswered.size >= 2) {
                    androidx.compose.material3.FilledTonalButton(onClick = { recordingAll = true }) { Text(stringResource(R.string.review_record_all)) }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = {
                        unanswered.forEach { vm.skipSlot(it, "") }
                        messages.show(context.resources.getQuantityString(R.plurals.review_skipped_n, unanswered.size, unanswered.size))
                    }) { Text(stringResource(R.string.review_skip_all)) }
                }
            }
            Text(stringResource(R.string.review_hint), style = MaterialTheme.typography.bodySmall)
            items.groupBy { it.slot.date }.forEach { (date, list) ->
                Text(context.fmtDayHeader(date), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                list.forEach { v ->
                    val med = vm.medication(v.schedule.medicationId)
                    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(
                            stringResource(
                                R.string.review_item,
                                vm.recipient(v.schedule.recipientId)?.name ?: "",
                                stringResource(R.string.home_line, vm.scheduleName(v.schedule), context.doseText(v.slot.dose, med?.unit ?: "")),
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        vm.slotNote(v).takeIf { it.isNotBlank() }?.let { NoteTag(it) }
                        Text(
                            stringResource(R.string.card_slot_line, context.partName(v.slot.part), stringResource(R.string.slot_not_recorded)),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalStatusColors.current.amber,
                        )
                        if (v.state?.reviewed == true) {
                            AddSlotOffer(v)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = {
                                    if (com.yuval.medtracker.data.ScheduleNotes.rotates(v.schedule)) asking = v to true else vm.skipSlot(v, "")
                                }) { Text(stringResource(R.string.review_skip)) }
                                if (med != null) TextButton(onClick = { onRecordLate(v) }) { Text(stringResource(R.string.review_record_late)) }
                                TextButton(onClick = {
                                    if (com.yuval.medtracker.data.ScheduleNotes.rotates(v.schedule)) asking = v to false else vm.leaveNotRecorded(v)
                                }) { Text(stringResource(R.string.review_leave)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The day-end review's Record all: every waiting dose, ticked, and the time each is recorded at,
 * either its usual reminder time or one clock time picked here, each on the day it was due
 * (never later than now).
 */
@Composable
fun RecordAllDialog(items: List<SlotView>, onRecord: (List<SlotView>, (SlotView) -> Long) -> Unit, onDismiss: () -> Unit) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    var unticked by remember { mutableStateOf(emptySet<String>()) }
    var picked by remember { mutableStateOf(false) }
    var hm by remember { mutableStateOf(java.time.LocalTime.now().withSecond(0).withNano(0)) }
    var showTime by remember { mutableStateOf(false) }
    val chosen = items.filter { it.slot.key !in unticked }
    if (showTime) PickTimeDialog(hm.hour, hm.minute, onPicked = { h, m -> hm = java.time.LocalTime.of(h, m); picked = true }, onDismiss = { showTime = false })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.review_record_all)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.review_all_doses), style = MaterialTheme.typography.titleSmall)
                items.forEach { v ->
                    val med = vm.medication(v.schedule.medicationId)
                    val on = v.slot.key !in unticked
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { unticked = if (on) unticked + v.slot.key else unticked - v.slot.key },
                    ) {
                        androidx.compose.material3.Checkbox(on, { unticked = if (on) unticked + v.slot.key else unticked - v.slot.key })
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(
                                R.string.review_item,
                                vm.recipient(v.schedule.recipientId)?.name ?: "",
                                stringResource(R.string.home_line, vm.scheduleName(v.schedule), context.doseText(v.slot.dose, med?.unit ?: "")),
                            ))
                            vm.slotNote(v).takeIf { it.isNotBlank() }?.let { NoteTag(it) }
                            Text(
                                stringResource(R.string.review_item, context.fmtDayHeader(v.slot.date), context.partName(v.slot.part)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(stringResource(R.string.review_all_time), style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { picked = false }) {
                    androidx.compose.material3.RadioButton(!picked, { picked = false })
                    Column {
                        Text(stringResource(R.string.review_all_usual))
                        val usual = chosen.distinctBy { it.slot.part to fmtClock(it.slot.reminderAt) }
                            .joinToString(", ") { context.partName(it.slot.part) + " " + fmtClock(it.slot.reminderAt) }
                        if (usual.isNotBlank()) Text(usual, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { picked = true }) {
                    androidx.compose.material3.RadioButton(picked, { picked = true })
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.review_all_pick))
                        Text(stringResource(R.string.review_all_pick_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (picked) OutlinedButton(onClick = { showTime = true }) { Text("%02d:%02d".format(hm.hour, hm.minute)) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty(), onClick = {
                val now = System.currentTimeMillis()
                val time = hm
                onRecord(chosen) { v ->
                    val at = if (picked) v.slot.date.atTime(time).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    else v.slot.reminderAt
                    minOf(at, now)
                }
                onDismiss()
            }) { Text(stringResource(R.string.review_all_record_n, chosen.size)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// ---- Slot actions ----

@Composable
fun SkipDialog(onSkip: (String, Boolean, Boolean) -> Unit, onDismiss: () -> Unit, schedule: com.yuval.medtracker.data.Schedule? = null) {
    var reason by remember { mutableStateOf("") }
    var advLoc by remember { mutableStateOf(false) }
    var advUse by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skip_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.skip_body))
                OutlinedTextField(reason, { reason = it }, label = { Text(stringResource(R.string.skip_reason)) }, modifier = Modifier.fillMaxWidth())
                if (schedule != null) NoteAdvanceChecks(schedule, advLoc, advUse, { advLoc = it }, { advUse = it })
            }
        },
        confirmButton = { TextButton(onClick = { onSkip(reason, advLoc, advUse); onDismiss() }) { Text(stringResource(R.string.action_skip_slot)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * For a skipped or missed dose of a schedule with a rotating note: whether the location and the
 * use count still move on. Each line only shows if the schedule uses it; both start unticked.
 */
@Composable
fun NoteAdvanceChecks(
    s: com.yuval.medtracker.data.Schedule,
    advLoc: Boolean,
    advUse: Boolean,
    onLoc: (Boolean) -> Unit,
    onUse: (Boolean) -> Unit,
) {
    val vm = LocalAppViewModel.current
    val n = vm.noteNext(s)
    val after = com.yuval.medtracker.data.ScheduleNotes.step(s, n)
    if (s.noteLocations.size >= 2) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onLoc(!advLoc) }) {
            androidx.compose.material3.Checkbox(advLoc, onLoc)
            Text(stringResource(R.string.note_move_loc, s.noteLocations[n.loc], s.noteLocations[after.loc]))
        }
    }
    if (s.noteUses >= 2) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onUse(!advUse) }) {
            androidx.compose.material3.Checkbox(advUse, onUse)
            Text(stringResource(R.string.note_move_use, "#${n.use + 1}", "#${after.use + 1}"))
        }
    }
}

/** "Leave as not recorded" on a schedule with a rotating note: asks whether the note still moves on. */
@Composable
fun LeaveNotRecordedDialog(s: com.yuval.medtracker.data.Schedule, onDone: (Boolean, Boolean) -> Unit, onDismiss: () -> Unit) {
    var advLoc by remember { mutableStateOf(false) }
    var advUse by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.review_leave)) },
        text = { Column { NoteAdvanceChecks(s, advLoc, advUse, { advLoc = it }, { advUse = it }) } },
        confirmButton = { TextButton(onClick = { onDone(advLoc, advUse); onDismiss() }) { Text(stringResource(R.string.record_dose_done)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Record's Change for the schedule note: a different place or use for just this dose. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteChangeDialog(
    s: com.yuval.medtracker.data.Schedule,
    current: com.yuval.medtracker.data.ScheduleNotes.Pos,
    onPick: (com.yuval.medtracker.data.ScheduleNotes.Pos) -> Unit,
    onDismiss: () -> Unit,
) {
    var loc by remember { mutableStateOf(current.loc) }
    var use by remember { mutableStateOf(current.use) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.note_change_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.note_change_hint), style = MaterialTheme.typography.bodySmall)
                if (s.noteUses > 0) {
                    Text(stringResource(R.string.note_uses), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (0 until s.noteUses).forEach { i -> FilterChip(i == use, { use = i }, label = { Text("#${i + 1}") }) }
                    }
                }
                if (s.noteLocations.isNotEmpty()) {
                    Text(stringResource(R.string.note_location), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        s.noteLocations.forEachIndexed { i, l -> FilterChip(i == loc, { loc = i }, label = { Text(l) }) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(com.yuval.medtracker.data.ScheduleNotes.Pos(loc, use)); onDismiss() }) { Text(stringResource(R.string.record_dose_done)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** What can be done with one slot: record (now or with details), skip, undo a skip, open its entry. */
@Composable
fun SlotActionsDialog(
    v: SlotView,
    onDismiss: () -> Unit,
    onRecordNow: () -> Unit,
    onRecordDetails: () -> Unit,
    onOpenEntry: (String) -> Unit,
) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val messages = LocalAppMessages.current
    var skipping by remember { mutableStateOf(false) }
    val med = vm.medication(v.schedule.medicationId)
    if (skipping) {
        SkipDialog(
            onSkip = { r, l, u -> vm.skipSlot(v, r, l, u); messages.show(context.getString(R.string.slot_skipped_msg)) },
            onDismiss = { skipping = false; onDismiss() },
            schedule = v.schedule,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DoseLead(med, v.slot.dose.amount, v.slot.dose.unit, keepSpace = false, box = 26.dp)
                Text(stringResource(R.string.home_line, vm.scheduleName(v.schedule), context.doseText(v.slot.dose, med?.unit ?: "")))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.slot_long_label, vm.recipient(v.schedule.recipientId)?.name ?: "", context.partName(v.slot.part), fmtShortDay(v.slot.date)))
                Text(
                    stringResource(R.string.slot_window_reminder, fmtClock(v.slot.windowStart), fmtClock(v.slot.windowEnd), fmtClock(v.slot.reminderAt)),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(context.slotStatusText(v, vm::nameOf), fontWeight = FontWeight.Medium)
                if (v.status == SlotStatus.NOT_RECORDED && offerPending(v)) AddSlotOffer(v)
                Spacer(Modifier.height(4.dp))
                if (v.recordable() && med != null) {
                    Button(onClick = { onDismiss(); onRecordNow() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_record)) }
                    OutlinedButton(onClick = { onDismiss(); onRecordDetails() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_record_details)) }
                    OutlinedButton(onClick = { skipping = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_skip_slot)) }
                }
                if (v.status == SlotStatus.SKIPPED) {
                    OutlinedButton(onClick = { vm.unskipSlot(v); onDismiss() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_undo_skip)) }
                }
                if (v.admin != null) {
                    OutlinedButton(onClick = { onDismiss(); onOpenEntry(v.admin.id) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_open_entry)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Choose which slot an entry belongs to, or none. */
@Composable
fun SlotPickerDialog(
    title: String,
    body: String?,
    options: List<SlotView>,
    selected: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                body?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                options.forEach { v ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(v.slot.key) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(selected = selected == v.slot.key, onClick = { onPick(v.slot.key) })
                        Column {
                            Text(context.slotLongLabel(vm, v.slot.key) ?: "")
                            Text(context.slotStatusText(v, vm::nameOf), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { onPick(null) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.RadioButton(selected = selected == null, onClick = { onPick(null) })
                    Text(stringResource(R.string.slot_option_none))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Day labels for grids: D1, D2… for courses. */
fun courseDayLabel(context: android.content.Context, s: Schedule, d: LocalDate): String =
    context.getString(R.string.grid_day, ChronoUnit.DAYS.between(s.startDate, d).toInt() + 1)
