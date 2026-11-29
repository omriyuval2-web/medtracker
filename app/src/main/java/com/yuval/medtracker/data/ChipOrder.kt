package com.yuval.medtracker.data

/** Order of the recipient chips on Home. Pure logic so it can be unit tested. */
object ChipOrder {
    private fun List<String>.rank(id: String) = indexOf(id).let { if (it < 0) Int.MAX_VALUE else it }

    /**
     * @param ids the recipients to show, already sorted by name (the fallback order).
     * @param pipped recipients with a slot due now or not recorded.
     * @param defaultOrder this member's default order (set by a drag made while no chip had a pip).
     * @param dayOrder today's dragged order, or empty if there was no drag today.
     * @return today's order when there is one; otherwise pipped first, each group in the default order.
     *   Recipients missing from a saved order keep their auto-sorted place after the others.
     */
    fun sort(ids: List<String>, pipped: Set<String>, defaultOrder: List<String>, dayOrder: List<String>): List<String> {
        val auto = ids.sortedWith(compareBy({ it !in pipped }, { defaultOrder.rank(it) }))
        if (dayOrder.isEmpty()) return auto
        return auto.sortedBy { dayOrder.rank(it) }
    }
}
