package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WidgetPlannerTest {
    private val zone = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 12, 10)
    private fun at(h: Int, m: Int = 0, d: LocalDate = day) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    private fun rec(id: String, name: String) = Recipient(id, name, RecipientKind.PERSON, 0, "", false, null, null, null)
    private fun med(id: String, interval: Double? = null) =
        Medication(id, id, null, "pill", emptyList(), "", interval, null, null, false, true, emptyMap())

    private fun sched(id: String, rid: String, med: String, vararg parts: DayPart) = Schedule(
        id, rid, med, med, ScheduleKind.ONGOING, null, day.minusDays(5), parts.first(),
        listOf(ScheduleVersion(day.minusDays(5), parts.associateWith { ScheduleDose("1", "") })),
        ScheduleStatus.ACTIVE, emptyList(), null, 0, 0, "Omri",
    )

    private fun admin(id: String, rid: String, med: String, t: Long, slot: String?) = Administration(
        id, rid, med, med, null, "1", "pill", t, "u", "Omri", "u", "Omri", t, "", null, emptyList(), false, false, emptyList(), slot,
    )

    private val scheds = listOf(
        sched("a", "k", "Apoquel", DayPart.MORNING),
        sched("b", "k", "Kepra", DayPart.MORNING, DayPart.MIDDAY),
        sched("c", "o", "Vitamin", DayPart.MIDDAY),
    )

    private fun input(
        now: Long,
        admins: List<Administration> = emptyList(),
        states: List<SlotState> = emptyList(),
        meds: List<Medication> = listOf(med("Apoquel"), med("Kepra"), med("Vitamin")),
        schedules: List<Schedule> = scheds,
    ) = PlannerInput(
        now, zone, "u", NotificationSettings(), DayPartSettings(), listOf(rec("k", "Kaizy"), rec("o", "Omri")),
        meds, emptyList(), schedules, states.associateBy { it.key }, admins, recipientOrder = listOf("o", "k"),
    )

    private val both = setOf("k", "o")
    private fun show(i: PlannerInput, who: Set<String> = both, recent: Set<String> = emptySet()) =
        WidgetPlanner.groups(WidgetPlanner.snapshot(i), who, recent).map { g ->
            "${g.recipientId} ${g.part.key}${if (g.missed) " missed" else ""}: ${g.rows.joinToString { it.name }}"
        }

    @Test fun dueDosesAreGrouped() = assertEquals(listOf("k morning: Apoquel, Kepra"), show(input(at(8))))

    @Test fun missedComesFirstThenTheMembersOrder() =
        assertEquals(listOf("k morning missed: Apoquel, Kepra", "o midday: Vitamin", "k midday: Kepra"), show(input(at(12))))

    @Test fun onlyTickedRecipients() = assertEquals(listOf("o midday: Vitamin"), show(input(at(12)), setOf("o")))

    @Test fun recordedDosesLeaveUnlessJustRecorded() {
        val i = input(at(8), listOf(admin("x", "k", "Apoquel", at(7), ScheduleEngine.slotKey("a", day, DayPart.MORNING))))
        assertEquals(listOf("k morning: Kepra"), show(i))
        assertEquals(listOf("k morning: Apoquel, Kepra"), show(i, recent = setOf("x")))
        assertEquals(1, WidgetPlanner.groups(WidgetPlanner.snapshot(i), both, setOf("x")).single().open.size)
        assertEquals(listOf("Kepra"), WidgetPlanner.openViews(i).map { it.schedule.medicationId })
    }

    @Test fun skippedAndLeftAsNotRecordedAreNotShown() {
        fun st(s: String, skipped: Boolean) =
            SlotState(ScheduleEngine.slotKey(s, day, DayPart.MORNING), s, "k", skipped, "", !skipped, false, "Omri", at(11))
        assertEquals(emptyList<String>(), show(input(at(12), states = listOf(st("a", true), st("b", false))), setOf("k")).filter { "missed" in it })
    }

    @Test fun ruleIsFlaggedForTheDoseGroupAndRecipient() {
        val meds = listOf(med("Apoquel", 6.0), med("Kepra"), med("Vitamin"))
        val s = WidgetPlanner.snapshot(input(at(8), listOf(admin("x", "k", "Apoquel", at(5), null)), meds = meds))
        assertTrue(s.rows.single { it.name == "Apoquel" }.breaksRule)
        assertFalse(s.rows.single { it.name == "Kepra" }.breaksRule)
        assertEquals(setOf(WidgetPlanner.groupId("k", DayPart.MORNING, false)), s.ruleGroups)
        assertEquals(setOf("k"), s.ruleRecipients)
    }

    @Test fun dosesThatClashOnlyTogetherFlagTheGroupNotTheRows() {
        val two = listOf(sched("a", "k", "Apoquel", DayPart.MORNING), sched("d", "k", "Apoquel", DayPart.MORNING))
        val s = WidgetPlanner.snapshot(input(at(8), meds = listOf(med("Apoquel", 6.0)), schedules = two))
        assertTrue(s.rows.none { it.breaksRule })
        assertEquals(1, s.ruleGroups.size)
    }

    @Test fun nextIsTheNextWindowToOpen() {
        val s = WidgetPlanner.snapshot(input(at(17)))
        assertEquals(WidgetNext(DayPart.MORNING, at(6, d = day.plusDays(1))), s.next["k"])
        assertEquals(WidgetNext(DayPart.MIDDAY, at(11, d = day.plusDays(1))), s.next["o"])
    }

    @Test fun redrawnWhenAWindowOpensOrCloses() {
        assertEquals(at(6), WidgetPlanner.nextChange(input(at(1))))
        assertEquals(at(11), WidgetPlanner.nextChange(input(at(8))))
        assertEquals(at(6, d = day.plusDays(1)), WidgetPlanner.nextChange(input(at(20))))
    }
}
