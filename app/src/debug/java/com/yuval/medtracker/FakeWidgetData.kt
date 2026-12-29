package com.yuval.medtracker

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import com.yuval.medtracker.data.*
import com.yuval.medtracker.notify.BackgroundData
import com.yuval.medtracker.widget.WidgetBackend
import com.yuval.medtracker.widget.WidgetCenter
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Debug only: made-up household so the real widget can be tried on the emulator without signing in.
 * On when files/fakewidget exists; if its text is "offline", saving fails.
 */
class FakeWidgetData : ContentProvider(), WidgetBackend {
    private val zone = ZoneId.systemDefault()
    private val admins = mutableListOf<Administration>()
    private val flag get() = File(context!!.filesDir, "fakewidget")

    override fun onCreate(): Boolean {
        if (flag.exists()) WidgetCenter.backend = this
        return true
    }

    private val today get() = LocalDate.now(zone)

    private fun sched(id: String, rid: String, med: String, part: DayPart, amount: String = "1", unit: String = "", locs: Boolean = false) = Schedule(
        id, rid, med, med, ScheduleKind.ONGOING, null, today.minusDays(5), part,
        listOf(ScheduleVersion(today.minusDays(5), mapOf(part to ScheduleDose(amount, unit)))),
        ScheduleStatus.ACTIVE, emptyList(), null, 0, 0, "Omri",
        noteLocations = if (locs) listOf("left", "right") else emptyList(), noteUses = if (locs) 4 else 0,
    )

    private fun med(id: String, hours: Double? = null) = Medication(id, id, null, "pill", emptyList(), "", hours, null, null, false, true, emptyMap())

    private fun input(): PlannerInput {
        val now = System.currentTimeMillis()
        val m = java.time.LocalTime.now(zone).let { it.hour * 60 + it.minute }
        // Whatever the time: Morning just closed, Midday and Once a day are open, Evening is later.
        val parts = DayPartSettings(
            morningStart = 0, morningEnd = (m - 5).coerceAtLeast(1), morningReminder = 0,
            middayStart = (m - 4).coerceAtLeast(1), middayEnd = m + 90, middayReminder = m,
            eveningStart = m + 91, eveningEnd = 24 * 60 - 1, eveningReminder = m + 95, onceStart = 0, onceEnd = 24 * 60 - 1, onceReminder = 0,
        )
        fun r(id: String, name: String, kind: RecipientKind, c: Int, e: String?) = Recipient(id, name, kind, c, "", false, null, null, null, emoji = e)
        return PlannerInput(
            now, zone, "me", NotificationSettings(), parts,
            listOf(
                r("k", "Kaizy", RecipientKind.PET, 2, "🐶"), r("o", "Omri", RecipientKind.PERSON, 0, "👨"),
                r("j", "Juli", RecipientKind.PERSON, 1, null), r("v", "Olivia", RecipientKind.PERSON, 3, "👶"),
                r("m", "Emilia", RecipientKind.PERSON, 5, null),
            ),
            listOf(med("Apoquel"), med("Kepra"), med("Denamarin"), med("Mounjaro"), med("Vitamin D"), med("Paracetamol", 6.0)), emptyList(),
            listOf(
                sched("a", "k", "Apoquel", DayPart.MIDDAY), sched("b", "k", "Kepra", DayPart.MIDDAY), sched("c", "k", "Denamarin", DayPart.MIDDAY),
                sched("d", "o", "Mounjaro", DayPart.ONCE, "5", "ml", true), sched("e", "j", "Vitamin D", DayPart.MORNING, "1", "drop"),
                sched("f", "j", "Paracetamol", DayPart.MIDDAY, "2"), sched("g", "v", "Vitamin D", DayPart.EVENING, "1", "drop"),
            ),
            emptyMap(),
            admins.toList() + Administration(
                "p", "j", "Paracetamol", "Paracetamol", null, "2", "pill", now - 3600_000, "me", "Omri", "me", "Omri", now, "", null,
                emptyList(), false, false, emptyList(), null,
            ),
            recipientOrder = listOf("o", "j", "k", "v"),
        )
    }

    override fun signedIn() = true
    override suspend fun load(): BackgroundData.Loaded? {
        kotlinx.coroutines.delay(700)
        if (flag.readText().trim() == "offline") return null
        return BackgroundData.Loaded("h", input(), "Omri")
    }

    override fun record(loaded: BackgroundData.Loaded, views: List<SlotView>, now: Long): List<Administration> {
        val meds = loaded.input.medications.associateBy { it.id }
        return views.map { SlotRecording.entry(it, meds.getValue(it.schedule.medicationId), now, "x${System.nanoTime()}", "me", "Omri", emptyList()) }
            .also { admins += it; android.util.Log.i("FakeWidget", "recorded ${it.map { a -> a.medicationName }}") }
    }

    override fun undo(loaded: BackgroundData.Loaded, adminId: String) {
        admins.removeAll { it.id == adminId }
        android.util.Log.i("FakeWidget", "undone $adminId")
    }

    override suspend fun settle() = Unit

    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri) = null
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
