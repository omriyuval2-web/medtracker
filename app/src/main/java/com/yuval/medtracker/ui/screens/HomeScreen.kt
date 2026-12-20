package com.yuval.medtracker.ui.screens

import com.yuval.medtracker.ui.MedName

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RuleEngine
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.data.SlotStatus
import com.yuval.medtracker.data.waiting
import com.yuval.medtracker.data.SlotView
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.KindIcon
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.ReviewCard
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.ScheduleSummaryCard
import com.yuval.medtracker.ui.SlotActionsDialog
import com.yuval.medtracker.ui.StatusLine
import com.yuval.medtracker.ui.todayGroups
import com.yuval.medtracker.ui.chipOrder
import com.yuval.medtracker.ui.effectiveStatus
import com.yuval.medtracker.ui.fmtAge
import com.yuval.medtracker.ui.fmtDuration
import com.yuval.medtracker.ui.fmtIsoDate
import com.yuval.medtracker.ui.fmtTime
import com.yuval.medtracker.ui.isPipped
import com.yuval.medtracker.ui.rememberNow
import com.yuval.medtracker.ui.rememberSlotRecorder
import com.yuval.medtracker.ui.reviewItems
import com.yuval.medtracker.ui.saveRecipientOrder
import com.yuval.medtracker.ui.theme.LocalStatusColors
import com.yuval.medtracker.ui.todaySlots
import com.yuval.medtracker.ui.todayUnslotted
import com.yuval.medtracker.ui.minuteOfDay

