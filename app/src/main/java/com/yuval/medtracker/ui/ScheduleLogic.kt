package com.yuval.medtracker.ui

import com.yuval.medtracker.data.noteFields
import android.content.Context
import com.google.firebase.firestore.FieldValue
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.data.ChipOrder
import com.yuval.medtracker.data.reviews
import com.yuval.medtracker.data.DayPart
import com.yuval.medtracker.data.DayPartSettings
import com.yuval.medtracker.data.EditFields
import com.yuval.medtracker.data.FieldChange
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Member
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RuleEngine
import com.yuval.medtracker.data.Schedule
import com.yuval.medtracker.data.ScheduleDose
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.ScheduleKind
import com.yuval.medtracker.data.SchedulePause
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.data.ScheduleVersion
import com.yuval.medtracker.data.SlotState
import com.yuval.medtracker.data.SlotStatus
import com.yuval.medtracker.data.SlotView
import com.yuval.medtracker.data.toMap
import java.time.LocalDate
import java.time.ZoneId

// Schedule helpers shared by Home, the schedule screens, Record, History and Entry detail.

private val zone: ZoneId get() = ZoneId.systemDefault()

fun today(now: Long = System.currentTimeMillis()): LocalDate = ScheduleEngine.localDate(now, zone)

/** Slots of [s] dated [from]..[to], with their state at [now]. */
fun AppViewModel.slotViews(
    s: Schedule,
    from: LocalDate,
    to: LocalDate,
    now: Long,
    admins: List<Administration> = administrations.value,
    states: Map<String, SlotState> = slotStates.value,
): List<SlotView> {
    val rec = ScheduleEngine.recordedSlots(admins)
    return ScheduleEngine.slots(s, dayParts.value, from, to, rec.keys, zone).map { ScheduleEngine.view(it, s, now, rec, states) }
}

/** Every slot of a course, with its state at [now]. */
fun AppViewModel.courseViews(
    s: Schedule,
    now: Long,
    admins: List<Administration> = administrations.value,
    states: Map<String, SlotState> = slotStates.value,
): List<SlotView> {
    val rec = ScheduleEngine.recordedSlots(admins)
    return ScheduleEngine.courseSlots(s, dayParts.value, rec.keys, zone).map { ScheduleEngine.view(it, s, now, rec, states) }
}

fun AppViewModel.effectiveStatus(
    s: Schedule,
    now: Long,
    admins: List<Administration> = administrations.value,
    states: Map<String, SlotState> = slotStates.value,
): ScheduleStatus = ScheduleEngine.effectiveStatus(s, if (s.kind == ScheduleKind.COURSE) courseViews(s, now, admins, states) else null)

fun AppViewModel.activeOrPausedSchedules(now: Long, filter: (Schedule) -> Boolean): List<Schedule> =
    schedules.value.filter { filter(it) && effectiveStatus(it, now) != ScheduleStatus.ENDED }

/** A recipient's slots for today, in day-part order (Morning, Once a day, Midday, Evening). */
fun AppViewModel.todaySlots(
    recipientId: String,
    now: Long,
    admins: List<Administration> = administrations.value,
    states: Map<String, SlotState> = slotStates.value,
): List<SlotView> {
    val d = today(now)
    return schedules.value.filter { it.recipientId == recipientId }
        .flatMap { slotViews(it, d, d, now, admins, states) }
        .sortedWith(compareBy({ it.slot.part.ordinal }, { it.slot.windowStart }, { scheduleName(it.schedule).lowercase() }))
}

/** Today's doses for a recipient that don't fill one of today's slots (no schedule, or an extra dose), by time. */
fun AppViewModel.todayUnslotted(
    recipientId: String,
    now: Long,
    admins: List<Administration>,
    views: List<SlotView>,
): List<Administration> {
    val d = today(now)
    val shown = views.mapNotNull { it.admin?.id }.toSet()
    return admins.filter {
        it.recipientId == recipientId && !it.deleted && it.id !in shown && ScheduleEngine.localDate(it.givenAt, zone) == d
    }.sortedBy { it.givenAt }
}

