package com.yuval.medtracker.data

import kotlin.math.roundToLong

/**
 * Compares a would-be administration with the rules the user set. Pure logic, no Android or
 * Firebase, so it can be unit tested. All checks use one recipient's administrations only.
 */
object RuleEngine {

    /** One set rule and how the chosen time compares with it. */
    data class RuleLine(
        val kind: RuleKind,
        val violated: Boolean,
        val hours: Double,
        val capCount: Int? = null,
        /** The other medication of a relationship rule. */
        val relatedName: String? = null,
        /** The administration the rule is measured from (the last one, or a later one when back-dating). */
        val reference: Administration? = null,
        /** True when [reference] is after the chosen time (the entry is being back-dated before it). */
        val referenceIsLater: Boolean = false,
        /** Earliest time from which this rule would not be violated. */
        val clearFrom: Long? = null,
        val countInWindow: Int = 0,
    ) {
        fun toSnapshot() = ViolationSnapshot(
            kind = kind,
            hours = hours,
            capCount = capCount,
            typeName = null,
            relatedName = relatedName,
            referenceAt = reference?.givenAt,
            referenceMedication = reference?.medicationName,
            clearFrom = clearFrom,
            countInWindow = if (kind == RuleKind.WINDOW_CAP) countInWindow else null,
        )
    }

    private fun hoursToMs(h: Double): Long = (h * 3_600_000.0).roundToLong()

    /**
     * Evaluates every set rule for giving [medication] to a recipient at [at].
     *
     * @param admins this recipient's administrations (deleted ones are ignored).
     * @param related this medication's relationships (each checked on its own; only direct pairs).
     * @param excludeId an administration to leave out (the one being edited).
     */
    fun evaluate(
        medication: Medication,
        related: List<RelatedMed>,
        admins: List<Administration>,
        at: Long,
        excludeId: String? = null,
    ): List<RuleLine> {
        val live = admins.filter { !it.deleted && it.id != excludeId }
        val lines = mutableListOf<RuleLine>()

        if (medication.hasIntervalRule) {
            val hours = medication.intervalHours!!
            lines += intervalLine(
                kind = RuleKind.OWN_INTERVAL,
                hours = hours,
                candidates = live.filter { it.medicationId == medication.id },
                at = at,
                relatedName = null,
            )
        }

        // One line per relationship: doses of that other medication, before or after, count.
        related.filter { it.medicationId != medication.id && it.hours > 0 }.forEach { r ->
            lines += intervalLine(
                kind = RuleKind.MED_RELATIONSHIP,
                hours = r.hours,
                candidates = live.filter { it.medicationId == r.medicationId },
                at = at,
                relatedName = r.name,
            )
        }

        if (medication.hasCapRule) {
            val max = medication.capCount!!
            val hours = medication.capHours!!
            val windowMs = hoursToMs(hours)
            val inWindow = live
                .filter { it.medicationId == medication.id && it.givenAt <= at && it.givenAt > at - windowMs }
                .sortedBy { it.givenAt }
            val violated = inWindow.size >= max
            val clearFrom = if (violated) inWindow[inWindow.size - max].givenAt + windowMs else null
            lines += RuleLine(
                kind = RuleKind.WINDOW_CAP,
                violated = violated,
                hours = hours,
                capCount = max,
                clearFrom = clearFrom,
                countInWindow = inWindow.size,
            )
        }
        return lines
    }

    private fun intervalLine(
        kind: RuleKind,
        hours: Double,
        candidates: List<Administration>,
        at: Long,
        relatedName: String?,
    ): RuleLine {
        val ms = hoursToMs(hours)
        val prev = candidates.filter { it.givenAt <= at }.maxByOrNull { it.givenAt }
        val next = candidates.filter { it.givenAt > at }.minByOrNull { it.givenAt }
        val prevViolates = prev != null && at - prev.givenAt < ms
        val nextViolates = next != null && next.givenAt - at < ms
        return when {
            prevViolates -> RuleLine(kind, true, hours, relatedName = relatedName, reference = prev, clearFrom = prev!!.givenAt + ms)
            nextViolates -> RuleLine(
                kind, true, hours, relatedName = relatedName, reference = next,
                referenceIsLater = true, clearFrom = next!!.givenAt + ms,
            )
            else -> RuleLine(kind, false, hours, relatedName = relatedName, reference = prev)
        }
    }

    /**
     * Next time with no set-rule violations for this recipient and medication, measured at [now].
     * Returns null when no set rule would be violated now.
     */
    fun nextClearTime(
        medication: Medication,
        related: List<RelatedMed>,
        admins: List<Administration>,
        now: Long,
    ): Long? {
        val latest = evaluate(medication, related, admins.filter { it.givenAt <= now }, now)
            .filter { it.violated }
            .mapNotNull { it.clearFrom }
            .maxOrNull()
        return latest?.takeIf { it > now }
    }

    /** Most recent administration of the same medication for the same recipient in the last 15 minutes. */
    fun recentDuplicate(
        medicationId: String,
        admins: List<Administration>,
        now: Long,
        excludeId: String? = null,
    ): Administration? {
        val since = now - 15 * 60_000L
        return admins
            .filter { !it.deleted && it.id != excludeId && it.medicationId == medicationId }
            .filter { it.givenAt in since..now || it.recordedAt in since..now }
            .maxByOrNull { it.givenAt }
    }
}
