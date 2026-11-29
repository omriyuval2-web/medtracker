package com.yuval.medtracker.data

/**
 * A relationship rule between two specific medications: at least [hours] between a dose of one
 * and a dose of the other, in either order, for the same recipient. It is one shared record, so
 * it shows on both medications' pages. Only direct pairs count (A–B and B–C don't make A–C).
 */
data class MedRelationship(
    val id: String,
    val medA: String,
    val medB: String,
    val hours: Double,
) {
    /** The other medication in this pair, or null if [medId] isn't in it. */
    fun other(medId: String): String? = when (medId) {
        medA -> medB
        medB -> medA
        else -> null
    }

    companion object {
        /** One document per pair, whichever side it was created from. */
        fun idFor(a: String, b: String): String = listOf(a, b).sorted().joinToString("__")
    }
}

/** One relationship as seen from a medication: the other medication and the hours. */
data class RelatedMed(val relationshipId: String, val medicationId: String, val name: String, val hours: Double)

/** The relationships of [medId] with hours above 0, the other medication's name from [nameOf]. */
fun List<MedRelationship>.relatedTo(medId: String, nameOf: (String) -> String?): List<RelatedMed> =
    mapNotNull { r ->
        val other = r.other(medId) ?: return@mapNotNull null
        if (other == medId || r.hours <= 0) return@mapNotNull null
        val name = nameOf(other) ?: return@mapNotNull null
        RelatedMed(r.id, other, name, r.hours)
    }.sortedBy { it.name.lowercase() }
