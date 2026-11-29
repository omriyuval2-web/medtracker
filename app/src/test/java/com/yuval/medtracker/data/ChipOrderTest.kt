package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** The user's example: default order 1–5, recipients 3 and 5 have pips. */
class ChipOrderTest {
    private val ids = listOf("1", "2", "3", "4", "5")
    private val default = listOf("1", "2", "3", "4", "5")

    @Test fun noPipsUsesDefaultOrder() {
        assertEquals(default, ChipOrder.sort(ids, emptySet(), default, emptyList()))
    }

    @Test fun pipsComeFirstInDefaultOrder() {
        assertEquals(listOf("3", "5", "1", "2", "4"), ChipOrder.sort(ids, setOf("3", "5"), default, emptyList()))
    }

    @Test fun todaysDragOverridesPips() {
        // Moving 1 to the second position: 3, 1, 5, 2, 4.
        val day = listOf("3", "1", "5", "2", "4")
        assertEquals(day, ChipOrder.sort(ids, setOf("3", "5"), default, day))
    }

    @Test fun afterMidnightBackToPipsFirst() {
        // Today's order no longer applies (the caller passes an empty day order after midnight).
        assertEquals(listOf("3", "5", "1", "2", "4"), ChipOrder.sort(ids, setOf("3", "5"), default, emptyList()))
    }

    @Test fun newRecipientGoesAfterTheOthers() {
        val withNew = ids + "6"
        assertEquals(listOf("3", "1", "5", "2", "4", "6"), ChipOrder.sort(withNew, setOf("3", "5"), default, listOf("3", "1", "5", "2", "4")))
    }
}
