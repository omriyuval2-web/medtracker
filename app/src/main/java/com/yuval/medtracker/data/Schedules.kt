package com.yuval.medtracker.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Household-wide day parts, in the order the app always lists them. */
enum class DayPart(val key: String) {
    MORNING("morning"), ONCE("once"), MIDDAY("midday"), EVENING("evening");

    companion object {
        fun of(key: String?): DayPart? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Day-part windows and reminder times, in minutes after midnight. Morning and Evening have two
 * windows: one for schedules that also use Midday, one for schedules that don't.
 * Defaults are the spec's table.
 */
data class DayPartSettings(
    val morningStart: Int = 6 * 60,
    val morningEnd: Int = 11 * 60,
    val middayStart: Int = 11 * 60,
    val middayEnd: Int = 16 * 60,
    val eveningStart: Int = 16 * 60,
    val eveningEnd: Int = 22 * 60,
    val onceStart: Int = 6 * 60,
    val onceEnd: Int = 22 * 60,
    val morningReminder: Int = 8 * 60,
    val onceReminder: Int = 20 * 60,
    val middayReminder: Int = 13 * 60,
    val eveningReminder: Int = 19 * 60,
) {
    /** A day part's window; Morning, Midday and Evening are the same whichever parts a schedule uses. */
    fun window(part: DayPart): Pair<Int, Int> = when (part) {
        DayPart.MORNING -> morningStart to morningEnd
        DayPart.ONCE -> onceStart to onceEnd
        DayPart.MIDDAY -> middayStart to middayEnd
        DayPart.EVENING -> eveningStart to eveningEnd
    }

    fun reminder(part: DayPart): Int = when (part) {
        DayPart.MORNING -> morningReminder
        DayPart.ONCE -> onceReminder
        DayPart.MIDDAY -> middayReminder
        DayPart.EVENING -> eveningReminder
    }

    /** When the last window of the day closes (22:00 by default); the day-end review starts then. */
    val lastClose: Int get() = maxOf(morningEnd, middayEnd, eveningEnd, onceEnd)

    /**
     * The day part a dose given at [minute] (minutes after midnight) shows in on Today: the window it
     * falls in, otherwise the nearest one (before Morning opens: Morning; after Evening closes:
     * Evening). Never Once a day.
     */
    fun partAt(minute: Int): DayPart {
        val parts = listOf(DayPart.MORNING, DayPart.MIDDAY, DayPart.EVENING)
        parts.firstOrNull { val (a, b) = window(it); minute >= a && minute < b }?.let { return it }
        return parts.minBy { val (a, b) = window(it); if (minute < a) a - minute else minute - b }
    }

    /** The window rules: each window opens before it closes, Morning → Midday → Evening don't overlap, reminders sit inside their window. */
    fun problems(): List<DayPartProblem> {
        val p = mutableListOf<DayPartProblem>()
        if (morningStart >= morningEnd) p += DayPartProblem.MORNING_WINDOW
        if (middayStart >= middayEnd) p += DayPartProblem.MIDDAY_WINDOW
        if (eveningStart >= eveningEnd) p += DayPartProblem.EVENING_WINDOW
        if (onceStart >= onceEnd) p += DayPartProblem.ONCE_WINDOW
        if (morningEnd > middayStart) p += DayPartProblem.MORNING_MIDDAY_OVERLAP
        if (middayEnd > eveningStart) p += DayPartProblem.MIDDAY_EVENING_OVERLAP
        if (morningReminder < morningStart || morningReminder >= morningEnd) p += DayPartProblem.MORNING_REMINDER
        if (middayReminder < middayStart || middayReminder >= middayEnd) p += DayPartProblem.MIDDAY_REMINDER
        if (eveningReminder < eveningStart || eveningReminder >= eveningEnd) p += DayPartProblem.EVENING_REMINDER
        if (onceReminder < onceStart || onceReminder >= onceEnd) p += DayPartProblem.ONCE_REMINDER
        return p
    }
}

enum class DayPartProblem {
    MORNING_WINDOW, MIDDAY_WINDOW, EVENING_WINDOW, ONCE_WINDOW,
    MORNING_MIDDAY_OVERLAP, MIDDAY_EVENING_OVERLAP,
    MORNING_REMINDER, MIDDAY_REMINDER, EVENING_REMINDER, ONCE_REMINDER,
}

data class ScheduleDose(val amount: String, val unit: String)

/** The day parts and doses that apply from [fromDate] on ("edit from a chosen date" adds a version). */
data class ScheduleVersion(val fromDate: LocalDate, val doses: Map<DayPart, ScheduleDose>)

enum class ScheduleKind { COURSE, ONGOING }

enum class ScheduleStatus { ACTIVE, PAUSED, ENDED }

/** A pause from [from] until [to] (null = still paused). Times in epoch ms. */
data class SchedulePause(val from: Long, val to: Long?)

data class Schedule(
    val id: String,
    val recipientId: String,
    val medicationId: String,
    /** Kept so the schedule still has a name if the medication is renamed or deleted. */
    val medicationName: String,
    val kind: ScheduleKind,
    /** Course length in days (courses only). */
    val days: Int?,
    val startDate: LocalDate,
    val firstPart: DayPart,
    val versions: List<ScheduleVersion>,
    val status: ScheduleStatus,
    val pauses: List<SchedulePause>,
    val endedAt: Long?,
    /** Slots appended at the end of a course with "Add a slot at the end of this course". */
    val extraSlots: Int,
    val createdAt: Long,
    val createdByName: String,
    /** Once every N days (Once a day only), on fixed dates from the start date; 1 = every day. */
    val everyDays: Int = 1,
    /** Schedule note (see ScheduleNotes): a fixed text, places to rotate through, uses to count (0 = off). */
    val fixedNote: String = "",
    val noteLocations: List<String> = emptyList(),
    val noteUses: Int = 0,
    /** Where the rotation stood when the note was last set, and when. */
    val noteStartLoc: Int = 0,
    val noteStartUse: Int = 0,
    val noteSetAt: Long = 0L,
)

/** Days between doses: 1 for every day. */
val Schedule.step: Int get() = everyDays.coerceAtLeast(1)

/** Whether [date] is one of the schedule's dose days (always, for an every-day schedule). */
fun Schedule.isDoseDay(date: LocalDate): Boolean =
    !date.isBefore(startDate) && ChronoUnit.DAYS.between(startDate, date) % step == 0L

/** A course's length in days, first day to last (for every few days: from the number of doses). */
val Schedule.lengthDays: Int? get() = days?.let { if (step > 1) (it - 1) * step + 1 else it }

enum class SlotStatus { UPCOMING, DUE, RECORDED, NOT_RECORDED, SKIPPED }

/**
 * What people did with a slot, shared by all members. Saved only when someone acts on a slot;
 * a slot being recorded is stored on the administration (its slotKey).
 */
data class SlotState(
    val key: String,
    val scheduleId: String,
    val recipientId: String,
    val skipped: Boolean,
    val reason: String,
    /** Answered "leave as not recorded" in the day-end review. */
    val reviewed: Boolean,
    /** The course's add-a-slot offer for this slot was accepted or dismissed. */
    val offerHandled: Boolean,
    val byName: String,
    val at: Long,
    /** Skipped or left as not recorded, and the schedule note should still move on (location, count). */
    val advanceLoc: Boolean = false,
    val advanceUse: Boolean = false,
)

data class Slot(
    val scheduleId: String,
    val date: LocalDate,
    val part: DayPart,
    val dose: ScheduleDose,
    val windowStart: Long,
    val windowEnd: Long,
    val reminderAt: Long,
    /** 1-based day of the schedule (day 1 = start date). */
    val dayNumber: Int,
) {
    val key: String get() = ScheduleEngine.slotKey(scheduleId, date, part)
}

/** A slot plus its current state. */
data class SlotView(
    val slot: Slot,
    val schedule: Schedule,
    val status: SlotStatus,
    val admin: Administration?,
    val state: SlotState?,
)

/** Turns schedules into slots and slot states. Pure logic so it can be unit tested. */
object ScheduleEngine {

    fun slotKey(scheduleId: String, date: LocalDate, part: DayPart) = "${scheduleId}_${date}_${part.key}"

    data class ParsedKey(val scheduleId: String, val date: LocalDate, val part: DayPart)

    fun parseKey(key: String?): ParsedKey? {
        val bits = key?.split('_') ?: return null
        if (bits.size != 3) return null
        val date = runCatching { LocalDate.parse(bits[1]) }.getOrNull() ?: return null
        val part = DayPart.of(bits[2]) ?: return null
        return ParsedKey(bits[0], date, part)
    }

    fun versionFor(s: Schedule, date: LocalDate): ScheduleVersion? =
        s.versions.filter { !it.fromDate.isAfter(date) }.maxByOrNull { it.fromDate }

    private fun firstVersion(s: Schedule) = s.versions.minByOrNull { it.fromDate }

    fun partsOf(v: ScheduleVersion?): List<DayPart> = DayPart.entries.filter { v != null && it in v.doses }

    private fun ms(date: LocalDate, minutes: Int, zone: ZoneId): Long =
        date.atStartOfDay().plusMinutes(minutes.toLong()).atZone(zone).toInstant().toEpochMilli()

    private fun makeSlot(s: Schedule, date: LocalDate, part: DayPart, dose: ScheduleDose, settings: DayPartSettings, zone: ZoneId): Slot {
        val (start, end) = settings.window(part)
        return Slot(
            scheduleId = s.id,
            date = date,
            part = part,
            dose = dose,
            windowStart = ms(date, start, zone),
            windowEnd = ms(date, end, zone),
            reminderAt = ms(date, settings.reminder(part), zone),
            dayNumber = ChronoUnit.DAYS.between(s.startDate, date).toInt() + 1,
        )
    }

    /** Every slot of a course, in order: N days × the chosen parts, starting at the first slot, plus any added slots. */
    fun courseSequence(s: Schedule, settings: DayPartSettings, zone: ZoneId): List<Slot> {
        val first = firstVersion(s) ?: return emptyList()
        val parts = partsOf(first)
        if (parts.isEmpty()) return emptyList()
        val total = (s.days ?: 0).coerceAtLeast(0) * parts.size + s.extraSlots.coerceAtLeast(0)
        val out = ArrayList<Slot>(total)
        var date = s.startDate
        var pi = parts.indexOf(s.firstPart).takeIf { it >= 0 } ?: parts.indexOfFirst { it.ordinal > s.firstPart.ordinal }.takeIf { it >= 0 } ?: 0
        repeat(total) {
            val part = parts[pi]
            val dose = versionFor(s, date)?.doses?.get(part) ?: first.doses.getValue(part)
            out += makeSlot(s, date, part, dose, settings, zone)
            pi++
            if (pi == parts.size) {
                pi = 0
                date = date.plusDays(s.step.toLong())
            }
        }
        return out
    }

    private fun ongoingSlots(s: Schedule, settings: DayPartSettings, from: LocalDate, to: LocalDate, zone: ZoneId): List<Slot> {
        val out = mutableListOf<Slot>()
        var date = if (from.isBefore(s.startDate)) s.startDate else from
        while (!date.isAfter(to)) {
            val v = if (s.isDoseDay(date)) versionFor(s, date) else null
            val parts = partsOf(v)
            for (part in parts) {
                if (date == s.startDate && part.ordinal < s.firstPart.ordinal) continue
                out += makeSlot(s, date, part, v!!.doses.getValue(part), settings, zone)
            }
            date = date.plusDays(1)
        }
        return out
    }

    /** Ending or pausing removes slots that hadn't closed yet, unless they were already recorded. */
    private fun suppressed(s: Schedule, slot: Slot, recordedKeys: Set<String>): Boolean {
        if (slot.key in recordedKeys) return false
        s.endedAt?.let { if (slot.windowEnd > it) return true }
        return s.pauses.any { p -> slot.windowEnd > p.from && (p.to == null || slot.windowStart < p.to) }
    }

    /** The schedule's slots dated [from]..[to] (inclusive). */
    fun slots(s: Schedule, settings: DayPartSettings, from: LocalDate, to: LocalDate, recordedKeys: Set<String>, zone: ZoneId): List<Slot> {
        val raw = when (s.kind) {
            ScheduleKind.COURSE -> courseSequence(s, settings, zone).filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
            ScheduleKind.ONGOING -> ongoingSlots(s, settings, from, to, zone)
        }
        return raw.filterNot { suppressed(s, it, recordedKeys) }
    }

    /** All of a course's slots (ending early removes the ones that hadn't closed). */
    fun courseSlots(s: Schedule, settings: DayPartSettings, recordedKeys: Set<String>, zone: ZoneId): List<Slot> =
        courseSequence(s, settings, zone).filterNot { suppressed(s, it, recordedKeys) }

    fun status(slot: Slot, now: Long, admin: Administration?, state: SlotState?): SlotStatus = when {
        admin != null -> SlotStatus.RECORDED
        state?.skipped == true -> SlotStatus.SKIPPED
        now < slot.windowStart -> SlotStatus.UPCOMING
        now < slot.windowEnd -> SlotStatus.DUE
        else -> SlotStatus.NOT_RECORDED
    }

    /** Recorded slots: live administrations with a slot link (the earliest one if several). */
    fun recordedSlots(admins: List<Administration>): Map<String, Administration> =
        admins.filter { !it.deleted && !it.slotKey.isNullOrEmpty() }
            .groupBy { it.slotKey!! }
            .mapValues { (_, list) -> list.minBy { it.givenAt } }

    fun view(slot: Slot, s: Schedule, now: Long, recorded: Map<String, Administration>, states: Map<String, SlotState>): SlotView {
        val admin = recorded[slot.key]
        val state = states[slot.key]
        return SlotView(slot, s, status(slot, now, admin, state), admin, state)
    }

    /**
     * The schedule's status as people see it. A course ends by itself once every slot is recorded,
     * not recorded or skipped.
     */
    fun effectiveStatus(s: Schedule, courseViews: List<SlotView>?): ScheduleStatus {
        if (s.status == ScheduleStatus.ENDED) return ScheduleStatus.ENDED
        if (s.kind == ScheduleKind.COURSE && courseViews != null &&
            courseViews.all { it.status != SlotStatus.UPCOMING && it.status != SlotStatus.DUE }
        ) return ScheduleStatus.ENDED
        return s.status
    }

    /** The day part that follows the course's last slot (for "Add a slot at the end of this course"). */
    fun nextAfterLast(s: Schedule, settings: DayPartSettings, zone: ZoneId): Pair<LocalDate, DayPart>? {
        val parts = partsOf(firstVersion(s))
        val last = courseSequence(s, settings, zone).lastOrNull() ?: return null
        val i = parts.indexOf(last.part)
        return if (i < parts.lastIndex) last.date to parts[i + 1] else last.date.plusDays(s.step.toLong()) to parts.first()
    }

    /** The first dose day on or after [from] (fixed dates from the start date). */
    fun nextDoseDate(s: Schedule, from: LocalDate): LocalDate {
        if (!from.isAfter(s.startDate)) return s.startDate
        val r = ChronoUnit.DAYS.between(s.startDate, from) % s.step
        return if (r == 0L) from else from.plusDays(s.step - r)
    }

    fun localDate(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
}

/** A slot still waiting for someone: due now, or missed and not yet handled (recorded, skipped or "leave as not recorded"). */
/** A row's colour on Today: due, recorded, missed, skipped (or left as not recorded), or none (not yet open). */
enum class RowTone { NONE, DUE, RECORDED, MISSED, SKIPPED }

fun SlotView.tone(): RowTone = when (status) {
    SlotStatus.RECORDED -> RowTone.RECORDED
    SlotStatus.SKIPPED -> RowTone.SKIPPED
    SlotStatus.DUE -> RowTone.DUE
    SlotStatus.UPCOMING -> RowTone.NONE
    SlotStatus.NOT_RECORDED -> if (state?.reviewed == true) RowTone.SKIPPED else RowTone.MISSED
}

/** Still waiting for its dose (shows Record): not yet given, skipped or left as not recorded. */
fun SlotView.waiting(): Boolean =
    status == SlotStatus.UPCOMING || status == SlotStatus.DUE || (status == SlotStatus.NOT_RECORDED && state?.reviewed != true)

/** When the slot was handled (recorded, skipped or left as not recorded), or null. */
fun SlotView.handledAt(): Long? = when {
    admin != null -> admin.givenAt
    state != null && (state.skipped || state.reviewed) -> state.at
    else -> null
}

/** One row of a Today group: a schedule's slot, or a dose given today that fills no slot. */
sealed interface TodayRow {
    val at: Long?
    val tone: RowTone

    data class OfSlot(val v: SlotView) : TodayRow {
        override val at get() = v.handledAt()
        override val tone get() = v.tone()
    }

    data class Extra(val a: Administration) : TodayRow {
        override val at get() = a.givenAt
        override val tone get() = RowTone.RECORDED
    }
}

/** A group's rows: those still waiting first (usual order), then everything handled, in the order it was handled. */
fun todayRows(lines: List<SlotView>, extras: List<Administration>): List<TodayRow> {
    val waiting = lines.filter { it.waiting() }.map { TodayRow.OfSlot(it) }
    val handled = (lines.filterNot { it.waiting() }.map { TodayRow.OfSlot(it) } + extras.map { TodayRow.Extra(it) })
        .sortedBy { it.at ?: Long.MAX_VALUE }
    return waiting + handled
}

fun SlotView.needsAction() = status == SlotStatus.DUE || (status == SlotStatus.NOT_RECORDED && state?.reviewed != true)

/**
 * The order of Today's day-part groups: groups with a slot waiting for someone ([needsAction]:
 * due now, or missed and not handled) first, then all the others (done or not yet open), each
 * keeping the usual day-part order. Takes each slot's part and whether it waits; a group returns
 * to its usual place as soon as nothing in it waits.
 */
fun duePartsFirst(slots: List<Pair<DayPart, Boolean>>): List<DayPart> {
    val due = slots.filter { it.second }.map { it.first }.toSet()
    val present = slots.map { it.first }.toSet()
    return DayPart.entries.filter { it in present }.sortedBy { if (it in due) 0 else 1 }
}