/** Minutes after midnight, local time. */
fun minuteOfDay(ms: Long): Int = java.time.Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }

/** Amber pip: a slot due now, or one whose window closed unrecorded (skipped counts as done). */
fun AppViewModel.isPipped(
    recipientId: String,
    now: Long,
    admins: List<Administration> = administrations.value,
    states: Map<String, SlotState> = slotStates.value,
): Boolean = todaySlots(recipientId, now, admins, states).any {
    it.status == SlotStatus.DUE || (it.status == SlotStatus.NOT_RECORDED && it.state?.reviewed != true)
}

/**
 * Chip order on Home.
 *  - Normally: pipped recipients first, then the rest, each group in this member's default order.
 *  - After a drag today: exactly today's dragged order, until midnight.
 * Recipients not in a saved order yet go after the others, by name.
 * [members] is passed in so the screen re-sorts as soon as a saved order syncs.
 */
fun AppViewModel.chipOrder(active: List<Recipient>, pipped: Set<String>, members: List<Member>, now: Long): List<Recipient> {
    val me = members.firstOrNull { it.uid == myUid() }
    val byName = active.sortedBy { it.name.lowercase() }
    val dayOrder = if (me?.orderDate == today(now).toString()) me.dayOrder else emptyList()
    val ids = ChipOrder.sort(byName.map { it.id }, pipped, me?.recipientOrder.orEmpty(), dayOrder)
    val byId = active.associateBy { it.id }
    return ids.map { byId.getValue(it) }
}

/** Saves a dragged order for today; a drag made while no chip has a pip also sets the default order. */
fun AppViewModel.saveRecipientOrder(ids: List<String>, asDefault: Boolean) {
    val hid = household.value?.id ?: return
    repo.saveRecipientOrder(hid, myUid(), ids, today().toString(), asDefault)
}

/**
 * Day-end review: unrecorded slots of yesterday, and of today once the last window has closed,
 * that nobody has answered yet. Course slots left as not recorded stay until their add-a-slot
 * offer is answered.
 */
fun AppViewModel.reviewItems(
    now: Long,
    admins: List<Administration> = administrations.value,
    states: Map<String, SlotState> = slotStates.value,
): List<SlotView> {
    val d = today(now)
    // Starts at this member's own review time (default 22:00).
    val reviewTime = myNotificationSettings.value.reviewTime
    val todayClosed = now >= d.atStartOfDay().plusMinutes(reviewTime.toLong()).atZone(zone).toInstant().toEpochMilli()
    val dates = listOfNotNull(d.minusDays(1), d.takeIf { todayClosed })
    // Only the recipients this member keeps in their review.
    val mine = myNotificationSettings.value
    val shown = recipients.value.filter { !it.archived && mine.reviews(it.id) }.map { it.id }.toSet()
    return schedules.value.filter { it.recipientId in shown }
        .flatMap { s -> dates.flatMap { day -> slotViews(s, day, day, now, admins, states) } }
        .filter { v ->
            v.status == SlotStatus.NOT_RECORDED &&
                (v.state?.reviewed != true || offerPending(v))
        }
        .sortedWith(compareBy({ it.slot.date }, { recipient(it.schedule.recipientId)?.name?.lowercase() }, { it.slot.part.ordinal }))
}

/** A course slot that was not recorded and whose add-a-slot offer hasn't been answered. */
fun offerPending(v: SlotView): Boolean =
    v.schedule.kind == ScheduleKind.COURSE && v.schedule.status != ScheduleStatus.ENDED &&
        v.status == SlotStatus.NOT_RECORDED && v.state?.offerHandled != true

fun AppViewModel.scheduleName(s: Schedule): String = medication(s.medicationId)?.name ?: s.medicationName

