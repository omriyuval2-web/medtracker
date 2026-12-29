package com.yuval.medtracker.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class NotifKind { SCHEDULE_REMINDER, RULE_CLEAR, LAST_CALL, DAY_END_REVIEW }

/**
 * A notification this phone should show (when [active]) or will show at [at]. Only data: the
 * Android side turns it into text from strings.xml.
 */
data class PlannedNotification(
    val key: String,
    val kind: NotifKind,
    /** When it fires (already held until quiet hours end, where that applies). */
    val at: Long,
    /** After this it is no longer relevant (cleared if still showing). */
    val expiresAt: Long,
    /** It should be visible now. */
    val active: Boolean,
    val recipientId: String? = null,
    val part: DayPart? = null,
    val medicationId: String? = null,
    val medicationName: String? = null,
    /** Slot window end (last call). */
    val windowEnd: Long? = null,
    /** Unrecorded slots in a reminder group, or the number of slots in the day-end review. */
    val count: Int = 0,
    /** Slots a reminder's Record button would fill. */
    val slotKeys: List<String> = emptyList(),
    /** The Record button is offered: no dose would violate a set rule (checked for active reminders only). */
    val recordable: Boolean = false,
)

/** Everything one phone needs to plan its own member's notifications. */
data class PlannerInput(
    val now: Long,
    val zone: ZoneId,
    val myUid: String,
    val settings: NotificationSettings,
    val dayParts: DayPartSettings,
    /** Recipients shown in the app (not archived). */
    val recipients: List<Recipient>,
    val medications: List<Medication>,
    val types: List<MedType>,
    val schedules: List<Schedule>,
    val slotStates: Map<String, SlotState>,
    val admins: List<Administration>,
    /** Relationship rules between two medications. */
    val relationships: List<MedRelationship> = emptyList(),
    /** This member's default recipient order (used by the Home screen widget). */
    val recipientOrder: List<String> = emptyList(),
)

/** Works out notifications from the synced data. Pure logic, so it can be unit tested. */
object NotificationPlanner {
    private const val LAST_CALL_MS = 30 * 60_000L
    private const val DAY_MS = 24 * 3600_000L

    private fun at(date: LocalDate, minutes: Int, zone: ZoneId): Long =
        date.atStartOfDay().plusMinutes(minutes.toLong()).atZone(zone).toInstant().toEpochMilli()

    /** Moves [t] to the end of quiet hours if it falls inside them. */
    fun holdForQuiet(t: Long, s: NotificationSettings, zone: ZoneId): Long {
        if (!s.quietHours || s.quietStart == s.quietEnd) return t
        val local = Instant.ofEpochMilli(t).atZone(zone)
        val m = local.hour * 60 + local.minute
        val inQuiet = if (s.quietStart < s.quietEnd) m >= s.quietStart && m < s.quietEnd else m >= s.quietStart || m < s.quietEnd
        if (!inQuiet) return t
        val endDate = if (m < s.quietEnd) local.toLocalDate() else local.toLocalDate().plusDays(1)
        return at(endDate, s.quietEnd, zone)
    }

    /**
     * Time a rule-clear alert opted into on [a] fires: the next time with no set-rule violations
     * after that entry (the latest "no violation from" among the rules it set off).
     */
    fun clearTimeAfter(a: Administration, med: Medication, related: List<RelatedMed>, recipientAdmins: List<Administration>): Long? {
        val upTo = recipientAdmins.filter { !it.deleted && it.givenAt <= a.givenAt }
        return RuleEngine.evaluate(med, related, upTo, a.givenAt)
            .filter { it.violated }
            .mapNotNull { it.clearFrom }
            .maxOrNull()
    }

