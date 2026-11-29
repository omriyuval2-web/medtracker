package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class NotificationPlannerTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 11, 12)
    private fun ms(h: Int, m: Int = 0, d: LocalDate = day) = d.atTime(h, m).toInstant(zone).toEpochMilli()
    private val h = 3_600_000L

    private val rex = Recipient("rex", "Rex", RecipientKind.PET, 0, "", false, null, null, null)
    private fun med(id: String, interval: Double? = null, type: String? = null) =
        Medication(id, id.replaceFirstChar { it.uppercase() }, type, "pill", emptyList(), "", interval, null, null, false, true, emptyMap())

    private val feno = med("feno")
    private val kepra = med("kepra")

    private fun schedule(id: String, medId: String, parts: List<DayPart>) = Schedule(
        id, "rex", medId, medId, ScheduleKind.ONGOING, null, day.minusDays(3), parts.first(),
        listOf(ScheduleVersion(day.minusDays(3), parts.associateWith { ScheduleDose("1", "pill") })),
        ScheduleStatus.ACTIVE, emptyList(), null, 0, 0, "Sam",
    )

    private val sFeno = schedule("s1", "feno", listOf(DayPart.MORNING, DayPart.EVENING))
    private val sKepra = schedule("s2", "kepra", listOf(DayPart.MORNING, DayPart.EVENING))

    private fun admin(id: String, medId: String, at: Long, slotKey: String? = null, by: String = "me", notify: NotifyClear? = null) =
        Administration(
            id, "rex", medId, medId, null, "1", "pill", at, by, "Sam", by, "Sam", at, "", null,
            emptyList(), false, false, emptyList(), slotKey, notify,
        )

    private fun input(
        now: Long,
        settings: NotificationSettings = NotificationSettings(),
        admins: List<Administration> = emptyList(),
        states: Map<String, SlotState> = emptyMap(),
        meds: List<Medication> = listOf(feno, kepra),
    ) = PlannerInput(
        now, zone, "me", settings, DayPartSettings(), listOf(rex), meds, emptyList(),
        listOf(sFeno, sKepra), states, admins,
    )

    @Test fun nothingWhenNothingIsTurnedOn() {
        val plan = NotificationPlanner.plan(input(ms(8, 30), admins = listOf(admin("a", "feno", ms(8)))))
        assertTrue(plan.isEmpty())
    }

    @Test fun oneReminderPerRecipientAndDayPart() {
        val s = NotificationSettings(remindSchedules = listOf("s1"))
        val plan = NotificationPlanner.plan(input(ms(8, 5), s))
        val morning = plan.single { it.kind == NotifKind.SCHEDULE_REMINDER && it.part == DayPart.MORNING && it.active }
        // Grouped: both of Rex's morning doses, even though only one schedule is opted in.
        assertEquals(2, morning.count)
        assertEquals(ms(8), morning.at)
        assertTrue(morning.recordable)
    }

    @Test fun reminderClearsWhenTheGroupIsRecorded() {
        val s = NotificationSettings(remindSchedules = listOf("s1"))
        val k1 = ScheduleEngine.slotKey("s1", day, DayPart.MORNING)
        val k2 = ScheduleEngine.slotKey("s2", day, DayPart.MORNING)
        val one = NotificationPlanner.plan(input(ms(9), s, admins = listOf(admin("a", "feno", ms(8, 30), k1))))
            .single { it.key.endsWith("morning") && it.key.contains(day.toString()) }
        assertEquals(1, one.count) // Kepra still open, so the reminder stays.
        val skipped = mapOf(k2 to SlotState(k2, "s2", "rex", true, "", false, false, "Juli", ms(8, 40)))
        val none = NotificationPlanner.plan(input(ms(9), s, admins = listOf(admin("a", "feno", ms(8, 30), k1)), states = skipped))
        assertTrue(none.none { it.kind == NotifKind.SCHEDULE_REMINDER && it.key.contains("${day}_morning") })
    }

    @Test fun noRecordButtonWhenADoseWouldViolateARule() {
        val s = NotificationSettings(remindSchedules = listOf("s1"))
        val fenoRule = med("feno", interval = 6.0)
        val plan = NotificationPlanner.plan(
            input(ms(8, 5), s, admins = listOf(admin("x", "feno", ms(5))), meds = listOf(fenoRule, kepra)),
        )
        val morning = plan.single { it.kind == NotifKind.SCHEDULE_REMINDER && it.active }
        assertFalse(morning.recordable)
    }

    @Test fun quietHoursHoldRemindersButNotRuleClear() {
        val s = NotificationSettings(remindSchedules = listOf("s1"), quietHours = true, quietStart = 22 * 60, quietEnd = 8 * 60 + 30)
        val plan = NotificationPlanner.plan(input(ms(7), s))
        val morning = plan.single { it.kind == NotifKind.SCHEDULE_REMINDER && it.key.contains("${day}_morning") }
        assertEquals(ms(8, 30), morning.at)

        val para = med("para", interval = 6.0)
        val a = admin("a", "para", ms(20), notify = NotifyClear.ME)
        val clear = NotificationPlanner.plan(input(ms(20, 5), s, admins = listOf(a), meds = listOf(feno, kepra, para)))
            .single { it.kind == NotifKind.RULE_CLEAR }
        assertEquals(ms(2, 0, day.plusDays(1)), clear.at) // 02:00, inside quiet hours, not held
    }

    @Test fun ruleClearForMeOrAllMembers() {
        val para = med("para", interval = 6.0)
        val meds = listOf(feno, kepra, para)
        val mine = admin("a", "para", ms(10), by = "me", notify = NotifyClear.ME)
        val theirs = admin("b", "para", ms(10), by = "juli", notify = NotifyClear.ME)
        val everyone = admin("c", "para", ms(10), by = "juli", notify = NotifyClear.ALL)
        assertEquals(1, NotificationPlanner.plan(input(ms(11), admins = listOf(mine), meds = meds)).size)
        assertTrue(NotificationPlanner.plan(input(ms(11), admins = listOf(theirs), meds = meds)).isEmpty())
        val all = NotificationPlanner.plan(input(ms(11), admins = listOf(everyone), meds = meds)).single()
        assertEquals(ms(16), all.at)
        assertFalse(all.active)
        assertTrue(NotificationPlanner.plan(input(ms(16, 1), admins = listOf(everyone), meds = meds)).single().active)
    }

    @Test fun ruleClearCancelledByALaterDoseOfARelatedMedication() {
        val para = med("para", interval = 6.0)
        val nuro = med("nuro")
        val a = admin("a", "para", ms(10), notify = NotifyClear.ME)
        val rels = listOf(MedRelationship("pn", "para", "nuro", 4.0))
        fun plan(admins: List<Administration>, r: List<MedRelationship>) = NotificationPlanner.plan(
            PlannerInput(ms(13), zone, "me", NotificationSettings(), DayPartSettings(), listOf(rex), listOf(para, nuro), emptyList(),
                emptyList(), emptyMap(), admins, r),
        )
        val later = admin("b", "nuro", ms(12))
        assertTrue(plan(listOf(a, later), rels).isEmpty())
        // Without the relationship, a later Nuro dose doesn't cancel it.
        assertEquals(1, plan(listOf(a, later), emptyList()).size)
    }

    @Test fun noRuleClearWhenNoRuleApplies() {
        val a = admin("a", "feno", ms(10), notify = NotifyClear.ME)
        assertNull(NotificationPlanner.plan(input(ms(11), admins = listOf(a))).firstOrNull())
    }

    @Test fun lastCallThirtyMinutesBeforeWindowCloses() {
        val s = NotificationSettings(remindSchedules = listOf("s1"), lastCall = true)
        val plan = NotificationPlanner.plan(input(ms(10, 40), s))
        val call = plan.single { it.kind == NotifKind.LAST_CALL && it.key.contains("${day}_morning") }
        assertEquals(ms(10, 30), call.at) // Morning closes at 11:00, with or without Midday
        assertTrue(call.active)
        assertEquals("feno", call.medicationId)
    }

    @Test fun dayEndReviewAtMembersTimeAndClearedWhenAnswered() {
        val s = NotificationSettings(dayEndReview = true, reviewTime = 21 * 60)
        val plan = NotificationPlanner.plan(input(ms(21, 10), s))
        val review = plan.single { it.kind == NotifKind.DAY_END_REVIEW && it.key == "review_$day" }
        assertEquals(ms(21), review.at)
        assertEquals(4, review.count) // morning slots not recorded + evening still due
        val k = ScheduleEngine.slotKey("s1", day, DayPart.MORNING)
        val answered = mapOf(k to SlotState(k, "s1", "rex", true, "", false, false, "Juli", ms(21, 5)))
        assertTrue(NotificationPlanner.plan(input(ms(21, 10), s, states = answered)).none { it.key == "review_$day" })
    }

    @Test fun dayEndReviewOnlyForRecipientsTheMemberKeeps() {
        val s = NotificationSettings(dayEndReview = true, reviewTime = 21 * 60, reviewOff = listOf("rex"))
        assertTrue(NotificationPlanner.plan(input(ms(21, 10), s)).none { it.kind == NotifKind.DAY_END_REVIEW })
        assertTrue(!s.reviews("rex") && NotificationSettings().reviews("rex"))
    }

    @Test fun membersOwnPartTimeAndAMedicationsOwnReminder() {
        // Morning at 07:30 for me; Kepra's morning dose at its own 09:15, separately.
        val s = NotificationSettings(remindSchedules = listOf("s1", "s2"))
            .withPartTime(DayPart.MORNING, 7 * 60 + 30)
            .withOwnTime("s2", DayPart.MORNING, 9 * 60 + 15)
        val plan = NotificationPlanner.plan(input(ms(6), s)).filter { it.kind == NotifKind.SCHEDULE_REMINDER && it.key.contains(day.toString()) && it.part == DayPart.MORNING }
        assertEquals(2, plan.size)
        val group = plan.single { it.at == ms(7, 30) }
        assertEquals(1, group.count)
        assertEquals(listOf("s1"), group.slotKeys.map { ScheduleEngine.parseKey(it)!!.scheduleId })
        val own = plan.single { it.at == ms(9, 15) }
        assertEquals(listOf("s2"), own.slotKeys.map { ScheduleEngine.parseKey(it)!!.scheduleId })
        // Clearing both goes back to the household time, all in one group.
        val back = s.withPartTime(DayPart.MORNING, null).withOwnTime("s2", DayPart.MORNING, null)
        val plan2 = NotificationPlanner.plan(input(ms(6), back)).filter { it.kind == NotifKind.SCHEDULE_REMINDER && it.key.contains(day.toString()) && it.part == DayPart.MORNING }
        assertEquals(ms(8), plan2.single().at)
        assertEquals(2, plan2.single().count)
    }

    @Test fun remindersForJustOneDayPart() {
        // Kepra morning, midday (½) and evening; reminders for the midday half pill only.
        val kepra3 = schedule("s3", "kepra", listOf(DayPart.MORNING, DayPart.MIDDAY, DayPart.EVENING))
        val all = listOf(DayPart.MORNING, DayPart.MIDDAY, DayPart.EVENING)
        val s = NotificationSettings().withRemindParts("s3", setOf(DayPart.MIDDAY), all).copy(lastCall = true)
        assertEquals(listOf("s3#midday"), s.remindSchedules)
        val input = PlannerInput(ms(6), zone, "me", s, DayPartSettings(), listOf(rex), listOf(kepra), emptyList(), listOf(kepra3), emptyMap(), emptyList())
        val plan = NotificationPlanner.plan(input).filter { it.key.contains(day.toString()) }
        assertEquals(listOf(DayPart.MIDDAY), plan.filter { it.kind == NotifKind.SCHEDULE_REMINDER }.map { it.part })
        assertEquals(listOf(DayPart.MIDDAY), plan.filter { it.kind == NotifKind.LAST_CALL }.map { it.part })
        // Choosing every part again is stored as the whole schedule.
        assertEquals(listOf("s3"), s.withRemindParts("s3", all.toSet(), all).remindSchedules)
        assertTrue(s.withRemindParts("s3", emptySet(), all).remindSchedules.isEmpty())
    }

    @Test fun nextWakeIsTheEarliestFutureTime() {
        val s = NotificationSettings(remindSchedules = listOf("s1"))
        val now = ms(7)
        val plan = NotificationPlanner.plan(input(now, s))
        assertEquals(ms(8), NotificationPlanner.nextWake(plan, now, zone))
    }

    @Test fun quietHoursAcrossMidnight() {
        val s = NotificationSettings(quietHours = true, quietStart = 22 * 60, quietEnd = 7 * 60)
        assertEquals(ms(7, 0, day.plusDays(1)), NotificationPlanner.holdForQuiet(ms(23), s, zone))
        assertEquals(ms(7), NotificationPlanner.holdForQuiet(ms(3), s, zone))
        assertEquals(ms(12), NotificationPlanner.holdForQuiet(ms(12), s, zone))
    }
}