/** Slots an entry for this recipient and medication could fill: that day's and the day before's, not recorded or skipped. */
fun AppViewModel.linkCandidates(recipientId: String, medicationId: String, at: Long, excludeAdminId: String? = null): List<SlotView> {
    val d = today(at)
    val admins = administrations.value.filter { it.id != excludeAdminId }
    val now = System.currentTimeMillis()
    return schedules.value.filter { it.recipientId == recipientId && it.medicationId == medicationId }
        .flatMap { slotViews(it, d.minusDays(1), d, now, admins) }
        .filter { it.status != SlotStatus.RECORDED && it.status != SlotStatus.SKIPPED }
        .sortedBy { it.slot.windowStart }
}

/** The open slot an entry links to automatically: one whose window contains [at]. */
fun AppViewModel.dueSlotFor(recipientId: String, medicationId: String, at: Long, excludeAdminId: String? = null): SlotView? =
    linkCandidates(recipientId, medicationId, at, excludeAdminId).firstOrNull { at >= it.slot.windowStart && at < it.slot.windowEnd }

fun AppViewModel.slotView(key: String?, now: Long = System.currentTimeMillis()): SlotView? {
    val p = ScheduleEngine.parseKey(key) ?: return null
    val s = schedules.value.firstOrNull { it.id == p.scheduleId } ?: return null
    return slotViews(s, p.date, p.date, now).firstOrNull { it.slot.part == p.part }
}

// ---- Recording scheduled doses (one-tap Record and Record group) ----

data class PlannedRecord(val view: SlotView, val medication: Medication, val admin: Administration, val violated: List<RuleEngine.RuleLine>)

/** The scheduled dose of each slot at [at], with the set rules each would violate (counting the others in the group). */
fun AppViewModel.planSlotRecords(views: List<SlotView>, at: Long): List<PlannedRecord> = planSlotRecords(views) { at }

/** Like [planSlotRecords], with each slot recorded at its own time ([atFor]). */
fun AppViewModel.planSlotRecords(views: List<SlotView>, atFor: (SlotView) -> Long): List<PlannedRecord> {
    val planned = mutableListOf<Administration>()
    return views.mapNotNull { v ->
        val med = medication(v.schedule.medicationId) ?: return@mapNotNull null
        val rid = v.schedule.recipientId
        val at = atFor(v)
        val lines = RuleEngine.evaluate(med, relatedTo(med.id), adminsFor(rid) + planned.filter { it.recipientId == rid }, at)
            .filter { it.violated }
        val admin = Administration(
            id = repo.newId(household.value?.id ?: return@mapNotNull null, "administrations"),
            recipientId = rid,
            medicationId = med.id,
            medicationName = med.name,
            typeId = med.typeId,
            amount = v.slot.dose.amount,
            unit = v.slot.dose.unit.ifBlank { med.unit },
            givenAt = at,
            givenByUid = myUid(),
            givenByName = myName(),
            recordedByUid = myUid(),
            recordedByName = myName(),
            recordedAt = System.currentTimeMillis(),
            note = "",
            temperature = null,
            violations = lines.map { it.toSnapshot() },
            recordedAnyway = lines.isNotEmpty(),
            deleted = false,
            edits = emptyList(),
            slotKey = v.slot.key,
        )
        val noted = com.yuval.medtracker.data.ScheduleNotes.stamp(admin, v.schedule, administrations.value + planned, stateList())
        planned += noted
        PlannedRecord(v, med, noted, lines)
    }
}

fun AppViewModel.commitPlanned(plan: List<PlannedRecord>): List<String> = plan.mapNotNull { addAdministration(it.admin) }

// ---- Schedule and slot writes ----

private inline fun AppViewModel.hid(block: (String) -> Unit) { household.value?.id?.let(block) }

fun AppViewModel.saveSchedule(s: Schedule): String? = household.value?.id?.let { repo.saveSchedule(it, s) }

