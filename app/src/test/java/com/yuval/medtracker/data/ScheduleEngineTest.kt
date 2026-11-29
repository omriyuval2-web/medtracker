package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ScheduleEngineTest {
    private val zone = ZoneOffset.UTC
    private val settings = DayPartSettings()
    private val start = LocalDate.of(2026, 11, 10)
    private val dose = ScheduleDose("5", "ml")

    private fun ms(date: LocalDate, h: Int, m: Int = 0) = date.atTime(h, m).toInstant(zone).toEpochMilli()

    private fun schedule(
        kind: ScheduleKind,
        parts: List<DayPart>,
        days: Int? = null,
        first: DayPart = parts.first(),
        pauses: List<SchedulePause> = emptyList(),
        endedAt: Long? = null,
        extra: Int = 0,
        versions: List<ScheduleVersion>? = null,
    ) = Schedule(
        id = "s1", recipientId = "kid", medicationId = "abx", medicationName = "Antibiotic X",
        kind = kind, days = days, startDate = start, firstPart = first,
        versions = versions ?: listOf(ScheduleVersion(start, parts.associateWith { dose })),
        status = if (endedAt != null) ScheduleStatus.ENDED else ScheduleStatus.ACTIVE,
        pauses = pauses, endedAt = endedAt, extraSlots = extra, createdAt = 0, createdByName = "Sam",
    )

    private fun admin(id: String, slotKey: String?, at: Long) = Administration(
        id, "kid", "abx", "Antibiotic X", null, "5", "ml", at, "u1", "Sam", "u1", "Sam", at, "", null,
        emptyList(), false, false, emptyList(), slotKey,
    )

    @Test fun courseCreatesDaysTimesPartsSlots() {
        val s = schedule(ScheduleKind.COURSE, listOf(DayPart.MORNING, DayPart.EVENING), days = 5)
        val slots = ScheduleEngine.courseSequence(s, settings, zone)
        assertEquals(10, slots.size)
        assertEquals(DayPart.MORNING, slots.first().part)
        assertEquals(start.plusDays(4), slots.last().date)
        assertEquals(DayPart.EVENING, slots.last().part)
    }

    @Test fun courseStartingAtSecondSlotShiftsEnd() {
        val s = schedule(ScheduleKind.COURSE, listOf(DayPart.MORNING, DayPart.EVENING), days = 5, first = DayPart.EVENING)
        val slots = ScheduleEngine.courseSequence(s, settings, zone)
        assertEquals(10, slots.size)
        assertEquals(DayPart.EVENING, slots.first().part)
        assertEquals(start.plusDays(5), slots.last().date)
        assertEquals(DayPart.MORNING, slots.last().part)
    }

    @Test fun windowsAreTheSameWhateverPartsAScheduleUses() {
        val noMidday = schedule(ScheduleKind.ONGOING, listOf(DayPart.MORNING, DayPart.EVENING))
        val m = ScheduleEngine.slots(noMidday, settings, start, start, emptySet(), zone).first { it.part == DayPart.MORNING }
        assertEquals(ms(start, 6), m.windowStart)
        assertEquals(ms(start, 11), m.windowEnd)
        val e = ScheduleEngine.slots(noMidday, settings, start, start, emptySet(), zone).first { it.part == DayPart.EVENING }
        assertEquals(ms(start, 16), e.windowStart)
        assertEquals(ms(start, 22), e.windowEnd)
    }

    @Test fun slotStatuses() {
        val s = schedule(ScheduleKind.ONGOING, listOf(DayPart.EVENING))
        val slot = ScheduleEngine.slots(s, settings, start, start, emptySet(), zone).single()
        assertEquals(SlotStatus.UPCOMING, ScheduleEngine.status(slot, ms(start, 15), null, null))
        assertEquals(SlotStatus.DUE, ScheduleEngine.status(slot, ms(start, 17), null, null))
        assertEquals(SlotStatus.NOT_RECORDED, ScheduleEngine.status(slot, ms(start, 23), null, null))
        val skipped = SlotState(slot.key, "s1", "kid", true, "", false, false, "Sam", 0)
        assertEquals(SlotStatus.SKIPPED, ScheduleEngine.status(slot, ms(start, 23), null, skipped))
        val a = admin("a1", slot.key, ms(start, 19))
        assertEquals(SlotStatus.RECORDED, ScheduleEngine.status(slot, ms(start, 23), a, skipped))
    }

    @Test fun ongoingStartsAtFirstSlotAndRunsDaily() {
        val s = schedule(ScheduleKind.ONGOING, listOf(DayPart.MORNING, DayPart.EVENING), first = DayPart.EVENING)
        val slots = ScheduleEngine.slots(s, settings, start.minusDays(2), start.plusDays(2), emptySet(), zone)
        assertEquals(1 + 2 + 2, slots.size)
        assertEquals(DayPart.EVENING, slots.first().part)
        assertEquals(start, slots.first().date)
    }

    @Test fun pauseRemovesOpenAndLaterSlotsUntilResume() {
        val pausedAt = ms(start, 10)
        val resumedAt = ms(start.plusDays(1), 23)
        val s = schedule(ScheduleKind.ONGOING, listOf(DayPart.MORNING, DayPart.EVENING), pauses = listOf(SchedulePause(pausedAt, resumedAt)))
        val keys = ScheduleEngine.slots(s, settings, start, start.plusDays(2), emptySet(), zone).map { it.date to it.part }
        // Day 1 Morning (06-11, still open at 10:00) and everything until the resume is gone.
        assertEquals(listOf(start.plusDays(2) to DayPart.MORNING, start.plusDays(2) to DayPart.EVENING), keys)
    }

    @Test fun recordedSlotSurvivesPause() {
        val s0 = schedule(ScheduleKind.ONGOING, listOf(DayPart.MORNING))
        val key = ScheduleEngine.slotKey("s1", start, DayPart.MORNING)
        val s = s0.copy(pauses = listOf(SchedulePause(ms(start, 9), null)), status = ScheduleStatus.PAUSED)
        val slots = ScheduleEngine.slots(s, settings, start, start.plusDays(1), setOf(key), zone)
        assertEquals(listOf(key), slots.map { it.key })
    }

    @Test fun endingEarlyKeepsClosedSlots() {
        val s = schedule(ScheduleKind.COURSE, listOf(DayPart.MORNING, DayPart.EVENING), days = 3, endedAt = ms(start.plusDays(1), 15))
        val slots = ScheduleEngine.courseSlots(s, settings, emptySet(), zone)
        // Day 1 both, day 2 Morning (closed at 11:00). Day 2 Evening was still open.
        assertEquals(3, slots.size)
    }

    @Test fun courseEndsWhenEverySlotIsResolved() {
        val s = schedule(ScheduleKind.COURSE, listOf(DayPart.EVENING), days = 2)
        val rec = mapOf<String, Administration>()
        val viewsDuring = ScheduleEngine.courseSlots(s, settings, emptySet(), zone).map { ScheduleEngine.view(it, s, ms(start.plusDays(1), 10), rec, emptyMap()) }
        assertEquals(ScheduleStatus.ACTIVE, ScheduleEngine.effectiveStatus(s, viewsDuring))
        val viewsAfter = ScheduleEngine.courseSlots(s, settings, emptySet(), zone).map { ScheduleEngine.view(it, s, ms(start.plusDays(2), 10), rec, emptyMap()) }
        assertEquals(ScheduleStatus.ENDED, ScheduleEngine.effectiveStatus(s, viewsAfter))
    }

    @Test fun addSlotAppendsNextDayPart() {
        val s = schedule(ScheduleKind.COURSE, listOf(DayPart.MORNING, DayPart.EVENING), days = 2)
        assertEquals(start.plusDays(2) to DayPart.MORNING, ScheduleEngine.nextAfterLast(s, settings, zone))
        val extended = s.copy(extraSlots = 1)
        val last = ScheduleEngine.courseSequence(extended, settings, zone).last()
        assertEquals(start.plusDays(2), last.date)
        assertEquals(DayPart.MORNING, last.part)
    }

    @Test fun editFromDateChangesDosesFromThatDay() {
        val v1 = ScheduleVersion(start, mapOf(DayPart.MIDDAY to ScheduleDose("1", "pill")))
        val v2 = ScheduleVersion(start.plusDays(2), mapOf(DayPart.MIDDAY to ScheduleDose("½", "pill"), DayPart.EVENING to ScheduleDose("1", "pill")))
        val s = schedule(ScheduleKind.ONGOING, listOf(DayPart.MIDDAY), versions = listOf(v1, v2))
        val slots = ScheduleEngine.slots(s, settings, start, start.plusDays(2), emptySet(), zone)
        assertEquals(listOf("1", "1", "½", "1"), slots.map { it.dose.amount })
        assertEquals(DayPart.EVENING, slots.last().part)
    }

    @Test fun slotKeyRoundTrips() {
        val key = ScheduleEngine.slotKey("abc123", start, DayPart.ONCE)
        val p = ScheduleEngine.parseKey(key)!!
        assertEquals("abc123", p.scheduleId)
        assertEquals(start, p.date)
        assertEquals(DayPart.ONCE, p.part)
        assertNull(ScheduleEngine.parseKey("nonsense"))
    }

    @Test fun recordedSlotsUseEarliestLiveEntry() {
        val key = "s1_2026-11-10_morning"
        val rec = ScheduleEngine.recordedSlots(listOf(admin("b", key, 20), admin("a", key, 10), admin("c", null, 5)))
        assertEquals("a", rec.getValue(key).id)
        assertEquals(1, rec.size)
    }

    @Test fun dosesOutsideSchedulesGoToTheirDayPart() {
        assertEquals(DayPart.MORNING, settings.partAt(3 * 60))
        assertEquals(DayPart.MORNING, settings.partAt(10 * 60 + 59))
        assertEquals(DayPart.MIDDAY, settings.partAt(11 * 60))
        assertEquals(DayPart.EVENING, settings.partAt(16 * 60))
        assertEquals(DayPart.EVENING, settings.partAt(23 * 60 + 30))
        val gap = settings.copy(middayEnd = 14 * 60, eveningStart = 17 * 60)
        assertEquals(DayPart.MIDDAY, gap.partAt(15 * 60))
        assertEquals(DayPart.EVENING, gap.partAt(16 * 60 + 30))
    }

    @Test fun everyFewDaysCourseCountsDoses() {
        val s = schedule(ScheduleKind.COURSE, listOf(DayPart.ONCE), days = 4).copy(everyDays = 3)
        val slots = ScheduleEngine.courseSequence(s, settings, zone)
        assertEquals(listOf(0L, 3L, 6L, 9L).map { start.plusDays(it) }, slots.map { it.date })
        assertEquals(start.plusDays(12) to DayPart.ONCE, ScheduleEngine.nextAfterLast(s, settings, zone))
        assertEquals(10, s.lengthDays)
    }

    @Test fun everyFewDaysOngoingKeepsFixedDates() {
        val s = schedule(ScheduleKind.ONGOING, listOf(DayPart.ONCE)).copy(everyDays = 3)
        val dates = ScheduleEngine.slots(s, settings, start.plusDays(1), start.plusDays(10), emptySet(), zone).map { it.date }
        assertEquals(listOf(3L, 6L, 9L).map { start.plusDays(it) }, dates)
        assertEquals(start.plusDays(6), ScheduleEngine.nextDoseDate(s, start.plusDays(4)))
        assertEquals(start.plusDays(6), ScheduleEngine.nextDoseDate(s, start.plusDays(6)))
        assertEquals(start, ScheduleEngine.nextDoseDate(s, start.minusDays(2)))
    }

    @Test fun todayRowsWaitingFirstThenByWhenHandled() {
        val s = schedule(ScheduleKind.ONGOING, listOf(DayPart.MORNING))
        val slot = ScheduleEngine.slots(s, settings, start, start, emptySet(), zone).single()
        val due = SlotView(slot, s, SlotStatus.DUE, null, null)
        val rec = SlotView(slot, s, SlotStatus.RECORDED, admin("a", slot.key, ms(start, 8)), null)
        val skip = SlotView(slot, s, SlotStatus.SKIPPED, null, SlotState(slot.key, "s1", "kid", true, "", false, false, "Sam", ms(start, 7)))
        val left = SlotView(slot, s, SlotStatus.NOT_RECORDED, null, SlotState(slot.key, "s1", "kid", false, "", true, false, "Sam", ms(start, 12)))
        val missed = SlotView(slot, s, SlotStatus.NOT_RECORDED, null, null)
        val extra = admin("x", null, ms(start, 9))
        val rows = todayRows(listOf(rec, skip, due, left), listOf(extra))
        assertEquals(listOf(RowTone.DUE, RowTone.SKIPPED, RowTone.RECORDED, RowTone.RECORDED, RowTone.SKIPPED), rows.map { it.tone })
        assertEquals(RowTone.MISSED, missed.tone())
        assertTrue(missed.waiting() && !left.waiting())
    }

    @Test fun defaultDayPartsHaveNoProblems() {
        assertTrue(settings.problems().isEmpty())
        assertEquals(22 * 60, settings.lastClose)
        val bad = settings.copy(morningEnd = 12 * 60)
        assertTrue(DayPartProblem.MORNING_MIDDAY_OVERLAP in bad.problems())
        val badReminder = settings.copy(eveningReminder = 15 * 60)
        assertTrue(DayPartProblem.EVENING_REMINDER in badReminder.problems())
    }
}
