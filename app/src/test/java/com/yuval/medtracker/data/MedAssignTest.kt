package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MedAssignTest {
    private fun med(name: String, vararg forIds: String, archived: Boolean = false) =
        Medication(name, name, null, "tablet", emptyList(), "", null, null, null, archived, true, emptyMap(), null, forIds.toList())

    @Test fun unassignedIsForEveryoneAssignedOnlyForItsRecipients() {
        assertTrue(med("Paracetamol").isFor("yuval"))
        assertTrue(med("Kepra", "kaizy").isFor("kaizy"))
        assertFalse(med("Kepra", "kaizy").isFor("yuval"))
        assertTrue(med("Ibuprofen", "yuval", "noa").isFor("noa"))
    }

    @Test fun matchesExistingNamesFromThreeLettersExactFirst() {
        val meds = listOf(med("Phenobarbital", "kaizy"), med("Pheno"), med("Kepra", "kaizy"), med("Phenergan", archived = true))
        assertEquals(emptyList<Medication>(), matchingMedications("ph", meds))
        assertEquals(listOf("Pheno", "Phenobarbital"), matchingMedications(" PHENO ", meds).map { it.name })
        assertEquals(listOf("Kepra"), matchingMedications("kepra 500", meds).map { it.name })
        assertEquals(emptyList<Medication>(), matchingMedications("Phenergan", meds))
    }
}
