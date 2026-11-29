package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedIconTest {
    @Test fun readsAmounts() {
        assertEquals(0.5, DoseUnits.parseAmount("½")!!, 0.0)
        assertEquals(1.5, DoseUnits.parseAmount("1½")!!, 0.0)
        assertEquals(1.5, DoseUnits.parseAmount("1 1/2")!!, 0.0)
        assertEquals(0.5, DoseUnits.parseAmount("1/2")!!, 0.0)
        assertEquals(2.5, DoseUnits.parseAmount("2,5")!!, 0.0)
        assertNull(DoseUnits.parseAmount("a bit"))
    }

    @Test fun pillsDrawnUpToThreeThenTimes() {
        assertEquals(DosePicture.Count(0, true), DoseUnits.picture("½", "tablet"))
        assertEquals(DosePicture.Count(1, false), DoseUnits.picture("1", "pill"))
        assertEquals(DosePicture.Count(1, true), DoseUnits.picture("1.5", "tablets"))
        assertEquals(DosePicture.Count(2, true), DoseUnits.picture("2½", "Capsule"))
        assertEquals(DosePicture.Count(3, false), DoseUnits.picture("3", "tablet"))
        assertEquals(DosePicture.Times("4"), DoseUnits.picture("4", "tablet"))
        assertEquals(DosePicture.Times("1.25"), DoseUnits.picture("1.25", "tablet"))
    }

    @Test fun dropsOneOrTwoThenTimesAndNoHalves() {
        assertEquals(DosePicture.Count(1, false), DoseUnits.picture("1", "drop"))
        assertEquals(DosePicture.Count(2, false), DoseUnits.picture("2", "drops"))
        assertEquals(DosePicture.Times("3"), DoseUnits.picture("3", "drops"))
        assertEquals(DosePicture.Times("1.5"), DoseUnits.picture("1.5", "drops"))
    }

    @Test fun otherUnitsAreNotCounted() {
        assertNull(DoseUnits.picture("5", "ml"))
        assertNull(DoseUnits.picture("200", "mg"))
    }

    @Test fun iconRoundTripsThroughItsStoredFields() {
        val icon = MedIcon(IconShape.CAPSULE, IconSize.SMALL, "blue", "white")
        assertEquals(icon, MedIcon.fromMap(icon.toMap()))
        // Unknown colours fall back safely; unknown shapes mean no icon.
        assertEquals("white", MedIcon.fromMap(mapOf("shape" to "oval", "color" to "teal"))!!.color)
        assertNull(MedIcon.fromMap(mapOf("shape" to "star")))
    }
}
