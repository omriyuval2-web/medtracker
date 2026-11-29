package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TodayOrderTest {
    private val m = DayPart.MORNING
    private val once = DayPart.ONCE
    private val mid = DayPart.MIDDAY
    private val eve = DayPart.EVENING

    @Test fun waitingGroupsRiseToTheTopOthersKeepTheirOrder() {
        val slots = listOf(m to false, once to true, mid to false, eve to false)
        assertEquals(listOf(once, m, mid, eve), duePartsFirst(slots))
    }

    @Test fun handledGroupReturnsToItsPlace() {
        val slots = listOf(m to false, once to false, once to false, mid to false)
        assertEquals(listOf(m, once, mid), duePartsFirst(slots))
    }

    @Test fun severalWaitingGroupsKeepTheirOrderAndOneWaitingSlotIsEnough() {
        val slots = listOf(m to true, once to false, mid to false, mid to true, eve to false, once to true)
        assertEquals(listOf(m, once, mid, eve), duePartsFirst(slots))
        assertEquals(listOf(mid, m, once), duePartsFirst(listOf(m to false, once to false, mid to true)))
    }
}