fun AppViewModel.pauseSchedule(s: Schedule) = hid {
    repo.updateSchedule(it, s.id, mapOf(
        "status" to ScheduleStatus.PAUSED.name,
        "pauses" to (s.pauses + SchedulePause(System.currentTimeMillis(), null)).map { p -> p.toMap() },
    ))
}

fun AppViewModel.resumeSchedule(s: Schedule) = hid {
    val now = System.currentTimeMillis()
    repo.updateSchedule(it, s.id, mapOf(
        "status" to ScheduleStatus.ACTIVE.name,
        "pauses" to s.pauses.map { p -> if (p.to == null) p.copy(to = now) else p }.map { p -> p.toMap() },
    ))
}

fun AppViewModel.endSchedule(s: Schedule) = hid {
    repo.updateSchedule(it, s.id, mapOf("status" to ScheduleStatus.ENDED.name, "endedAt" to System.currentTimeMillis()))
}

fun AppViewModel.extendCourse(s: Schedule, days: Int) = hid {
    repo.updateSchedule(it, s.id, mapOf("days" to FieldValue.increment(days.toLong())))
}

/** Doses (and, for ongoing schedules, day parts) from [from] on. Earlier days keep what they had. */
fun AppViewModel.editScheduleFrom(s: Schedule, from: LocalDate, doses: Map<DayPart, ScheduleDose>) = hid {
    val versions = (s.versions.filter { v -> v.fromDate.isBefore(from) } + ScheduleVersion(from, doses)).sortedBy { v -> v.fromDate }
    repo.updateSchedule(it, s.id, mapOf(
        "versions" to versions.map { v -> v.toMap() },
        "medicationName" to scheduleName(s),
    ))
}

private fun AppViewModel.setSlot(v: SlotView, fields: Map<String, Any?>) = hid {
    repo.setSlotState(it, v.slot.key, v.schedule.id, v.schedule.recipientId, fields + mapOf("byName" to myName(), "at" to System.currentTimeMillis()))
}

/** Skips a dose; [advanceLoc] / [advanceUse]: the schedule note still moves on to the next place / use. */
fun AppViewModel.skipSlot(v: SlotView, reason: String, advanceLoc: Boolean = false, advanceUse: Boolean = false) =
    setSlot(v, mapOf("skipped" to true, "reason" to reason.trim(), "advanceLoc" to advanceLoc, "advanceUse" to advanceUse))
fun AppViewModel.unskipSlot(v: SlotView) = setSlot(v, mapOf("skipped" to false, "reason" to "", "advanceLoc" to false, "advanceUse" to false))
fun AppViewModel.leaveNotRecorded(v: SlotView, advanceLoc: Boolean = false, advanceUse: Boolean = false) =
    setSlot(v, mapOf("reviewed" to true, "advanceLoc" to advanceLoc, "advanceUse" to advanceUse))

// ---- Schedule notes ----

private fun AppViewModel.stateList() = slotStates.value.values.toList()

/** Where the rotating note stands for the next dose of [s]. */
fun AppViewModel.noteNext(s: Schedule): com.yuval.medtracker.data.ScheduleNotes.Pos = com.yuval.medtracker.data.ScheduleNotes.next(s, administrations.value, stateList())

/** What the next dose of [s] shows as its note ("with food · #2 right"), or blank. */
fun AppViewModel.nextNote(s: Schedule): String = com.yuval.medtracker.data.ScheduleNotes.nextLabel(s, administrations.value, stateList())

/** The note a recorded dose used, or blank. */
fun AppViewModel.adminNote(a: Administration): String = com.yuval.medtracker.data.ScheduleNotes.labelOf(a, schedules.value, administrations.value, stateList())

/** The note a slot shows: what its recorded dose used, the next one while it's still to give, or just the fixed note. */
fun AppViewModel.slotNote(v: SlotView): String = when {
    v.admin != null -> adminNote(v.admin)
    v.status == SlotStatus.SKIPPED || v.state?.reviewed == true -> v.schedule.fixedNote.trim()
    else -> nextNote(v.schedule)
}

