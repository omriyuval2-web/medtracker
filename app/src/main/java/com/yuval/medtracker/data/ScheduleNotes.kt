package com.yuval.medtracker.data

/**
 * A schedule's note: a fixed text, a rotating location (left, right, ...) and a use count (#1..#N).
 *
 * The rotating parts are not stored as "current"; they are replayed from what happened since the
 * note was last set: each recorded dose of the schedule uses the current place and moves it on,
 * and a skipped or "left as not recorded" dose moves it on only if the user ticked that.
 * A dose can also carry the place it actually used (changed on Record), and the next one follows on.
 */
object ScheduleNotes {
    /** 0-based index into the locations, and 0-based use (#1 = 0). */
    data class Pos(val loc: Int, val use: Int)

    fun hasNote(s: Schedule) = s.fixedNote.isNotBlank() || rotates(s)
    fun rotates(s: Schedule) = s.noteLocations.isNotEmpty() || s.noteUses > 0

    fun norm(s: Schedule, p: Pos) = Pos(
        if (s.noteLocations.isEmpty()) 0 else Math.floorMod(p.loc, s.noteLocations.size),
        if (s.noteUses <= 0) 0 else Math.floorMod(p.use, s.noteUses),
    )

    fun step(s: Schedule, p: Pos, loc: Boolean = true, use: Boolean = true) =
        norm(s, Pos(if (loc) p.loc + 1 else p.loc, if (use) p.use + 1 else p.use))

    private fun ofSchedule(s: Schedule, key: String?) = ScheduleEngine.parseKey(key)?.scheduleId == s.id

    /** The place the next dose uses, and the place each counted dose used (by administration id). */
    fun replay(s: Schedule, admins: List<Administration>, states: List<SlotState>): Pair<Pos, Map<String, Pos>> {
        val start = norm(s, Pos(s.noteStartLoc, s.noteStartUse))
        if (!rotates(s)) return start to emptyMap()
        val doses = admins.filter { !it.deleted && ofSchedule(s, it.slotKey) && it.recordedAt > s.noteSetAt }
        val filled = doses.mapNotNull { it.slotKey }.toSet()
        // A skipped or missed dose that was later recorded counts only once, as recorded.
        val moves = states.filter {
            it.scheduleId == s.id && (it.skipped || it.reviewed) && (it.advanceLoc || it.advanceUse) &&
                it.at > s.noteSetAt && it.key !in filled
        }
        val events = doses.map { it.givenAt to (it as Any) } + moves.map { it.at to (it as Any) }
        var pos = start
        val used = HashMap<String, Pos>()
        events.sortedBy { it.first }.forEach { (_, e) ->
            when (e) {
                is Administration -> {
                    val u = norm(s, Pos(e.noteLoc ?: pos.loc, e.noteUse ?: pos.use))
                    used[e.id] = u
                    pos = step(s, u)
                }
                is SlotState -> pos = step(s, pos, loc = e.advanceLoc, use = e.advanceUse)
            }
        }
        return pos to used
    }

    fun next(s: Schedule, admins: List<Administration>, states: List<SlotState>): Pos = replay(s, admins, states).first

    /** "with food · #2 right": the fixed note, then the count and the location. Blank when there's no note. */
    fun label(s: Schedule, p: Pos?): String {
        val rot = if (p != null && rotates(s)) {
            val q = norm(s, p)
            listOfNotNull(
                if (s.noteUses > 0) "#${q.use + 1}" else null,
                s.noteLocations.getOrNull(q.loc),
            ).joinToString(" ")
        } else ""
        return listOf(s.fixedNote.trim(), rot).filter { it.isNotBlank() }.joinToString(" · ")
    }

    /** The first [count] rotating labels from a start ("#1 left", "#2 right", ...), for the schedule page's preview. */
    fun previewLabels(locs: List<String>, uses: Int, startLoc: Int, startUse: Int, count: Int): List<String> {
        var l = if (locs.isEmpty()) 0 else Math.floorMod(startLoc, locs.size)
        var u = if (uses <= 0) 0 else Math.floorMod(startUse, uses)
        return (0 until count).map {
            val t = listOfNotNull(if (uses > 0) "#${u + 1}" else null, locs.getOrNull(l)).joinToString(" ")
            if (locs.isNotEmpty()) l = (l + 1) % locs.size
            if (uses > 0) u = (u + 1) % uses
            t
        }
    }

    /** What the next dose of [s] shows. */
    fun nextLabel(s: Schedule, admins: List<Administration>, states: List<SlotState>) =
        label(s, if (rotates(s)) next(s, admins, states) else null)

    /** What a recorded dose showed: kept on the entry, or replayed for doses saved without it. */
    fun labelOf(a: Administration, schedules: List<Schedule>, admins: List<Administration>, states: List<SlotState>): String {
        if (a.noteText.isNotBlank()) return a.noteText
        val s = schedules.firstOrNull { ofSchedule(it, a.slotKey) } ?: return ""
        if (!hasNote(s)) return ""
        val used = if (rotates(s)) replay(s, admins, states).second[a.id] ?: return s.fixedNote.trim() else null
        return label(s, used)
    }

    /** A planned dose of [s] filled in with the next note (for one-tap Record and the reminder's Record). */
    fun stamp(a: Administration, s: Schedule, admins: List<Administration>, states: List<SlotState>): Administration {
        if (!hasNote(s)) return a
        val p = if (rotates(s)) next(s, admins, states) else null
        return a.copy(noteLoc = p?.loc?.takeIf { s.noteLocations.isNotEmpty() }, noteUse = p?.use?.takeIf { s.noteUses > 0 }, noteText = label(s, p))
    }
}
