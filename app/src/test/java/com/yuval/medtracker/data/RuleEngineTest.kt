package com.yuval.medtracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {
    private val h = 3_600_000L
    private val base = 1_000_000_000_000L

    /** Paracetamol–Nurofen: 3 h apart, in either order. */
    private val rels = listOf(MedRelationship(MedRelationship.idFor("para", "nurofen"), "para", "nurofen", 3.0))
    private fun rel(medId: String) = rels.relatedTo(medId) { it }

    private fun med(id: String, interval: Double? = null, capN: Int? = null, capH: Double? = null, type: String? = "fever") =
        Medication(id, id, type, "ml", emptyList(), "", interval, capN, capH, false, true, emptyMap())

    private fun admin(id: String, medId: String, at: Long, deleted: Boolean = false) = Administration(
        id, "kid", medId, medId, "fever", "5", "ml", at, "u1", "Sam", "u1", "Sam", at, "", null,
        emptyList(), false, deleted, emptyList(),
    )

    @Test fun ownIntervalViolatedAndClearTime() {
        // Spec scenario: last recorded 13:05, 6 h rule, recording at 16:20.
        val para = med("para", interval = 6.0)
        val last = admin("a1", "para", base)
        val at = base + 3 * h + 15 * 60_000
        val lines = RuleEngine.evaluate(para, emptyList(), listOf(last), at)
        val own = lines.single { it.kind == RuleKind.OWN_INTERVAL }
        assertTrue(own.violated)
        assertEquals(base + 6 * h, own.clearFrom)
        assertEquals(base + 6 * h, RuleEngine.nextClearTime(para, emptyList(), listOf(last), at))
    }

    @Test fun noViolationAfterInterval() {
        val para = med("para", interval = 6.0)
        val lines = RuleEngine.evaluate(para, emptyList(), listOf(admin("a1", "para", base)), base + 6 * h)
        assertFalse(lines.single().violated)
        assertNull(RuleEngine.nextClearTime(para, emptyList(), listOf(admin("a1", "para", base)), base + 6 * h))
    }

    @Test fun deletedEntriesIgnored() {
        val para = med("para", interval = 6.0)
        val lines = RuleEngine.evaluate(para, emptyList(), listOf(admin("a1", "para", base, deleted = true)), base + h)
        assertFalse(lines.single().violated)
    }

    @Test fun relationshipIsBidirectional() {
        val nurofen = med("nurofen")
        val para = med("para")
        val line = RuleEngine.evaluate(nurofen, rel("nurofen"), listOf(admin("a1", "para", base)), base + 2 * h)
            .single { it.kind == RuleKind.MED_RELATIONSHIP }
        assertTrue(line.violated)
        assertEquals("para", line.relatedName)
        assertEquals(base + 3 * h, line.clearFrom)
        // And the other way round, from the same single relationship.
        val back = RuleEngine.evaluate(para, rel("para"), listOf(admin("b1", "nurofen", base)), base + h)
            .single { it.kind == RuleKind.MED_RELATIONSHIP }
        assertTrue(back.violated)
    }

    @Test fun relationshipIgnoresSameMedicationAndUnrelatedOnes() {
        val para = med("para")
        val line = RuleEngine.evaluate(para, rel("para"), listOf(admin("a1", "para", base), admin("c1", "aspirin", base)), base + h)
            .single { it.kind == RuleKind.MED_RELATIONSHIP }
        assertFalse(line.violated)
    }

    @Test fun relationshipsDontChain() {
        // A–B and B–C don't make A–C.
        val chain = listOf(
            MedRelationship("ab", "a", "b", 4.0),
            MedRelationship("bc", "b", "c", 4.0),
        )
        assertEquals(listOf("b"), chain.relatedTo("a") { it }.map { it.medicationId })
        val lines = RuleEngine.evaluate(med("a"), chain.relatedTo("a") { it }, listOf(admin("x", "c", base)), base + h)
        assertTrue(lines.none { it.violated })
        assertEquals(setOf("a", "c"), chain.relatedTo("b") { it }.map { it.medicationId }.toSet())
    }

    @Test fun eachRelationshipHasItsOwnHours() {
        val multi = listOf(MedRelationship("pn", "para", "nurofen", 3.0), MedRelationship("pa", "para", "aspirin", 6.0))
        val hist = listOf(admin("n", "nurofen", base), admin("a", "aspirin", base))
        val lines = RuleEngine.evaluate(med("para"), multi.relatedTo("para") { it }, hist, base + 4 * h)
        assertFalse(lines.single { it.relatedName == "nurofen" }.violated)
        assertTrue(lines.single { it.relatedName == "aspirin" }.violated)
    }

    @Test fun backdatingBeforeLaterEntryIsChecked() {
        val para = med("para", interval = 6.0)
        val line = RuleEngine.evaluate(para, emptyList(), listOf(admin("a1", "para", base)), base - h).single()
        assertTrue(line.violated)
        assertTrue(line.referenceIsLater)
    }

    @Test fun windowCapRolling() {
        val para = med("para", capN = 4, capH = 24.0)
        val hist = listOf(0L, 4L, 8L, 12L).mapIndexed { i, hrs -> admin("a$i", "para", base + hrs * h) }
        val at = base + 16 * h
        val cap = RuleEngine.evaluate(para, emptyList(), hist, at).single()
        assertTrue(cap.violated)
        assertEquals(4, cap.countInWindow)
        // The oldest (at base) ages out of the 24 h window at base + 24 h.
        assertEquals(base + 24 * h, cap.clearFrom)

        val three = RuleEngine.evaluate(para, emptyList(), hist.drop(1), at).single()
        assertFalse(three.violated)
        assertEquals(3, three.countInWindow)
    }

    @Test fun nextClearIsLatestOfAllRules() {
        val para = med("para", interval = 2.0)
        val hist = listOf(admin("a1", "para", base), admin("b1", "nurofen", base + h))
        // Own interval clears at base+2h, the relationship (3 h after nurofen) at base+4h.
        assertEquals(base + 4 * h, RuleEngine.nextClearTime(para, rel("para"), hist, base + 90 * 60_000))
    }

    @Test fun recentDuplicateWithin15Minutes() {
        val hist = listOf(admin("a1", "para", base))
        assertNotNull(RuleEngine.recentDuplicate("para", hist, base + 4 * 60_000))
        assertNull(RuleEngine.recentDuplicate("para", hist, base + 16 * 60_000))
        assertNull(RuleEngine.recentDuplicate("nurofen", hist, base + 4 * 60_000))
    }
}