    fun plan(input: PlannerInput): List<PlannedNotification> {
        val out = mutableListOf<PlannedNotification>()
        val zone = input.zone
        val now = input.now
        val s = input.settings
        val today = ScheduleEngine.localDate(now, zone)
        val shown = input.recipients.map { it.id }.toSet()
        val liveAdmins = input.admins.filter { !it.deleted }
        val recorded = ScheduleEngine.recordedSlots(liveAdmins)
        val medById = input.medications.associateBy { it.id }
        fun relatedTo(medId: String) = input.relationships.relatedTo(medId) { medById[it]?.name }
        val schedules = input.schedules.filter { it.recipientId in shown }
        val anyOptedIn = s.remindSchedules.isNotEmpty()

        fun views(d: LocalDate, filter: (Schedule) -> Boolean): List<SlotView> =
            schedules.filter(filter).flatMap { sch ->
                ScheduleEngine.slots(sch, input.dayParts, d, d, recorded.keys, zone)
                    .map { ScheduleEngine.view(it, sch, now, recorded, input.slotStates) }
            }

        fun open(v: SlotView) = v.status != SlotStatus.RECORDED && v.status != SlotStatus.SKIPPED

        for (d in listOf(today, today.plusDays(1))) {
            // Schedule reminders: one per recipient and day part.
            if (anyOptedIn) {
                views(d) { true }.groupBy { it.schedule.recipientId to it.slot.part }.forEach { (key, group) ->
                    val (rid, part) = key
                    // Medications with this member's own time get a reminder of their own (below), not the group's.
                    fun own(v: SlotView) = s.remindsFor(v.schedule.id, v.slot.part) && s.ownTime(v.schedule.id, v.slot.part) != null
                    group.filter { own(it) }.forEach { v ->
                        val t = holdForQuiet(at(d, s.ownTime(v.schedule.id, v.slot.part)!!, zone), s, zone)
                        val dueAtT = t < v.slot.windowEnd &&
                            (v.admin == null || v.admin.recordedAt >= t) &&
                            (v.state?.skipped != true || v.state.at >= t)
                        if (!dueAtT || !open(v)) return@forEach
                        val active = now >= t && now < v.slot.windowEnd
                        out += PlannedNotification(
                            key = "reminder_${rid}_${d}_${part.key}_${v.schedule.id}",
                            kind = NotifKind.SCHEDULE_REMINDER,
                            at = t,
                            expiresAt = v.slot.windowEnd,
                            active = active,
                            recipientId = rid,
                            part = part,
                            count = 1,
                            slotKeys = listOf(v.slot.key),
                            recordable = active && SlotRecording.noneWouldViolate(listOf(v), medById, input.relationships, liveAdmins, now),
                        )
                    }
                    val grouped = group.filter { !own(it) }
                    val mine = grouped.filter { s.remindsFor(it.schedule.id, it.slot.part) }
                    if (mine.isEmpty()) return@forEach
                    val t = holdForQuiet(at(d, s.partTime(part, input.dayParts), zone), s, zone)
                    // It fires if an opted-in slot was still due at the reminder time (not recorded or skipped before it)...
                    val dueAtT = mine.any { v ->
                        t < v.slot.windowEnd &&
                            (v.admin == null || v.admin.recordedAt >= t) &&
                            (v.state?.skipped != true || v.state.at >= t)
                    }
                    if (!dueAtT) return@forEach
                    // ...and stays until every slot in the group is recorded or skipped.
                    val unrecorded = grouped.filter { open(it) }
                    if (unrecorded.isEmpty()) return@forEach
                    val expires = grouped.maxOf { it.slot.windowEnd }
                    val active = now >= t && now < expires
                    out += PlannedNotification(
                        key = "reminder_${rid}_${d}_${part.key}",
                        kind = NotifKind.SCHEDULE_REMINDER,
                        at = t,
                        expiresAt = expires,
                        active = active,
                        recipientId = rid,
                        part = part,
                        count = unrecorded.size,
                        slotKeys = unrecorded.map { it.slot.key },
                        recordable = active && SlotRecording.noneWouldViolate(unrecorded, medById, input.relationships, liveAdmins, now),
                    )
                }
            }

            // Slot last call: 30 min before an opted-in slot's window closes.
            if (s.lastCall && anyOptedIn) {
                views(d) { true }.filter { open(it) && s.remindsFor(it.schedule.id, it.slot.part) }.forEach { v ->
                    val t = holdForQuiet(v.slot.windowEnd - LAST_CALL_MS, s, zone)
                    if (t >= v.slot.windowEnd) return@forEach
                    out += PlannedNotification(
                        key = "lastcall_${v.slot.key}",
                        kind = NotifKind.LAST_CALL,
                        at = t,
                        expiresAt = v.slot.windowEnd,
                        active = now >= t && now < v.slot.windowEnd,
                        recipientId = v.schedule.recipientId,
                        part = v.slot.part,
                        medicationId = v.schedule.medicationId,
                        medicationName = medById[v.schedule.medicationId]?.name ?: v.schedule.medicationName,
                        windowEnd = v.slot.windowEnd,
                    )
                }
            }
        }

        // Day-end review at this member's review time, for yesterday and today.
        if (s.dayEndReview) {
            for (d in listOf(today.minusDays(1), today)) {
                val t = holdForQuiet(at(d, s.reviewTime, zone), s, zone)
                // Only the recipients this member keeps in their review.
                val items = views(d) { s.reviews(it.recipientId) }.filter {
                    (it.status == SlotStatus.DUE || it.status == SlotStatus.NOT_RECORDED) && it.state?.reviewed != true
                }
                if (items.isEmpty()) continue
                // Cleared once anyone answers the review (skips, leaves or records a slot of that day after it fired).
                val answered = now >= t && (
                    input.slotStates.values.any { st -> ScheduleEngine.parseKey(st.key)?.date == d && st.at >= t } ||
                        liveAdmins.any { a -> ScheduleEngine.parseKey(a.slotKey)?.date == d && a.recordedAt >= t }
                    )
                if (answered) continue
                val expires = t + DAY_MS
                out += PlannedNotification(
                    key = "review_$d",
                    kind = NotifKind.DAY_END_REVIEW,
                    at = t,
                    expiresAt = expires,
                    active = now >= t && now < expires,
                    count = items.size,
                )
            }
        }

        // Rule-clear alerts opted into on the record screen (never held by quiet hours).
        liveAdmins.filter { a ->
            a.recipientId in shown && when (a.notifyClear) {
                NotifyClear.ALL -> true
                NotifyClear.ME -> a.recordedByUid == input.myUid
                null -> false
            }
        }.forEach { a ->
            val med = medById[a.medicationId] ?: return@forEach
            val related = relatedTo(med.id)
            val relatedIds = related.map { it.medicationId }.toSet()
            val recipientAdmins = liveAdmins.filter { it.recipientId == a.recipientId }
            // Cancelled when another dose of that medication, or of a related one, is recorded later.
            val superseded = recipientAdmins.any { b ->
                b.id != a.id && b.givenAt > a.givenAt && (b.medicationId == a.medicationId || b.medicationId in relatedIds)
            }
            if (superseded) return@forEach
            val t = clearTimeAfter(a, med, related, recipientAdmins) ?: return@forEach
            if (t < now - DAY_MS) return@forEach
            out += PlannedNotification(
                key = "clear_${a.id}",
                kind = NotifKind.RULE_CLEAR,
                at = t,
                expiresAt = t + DAY_MS,
                active = now >= t,
                recipientId = a.recipientId,
                medicationId = med.id,
                medicationName = med.name,
            )
        }
        return out
    }