/** Saves only the schedule's note settings. */
fun AppViewModel.saveScheduleNote(s: Schedule) = hid { repo.updateSchedule(it, s.id, s.noteFields()) }
fun AppViewModel.dismissAddSlotOffer(v: SlotView) = setSlot(v, mapOf("offerHandled" to true))

fun AppViewModel.acceptAddSlotOffer(v: SlotView) = hid {
    repo.updateSchedule(it, v.schedule.id, mapOf("extraSlots" to FieldValue.increment(1)))
    setSlot(v, mapOf("offerHandled" to true, "reviewed" to true))
}

fun AppViewModel.saveDayParts(settings: DayPartSettings) = hid { repo.saveDayParts(it, settings) }

/** Changes which slot an entry fills, with an audit line. */
fun AppViewModel.relink(a: Administration, newKey: String?, context: Context) {
    if (a.slotKey == newKey) return
    val none = context.getString(R.string.slot_link_none)
    editAdministration(
        a.id,
        mapOf("slotKey" to newKey),
        editEntry(listOf(FieldChange(EditFields.SLOT, context.slotLongLabel(this, a.slotKey) ?: none, context.slotLongLabel(this, newKey) ?: none))),
    )
}

// ---- Wording ----

fun Context.partName(part: DayPart): String = getString(
    when (part) {
        DayPart.MORNING -> R.string.part_morning
        DayPart.ONCE -> R.string.part_once
        DayPart.MIDDAY -> R.string.part_midday
        DayPart.EVENING -> R.string.part_evening
    },
)

fun fmtMinutes(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

/** Short badge for history rows: "Course day 3 · Morning" or "Morning slot". */
fun Context.slotBadge(vm: AppViewModel, key: String?): String? {
    val p = ScheduleEngine.parseKey(key) ?: return null
    val s = vm.schedules.value.firstOrNull { it.id == p.scheduleId }
    return if (s?.kind == ScheduleKind.COURSE) {
        getString(R.string.slot_badge_course, java.time.temporal.ChronoUnit.DAYS.between(s.startDate, p.date).toInt() + 1, partName(p.part))
    } else getString(R.string.slot_badge_ongoing, partName(p.part))
}

/** "Antibiotic X · Evening · Tue 11 Nov". */
fun Context.slotLongLabel(vm: AppViewModel, key: String?): String? {
    val p = ScheduleEngine.parseKey(key) ?: return null
    val s = vm.schedules.value.firstOrNull { it.id == p.scheduleId }
    val name = s?.let { vm.scheduleName(it) } ?: getString(R.string.schedule_deleted_name)
    return getString(R.string.slot_long_label, name, partName(p.part), fmtShortDay(p.date))
}

fun Context.slotStatusText(v: SlotView, nameOf: (String?, String) -> String): String = when (v.status) {
    SlotStatus.UPCOMING -> getString(R.string.slot_upcoming, fmtClock(v.slot.windowStart), fmtClock(v.slot.windowEnd))
    SlotStatus.DUE -> getString(R.string.slot_due, fmtClock(v.slot.windowEnd))
    SlotStatus.RECORDED -> getString(R.string.slot_recorded, fmtClock(v.admin!!.givenAt), nameOf(v.admin.recordedByUid, v.admin.recordedByName))
    SlotStatus.NOT_RECORDED -> getString(if (v.state?.reviewed == true) R.string.slot_left_not_recorded else R.string.slot_not_recorded)
    SlotStatus.SKIPPED -> if (v.state?.reason.isNullOrBlank()) getString(R.string.slot_skipped, v.state?.byName ?: "")
    else getString(R.string.slot_skipped_reason, v.state!!.byName, v.state.reason)
}

fun Context.doseText(d: ScheduleDose, fallbackUnit: String): String = getString(R.string.dose_value, d.amount, d.unit.ifBlank { fallbackUnit }).trim()
