package com.yuval.medtracker.data

import java.time.LocalDate

/** One of today's doses as the Home screen widget sees it: open (due or missed), or recorded. */
data class WidgetRow(
    val key: String,
    val recipientId: String,
    val medicationId: String,
    val part: DayPart,
    val name: String,
    /** "1 pill" or "5 ml · #2 right". */
    val dose: String,
    /** Its window has closed. */
    val missed: Boolean,
    /** Recording it now would violate a set rule. */
    val breaksRule: Boolean = false,
    val adminId: String? = null,
    val recordedAt: Long? = null,
) {
    val open: Boolean get() = adminId == null
}

data class WidgetRecipient(val id: String, val name: String, val emoji: String, val initials: String, val colorIndex: Int)

/** The next dose still to come for a recipient: its day part and when its window opens. */
data class WidgetNext(val part: DayPart, val at: Long)

/** What every widget on this phone draws from; each widget shows only its own recipients. */
data class WidgetSnapshot(
    val signedIn: Boolean,
    val recipients: List<WidgetRecipient> = emptyList(),
    val rows: List<WidgetRow> = emptyList(),
    /** Groups (by [WidgetGroup.id]) whose doses can't all be recorded now without violating a set rule. */
    val ruleGroups: Set<String> = emptySet(),
    /** Recipients whose open doses can't all be recorded now without violating a set rule. */
    val ruleRecipients: Set<String> = emptySet(),
    val next: Map<String, WidgetNext> = emptyMap(),
)

data class WidgetGroup(val recipientId: String, val part: DayPart, val missed: Boolean, val rows: List<WidgetRow>) {
    val id: String get() = WidgetPlanner.groupId(recipientId, part, missed)
    val open: List<WidgetRow> get() = rows.filter { it.open }
}

/** Works out what the widget shows. Pure logic, so it can be unit tested. */
object WidgetPlanner {
    /** How far ahead "Next" looks. */
    private const val NEXT_DAYS = 14L

    fun groupId(recipientId: String, part: DayPart, missed: Boolean) = "${recipientId}_${part.key}_$missed"

    private fun views(input: PlannerInput, from: LocalDate, to: LocalDate): List<SlotView> {
        val shown = input.recipients.map { it.id }.toSet()
        val recorded = ScheduleEngine.recordedSlots(input.admins)
        return input.schedules.filter { it.recipientId in shown }.flatMap { s ->
            ScheduleEngine.slots(s, input.dayParts, from, to, recorded.keys, input.zone)
                .map { ScheduleEngine.view(it, s, input.now, recorded, input.slotStates) }
        }
    }

    /** Today's doses that can be recorded from the widget: due now, or missed and not answered. */
    fun openViews(input: PlannerInput): List<SlotView> {
        val d = ScheduleEngine.localDate(input.now, input.zone)
        return views(input, d, d).filter { it.needsAction() }
    }

    fun snapshot(input: PlannerInput): WidgetSnapshot {
        val d = ScheduleEngine.localDate(input.now, input.zone)
        val meds = input.medications.associateBy { it.id }
        val live = input.admins.filter { !it.deleted }
        val states = input.slotStates.values.toList()
        fun breaks(list: List<SlotView>) =
            list.isNotEmpty() && !SlotRecording.noneWouldViolate(list, meds, input.relationships, live, input.now)

        val today = views(input, d, d)
        val open = today.filter { it.needsAction() }
        fun missed(v: SlotView) = input.now >= v.slot.windowEnd
        val rows = today.filter { it.needsAction() || it.admin != null }.map { v ->
            val med = meds[v.schedule.medicationId]
            val dose = "${v.slot.dose.amount} ${v.slot.dose.unit.ifBlank { med?.unit ?: "" }}".trim()
            val note = if (v.admin == null) ScheduleNotes.nextLabel(v.schedule, input.admins, states) else ""
            WidgetRow(
                key = v.slot.key,
                recipientId = v.schedule.recipientId,
                medicationId = v.schedule.medicationId,
                part = v.slot.part,
                name = med?.name ?: v.schedule.medicationName,
                dose = listOf(dose, note).filter { it.isNotBlank() }.joinToString(" · "),
                missed = missed(v),
                breaksRule = v.admin == null && breaks(listOf(v)),
                adminId = v.admin?.id,
                recordedAt = v.admin?.givenAt,
            )
        }.sortedBy { it.name.lowercase() }

        val next = views(input, d, d.plusDays(NEXT_DAYS)).filter { it.status == SlotStatus.UPCOMING }
            .groupBy { it.schedule.recipientId }
            .mapValues { (_, l) -> l.minWith(compareBy({ it.slot.windowStart }, { it.slot.part.ordinal })).let { WidgetNext(it.slot.part, it.slot.windowStart) } }

        val byName = input.recipients.sortedBy { it.name.lowercase() }.associateBy { it.id }
        return WidgetSnapshot(
            signedIn = true,
            recipients = ChipOrder.sort(byName.keys.toList(), emptySet(), input.recipientOrder, emptyList()).map { id ->
                val r = byName.getValue(id)
                WidgetRecipient(r.id, r.name, r.emoji.orEmpty(), r.initials.ifBlank { r.name.take(1).uppercase() }, r.colorIndex)
            },
            rows = rows,
            ruleGroups = open.groupBy { groupId(it.schedule.recipientId, it.slot.part, missed(it)) }.filterValues { breaks(it) }.keys,
            ruleRecipients = open.groupBy { it.schedule.recipientId }.filterValues { breaks(it) }.keys,
            next = next,
        )
    }

    /**
     * The groups a widget shows for [recipientIds]: missed ones first, then due ones, in recipient
     * and day-part order. Recorded doses are left out, except the ones in [justRecorded]
     * (administration ids), which stay for a moment with Undo.
     */
    fun groups(s: WidgetSnapshot, recipientIds: Set<String>, justRecorded: Set<String>): List<WidgetGroup> {
        val order = s.recipients.map { it.id }
        return s.rows.filter { it.recipientId in recipientIds && it.recipientId in order && (it.open || it.adminId in justRecorded) }
            .groupBy { Triple(it.recipientId, it.part, it.missed) }
            .map { (k, rows) -> WidgetGroup(k.first, k.second, k.third, rows) }
            .sortedWith(compareBy({ !it.missed }, { order.indexOf(it.recipientId) }, { it.part.ordinal }))
    }

    /** When a dose next becomes due or missed by itself, so the widget can be redrawn then; null if not by tomorrow. */
    fun nextChange(input: PlannerInput): Long? {
        val d = ScheduleEngine.localDate(input.now, input.zone)
        return views(input, d, d.plusDays(1)).filter { it.admin == null }
            .flatMap { listOf(it.slot.windowStart, it.slot.windowEnd) }.filter { it > input.now }.minOrNull()
    }
}
