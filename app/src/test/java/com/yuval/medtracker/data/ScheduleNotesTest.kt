package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ScheduleNotesTest {
    private val start = LocalDate.of(2026, 12, 1)
    private val day = 24 * 3600_000L
    private val t0 = 1_000_000L

    private fun sched(locs: List<String> = listOf("left", "right"), uses: Int = 4, fixed: String = "", startLoc: Int = 0, startUse: Int = 0) = Schedule(
        "m", "omri", "mj", "Mounjaro", ScheduleKind.ONGOING, null, start, DayPart.ONCE,
        listOf(ScheduleVersion(start, mapOf(DayPart.ONCE to ScheduleDose("5", "ml")))),
        ScheduleStatus.ACTIVE, emptyList(), null, 0, 0, "Omri", everyDays = 7,
        fixedNote = fixed, noteLocations = locs, noteUses = uses, noteStartLoc = startLoc, noteStartUse = startUse, noteSetAt = t0,
    )

    private fun key(week: Int) = ScheduleEngine.slotKey("m", start.plusDays(7L * week), DayPart.ONCE)

    private fun dose(id: String, week: Int, loc: Int? = null, use: Int? = null, deleted: Boolean = false) = Administration(
        id, "omri", "mj", "Mounjaro", null, "5", "ml", t0 + week * 7 * day, "u", "Omri", "u", "Omri", t0 + week * 7 * day, "", null,
        emptyList(), false, deleted, emptyList(), key(week), noteLoc = loc, noteUse = use,
    )

    private fun skip(week: Int, loc: Boolean, use: Boolean, reviewed: Boolean = false) =
        SlotState(key(week), "m", "omri", !reviewed, "", reviewed, false, "Omri", t0 + week * 7 * day + 1, loc, use)

    private fun next(s: Schedule, admins: List<Administration>, states: List<SlotState> = emptyList()) =
        ScheduleNotes.nextLabel(s, admins, states)

    @Test fun startsWhereItWasSet() {
        assertEquals("#1 left", next(sched(), emptyList()))
        assertEquals("#3 right", next(sched(startLoc = 1, startUse = 2), emptyList()))
    }

    @Test fun eachRecordedDoseMovesItOnAndWrapsAround() {
        val s = sched()
        assertEquals("#2 right", next(s, listOf(dose("a", 1))))
        assertEquals("#4 right", next(s, listOf(dose("a", 1), dose("b", 2), dose("c", 3))))
        assertEquals("#1 left", next(s, (1..4).map { dose("d$it", it) }))
    }

    @Test fun deletedAndEarlierDosesDontCount() {
        val s = sched()
        val before = dose("old", 0).copy(recordedAt = t0 - 5, givenAt = t0 - 5)
        assertEquals("#1 left", next(s, listOf(before, dose("x", 1, deleted = true))))
    }

    @Test fun skippingMovesOnlyWhatWasTicked() {
        val s = sched()
        assertEquals("#1 left", next(s, emptyList(), listOf(skip(1, loc = false, use = false))))
        assertEquals("#1 right", next(s, emptyList(), listOf(skip(1, loc = true, use = false))))
        assertEquals("#2 left", next(s, emptyList(), listOf(skip(1, loc = false, use = true))))
        assertEquals("#2 right", next(s, emptyList(), listOf(skip(1, loc = true, use = true, reviewed = true))))
    }

    @Test fun aMissedDoseRecordedLaterCountsOnce() {
        val s = sched()
        assertEquals("#2 right", next(s, listOf(dose("a", 1)), listOf(skip(1, loc = true, use = true, reviewed = true))))
    }

    @Test fun aChangedDoseIsFollowedOn() {
        val s = sched()
        // Recorded on the right as #3 instead of #1 left: the next is #4 left.
        assertEquals("#4 left", next(s, listOf(dose("a", 1, loc = 1, use = 2))))
    }

    @Test fun eachDoseKeepsWhatItUsed() {
        val s = sched(fixed = "with food")
        val admins = listOf(dose("a", 1), dose("b", 2))
        assertEquals("with food · #1 left", ScheduleNotes.labelOf(admins[0], listOf(s), admins, emptyList()))
        assertEquals("with food · #2 right", ScheduleNotes.labelOf(admins[1], listOf(s), admins, emptyList()))
    }

    @Test fun onlyTheOptionsThatAreOn() {
        assertEquals("right", next(sched(uses = 0, startLoc = 1), emptyList()))
        assertEquals("#2", next(sched(locs = emptyList(), startUse = 1), emptyList()))
        assertEquals("with food", next(sched(locs = emptyList(), uses = 0, fixed = "with food"), emptyList()))
        assertEquals("", next(sched(locs = emptyList(), uses = 0), emptyList()))
    }
}