@Composable
fun HomeScreen(nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val household by vm.household.collectAsStateWithLifecycle()
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val medications by vm.medications.collectAsStateWithLifecycle()
    val types by vm.types.collectAsStateWithLifecycle()
    val relationships by vm.relationships.collectAsStateWithLifecycle()
    val admins by vm.administrations.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val selectedId by vm.selectedRecipientId.collectAsStateWithLifecycle()
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    val dayParts by vm.dayParts.collectAsStateWithLifecycle()
    val slotStates by vm.slotStates.collectAsStateWithLifecycle()
    vm.dayParts.collectAsStateWithLifecycle().value
    val now = rememberNow()
    val flash = com.yuval.medtracker.ui.rememberTodayFlash()
    val recordSlots = rememberSlotRecorder { flash.start(it) }
    var actionsFor by remember { mutableStateOf<SlotView?>(null) }
    /** The Today line whose schedule grid is open (one at a time). */
    var expandedKey by remember { mutableStateOf<String?>(null) }

    val shown = recipients.filter { !it.archived }
    val pipped = shown.filter { vm.isPipped(it.id, now, admins, slotStates) }.map { it.id }.toSet()
    // Uses this member's saved order (members is collected above, so it updates when it syncs).
    val active = vm.chipOrder(shown, pipped, members, now)
    val selected = active.firstOrNull { it.id == selectedId } ?: active.firstOrNull()
    LaunchedEffect(selected?.id) {
        if (selected != null && selected.id != selectedId) vm.selectRecipient(selected.id)
        expandedKey = null
    }

    AppScreen(
        title = household?.name ?: stringResource(R.string.nav_home),
        nav = nav,
        currentTab = Routes.HOME,
        floatingActionButton = {
            if (active.isNotEmpty()) {
                ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.record(selected?.id)) }) {
                    Text(stringResource(R.string.home_record))
                }
            }
        },
    ) { padding ->
        if (active.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.home_no_recipients))
                Button(onClick = { nav.navigate(Routes.recipient(null)) }) { Text(stringResource(R.string.home_add_recipient)) }
            }
            return@AppScreen
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            item(key = "update") { com.yuval.medtracker.ui.UpdateBanner(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            item {
                ReorderableChips(
                    items = active,
                    selectedId = selected?.id,
                    pipped = pipped,
                    onSelect = { vm.selectRecipient(it) },
                    onReorder = { vm.saveRecipientOrder(it, asDefault = pipped.isEmpty()) },
                )
                if (active.size > 1) {
                    Text(
                        stringResource(R.string.home_reorder_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
                    )
                }
            }

            // Day-end review: unrecorded slots for every recipient, answered once for everyone.
            val review = vm.reviewItems(now, admins, slotStates)
            if (review.isNotEmpty()) {
                item(key = "review") {
                    ReviewCard(review) { v ->
                        nav.navigate(Routes.record(v.schedule.recipientId, v.schedule.medicationId, v.slot.key, v.slot.reminderAt))
                    }
                }
            }

            if (selected != null) {
                item {
                    SelectedRecipientHeader(
                        selected,
                        onRecord = { nav.navigate(Routes.record(selected.id)) },
                        onSchedule = { nav.navigate(Routes.scheduleEdit(recipientId = selected.id)) },
                    )
                }

                // Today: this recipient's slots and every other dose given today, grouped by day part.
                val todays = vm.todaySlots(selected.id, now, admins, slotStates)
                val extras = vm.todayUnslotted(selected.id, now, admins, todays).groupBy { dayParts.partAt(minuteOfDay(it.givenAt)) }
                if (todays.isNotEmpty() || extras.isNotEmpty()) {
                    item { HomeSectionTitle(stringResource(R.string.home_today_title)) }
                    // Two or more groups due: record them all at once; with overdue doses too, an amber button for those as well.
                    val dueNow = todays.filter { it.waiting() && it.status == SlotStatus.DUE }
                    val overdue = todays.filter { it.waiting() && it.status == SlotStatus.NOT_RECORDED }
                    val dueGroups = dueNow.map { it.slot.part }.distinct().size
                    if (dueNow.isNotEmpty() && (overdue.isNotEmpty() || dueGroups >= 2)) {
                        item(key = "recordAll") {
                            androidx.compose.foundation.layout.Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                            ) {
                                if (overdue.isNotEmpty()) {
                                    Button(
                                        onClick = { recordSlots(dueNow + overdue) },
                                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                            containerColor = com.yuval.medtracker.ui.todayPalette().missed,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text(stringResource(R.string.home_record_all_overdue, dueNow.size + overdue.size)) }
                                }
                                if (dueGroups >= 2) {
                                    Button(onClick = { recordSlots(dueNow) }, modifier = Modifier.fillMaxWidth()) {
                                        Text(stringResource(R.string.home_record_all_due, dueNow.size))
                                    }
                                }
                            }
                        }
                    }
                    todayGroups(
                        todays,
                        flash,
                        onRecord = recordSlots,
                        onOpen = { actionsFor = it },
                        expandedKey = expandedKey,
                        onExpand = { expandedKey = it },
                        extras = extras,
                        onOpenEntry = { nav.navigate(Routes.entry(it.id)) },
                    )
                }

                val mine = schedules.filter {
                    it.recipientId == selected.id && vm.effectiveStatus(it, now, admins, slotStates) != ScheduleStatus.ENDED
                }
                if (mine.isNotEmpty()) {
                    item { HomeSectionTitle(stringResource(R.string.home_schedules_title)) }
                    items(mine, key = { "s" + it.id }) { sch -> ScheduleSummaryCard(sch, now) { nav.navigate(Routes.schedule(sch.id)) } }
                }

                val weekAgo = now - 7L * 24 * 3600_000
                val recentByMed = admins
                    .filter { it.recipientId == selected.id && !it.deleted && it.givenAt >= weekAgo && it.givenAt <= now }
                    .groupBy { it.medicationId }
                    .mapValues { (_, list) -> list.maxBy { it.givenAt } }
                    .values.sortedByDescending { it.givenAt }

                item { HomeSectionTitle(stringResource(R.string.home_recent_title)) }
                if (recentByMed.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.home_nothing_recent, selected.name),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                items(recentByMed, key = { it.id }) { last ->
                    val med = medications.firstOrNull { it.id == last.medicationId }
                    val nextClear = med?.let {
                        RuleEngine.nextClearTime(it, vm.relatedTo(it.id, relationships), vm.adminsFor(selected.id, admins), now)
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clickable { nav.navigate(Routes.record(selected.id, last.medicationId)) },
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MedName(med, med?.name ?: last.medicationName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(
                                    R.string.home_last_recorded,
                                    context.fmtTime(last.givenAt),
                                    members.firstOrNull { it.uid == last.recordedByUid }?.name ?: last.recordedByName,
                                    context.fmtDuration(now - last.givenAt),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (nextClear != null) {
                                StatusLine(stringResource(R.string.status_next_clear, context.fmtTime(nextClear)), violated = true)
                            } else {
                                StatusLine(stringResource(R.string.status_clear_now), violated = false)
                            }
                        }
                    }
                }

                // Just for you: this member's own choices for this recipient.
                item(key = "forme_title") { HomeSectionTitle(stringResource(R.string.forme_title)) }
                item(key = "forme") {
                    androidx.compose.material3.Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        com.yuval.medtracker.ui.ReviewForMeSwitch(selected, Modifier.padding(horizontal = 12.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    actionsFor?.let { v ->
        SlotActionsDialog(
            v = v,
            onDismiss = { actionsFor = null },
            onRecordNow = { recordSlots(listOf(v)) },
            onRecordDetails = {
                nav.navigate(
                    Routes.record(v.schedule.recipientId, v.schedule.medicationId, v.slot.key, if (v.status == SlotStatus.NOT_RECORDED) v.slot.reminderAt else null),
                )
            },
            onOpenEntry = { nav.navigate(Routes.entry(it)) },
        )
    }
}

@Composable
private fun HomeSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun RecipientChip(r: Recipient, selected: Boolean, pip: Boolean, dragging: Boolean) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        shadowElevation = if (dragging) 6.dp else 0.dp,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RecipientAvatar(r, size = 32)
            Spacer(Modifier.width(8.dp))
            Text(r.name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            if (pip) {
                val cd = stringResource(R.string.home_pip_cd)
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(10.dp)
                        .background(LocalStatusColors.current.amber, CircleShape)
                        .semantics { contentDescription = cd },
                )
            }
        }
    }
}

/**
 * Recipient chips. Tap to select; long-press and drag to reorder. The new order is saved for this
 * member when the drag ends.
 */
@Composable
internal fun ReorderableChips(
    items: List<Recipient>,
    selectedId: String?,
    pipped: Set<String>,
    onSelect: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val ids = items.map { it.id }
    // The gesture handlers outlive recompositions, so they read the latest callbacks through these.
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnReorder by rememberUpdatedState(onReorder)
    var working by remember { mutableStateOf(ids) }
    val byId = items.associateBy { it.id }
    var draggingId by remember { mutableStateOf<String?>(null) }
    // Follow order changes from elsewhere (pips, the saved order syncing), but never mid-drag.
    // Keyed on ids only, so a finished drag keeps its order until the save comes back.
    LaunchedEffect(ids) { if (draggingId == null && working != ids) working = ids }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val bounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    var startOrder by remember { mutableStateOf<List<String>>(emptyList()) }

    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (working.filter { it in byId } + ids.filter { it !in working }).forEach { id ->
            val r = byId.getValue(id)
            key(id) {
                val isDragging = draggingId == id
                Box(
                    Modifier
                        .onGloballyPositioned { bounds[id] = it.positionInParent().x to it.size.width.toFloat() }
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer { translationX = if (isDragging) dragOffset else 0f }
                        .pointerInput(id) { detectTapGestures(onTap = { currentOnSelect(id) }) }
                        .pointerInput(id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = id
                                    dragOffset = 0f
                                    startOrder = working
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.x
                                    moveIfCrossed(id, working, bounds, dragOffset)?.let { (newOrder, shift) ->
                                        working = newOrder
                                        dragOffset -= shift
                                    }
                                },
                                onDragEnd = {
                                    draggingId = null
                                    dragOffset = 0f
                                    if (working != startOrder) currentOnReorder(working)
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffset = 0f
                                },
                            )
                        },
                ) {
                    RecipientChip(r, selected = id == selectedId, pip = id in pipped, dragging = isDragging)
                }
            }
        }
    }
}