    /** When this phone should next recompute: the next fire or expiry time, or the next midnight. */
    fun nextWake(plan: List<PlannedNotification>, now: Long, zone: ZoneId): Long {
        val midnight = at(ScheduleEngine.localDate(now, zone).plusDays(1), 1, zone)
        return (plan.flatMap { listOf(it.at, it.expiresAt) }.filter { it > now } + midnight).min()
    }
}

/** Builds the entries for recording scheduled doses (Home one-tap Record and the notification's Record button). */
object SlotRecording {
    fun noneWouldViolate(
        views: List<SlotView>,
        meds: Map<String, Medication>,
        relationships: List<MedRelationship>,
        liveAdmins: List<Administration>,
        at: Long,
    ): Boolean {
        if (views.isEmpty()) return false
        val planned = mutableListOf<Administration>()
        for (v in views) {
            val med = meds[v.schedule.medicationId] ?: return false
            val rid = v.schedule.recipientId
            val admins = liveAdmins.filter { it.recipientId == rid } + planned.filter { it.recipientId == rid }
            val violated = RuleEngine.evaluate(med, relationships.relatedTo(med.id) { meds[it]?.name }, admins, at).any { it.violated }
            if (violated) return false
            planned += entry(v, med, at, "", "", "", emptyList())
        }
        return true
    }

    fun entry(v: SlotView, med: Medication, at: Long, id: String, uid: String, name: String, violations: List<ViolationSnapshot>) = Administration(
        id = id,
        recipientId = v.schedule.recipientId,
        medicationId = med.id,
        medicationName = med.name,
        typeId = med.typeId,
        amount = v.slot.dose.amount,
        unit = v.slot.dose.unit.ifBlank { med.unit },
        givenAt = at,
        givenByUid = uid,
        givenByName = name,
        recordedByUid = uid,
        recordedByName = name,
        recordedAt = System.currentTimeMillis(),
        note = "",
        temperature = null,
        violations = violations,
        recordedAnyway = violations.isNotEmpty(),
        deleted = false,
        edits = emptyList(),
        slotKey = v.slot.key,
    )
}