/**
 * When the dragged chip's centre passes a neighbour's centre, swaps them. Returns the new order and
 * how far the dragged chip's resting place moved (to keep it under the finger), or null.
 */
private fun moveIfCrossed(
    id: String,
    order: List<String>,
    bounds: MutableMap<String, Pair<Float, Float>>,
    dragOffset: Float,
): Pair<List<String>, Float>? {
    val idx = order.indexOf(id)
    val (left, width) = bounds[id] ?: return null
    val center = left + width / 2 + dragOffset
    if (idx < order.lastIndex) {
        val next = order[idx + 1]
        val (nl, nw) = bounds[next] ?: return null
        if (center > nl + nw / 2) {
            val gap = nl - (left + width)
            bounds[next] = left to nw
            bounds[id] = (left + nw + gap) to width
            return order.toMutableList().apply { add(idx + 1, removeAt(idx)) } to (nw + gap)
        }
    }
    if (idx > 0) {
        val prev = order[idx - 1]
        val (pl, pw) = bounds[prev] ?: return null
        if (center < pl + pw / 2) {
            val gap = left - (pl + pw)
            bounds[id] = pl to width
            bounds[prev] = (pl + width + gap) to pw
            return order.toMutableList().apply { add(idx - 1, removeAt(idx)) } to (pl - left)
        }
    }
    return null
}

@Composable
private fun SelectedRecipientHeader(r: Recipient, onRecord: () -> Unit, onSchedule: () -> Unit) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RecipientAvatar(r, size = 48)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(6.dp))
                    KindIcon(r.kind, modifier = Modifier.size(18.dp))
                }
                context.fmtAge(r.dateOfBirth)?.let {
                    Text(stringResource(R.string.recipient_age, it), style = MaterialTheme.typography.bodySmall)
                }
                r.weight?.takeIf { it.isNotBlank() }?.let { w ->
                    val date = fmtIsoDate(r.weightUpdated)
                    Text(
                        if (date != null) stringResource(R.string.recipient_weight_with_date, w, date)
                        else stringResource(R.string.recipient_weight, w),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onRecord, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.home_record_for, r.name))
            }
            OutlinedButton(onClick = onSchedule) { Text(stringResource(R.string.home_add_schedule)) }
        }
    }
}
