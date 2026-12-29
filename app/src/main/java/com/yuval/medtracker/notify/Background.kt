package com.yuval.medtracker.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.yuval.medtracker.MedTrackerApp
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.data.DayPartSettings
import com.yuval.medtracker.data.NotifKind
import com.yuval.medtracker.data.NotificationPlanner
import com.yuval.medtracker.data.NotificationSettings
import com.yuval.medtracker.data.PlannerInput
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.SlotRecording
import com.yuval.medtracker.data.SlotState
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.yuval.medtracker.data.EditEntry
import com.yuval.medtracker.data.EditFields
import com.yuval.medtracker.data.FieldChange
import com.yuval.medtracker.data.ScheduleNotes
import com.yuval.medtracker.data.SlotView
import com.yuval.medtracker.data.toAdministration
import com.yuval.medtracker.data.toHousehold
import com.yuval.medtracker.data.toMap
import com.yuval.medtracker.data.toMedType
import com.yuval.medtracker.data.toRelationship
import com.yuval.medtracker.data.toMedication
import com.yuval.medtracker.data.toMember
import com.yuval.medtracker.data.toRecipient
import com.yuval.medtracker.data.toSchedule
import com.yuval.medtracker.data.toSlotState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

/**
 * Reads what the planner needs straight from Firestore, for when the app isn't open (an alarm,
 * a restart, the Record button). Firestore answers from the server when it can and from the
 * phone's copy otherwise.
 */
object BackgroundData {
    private const val TAG = "BackgroundData"
    /** Entries older than this don't affect slots or rule checks for notifications. */
    private const val HISTORY_MS = 8L * 24 * 3600_000

    class Loaded(val hid: String, val input: PlannerInput, val myName: String)

    suspend fun load(): Loaded? {
        val user = Firebase.auth.currentUser ?: return null
        val email = user.email?.trim()?.lowercase() ?: return null
        val db = Firebase.firestore
        return runCatching {
            val hDoc = db.collection("households").whereArrayContains("memberEmails", email).limit(1).get().await()
                .documents.firstOrNull() ?: return null
            val household = hDoc.toHousehold()
            val ref = hDoc.reference
            val now = System.currentTimeMillis()
            val me = ref.collection("members").document(user.uid).get().await().takeIf { it.exists() }?.toMember()
            val input = PlannerInput(
                now = now,
                zone = ZoneId.systemDefault(),
                myUid = user.uid,
                settings = me?.notifications ?: NotificationSettings(),
                dayParts = household.dayParts ?: DayPartSettings(),
                recipients = ref.collection("recipients").get().await().documents.map { it.toRecipient() }.filter { !it.archived },
                medications = ref.collection("medications").get().await().documents.map { it.toMedication() },
                types = ref.collection("types").get().await().documents.map { it.toMedType() },
                relationships = ref.collection("relationships").get().await().documents.mapNotNull { it.toRelationship() },
                schedules = ref.collection("schedules").get().await().documents.mapNotNull { it.toSchedule() },
                slotStates = ref.collection("slotStates").get().await().documents.map { it.toSlotState() }.associateBy { it.key },
                admins = ref.collection("administrations").whereGreaterThanOrEqualTo("givenAt", now - HISTORY_MS).get().await()
                    .documents.map { it.toAdministration() },
                recipientOrder = me?.recipientOrder.orEmpty(),
            )
            val name = me?.name?.takeIf { it.isNotBlank() } ?: user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: ""
            Loaded(household.id, input, name)
        }.onFailure { Log.w(TAG, "could not load", it) }.getOrNull()
    }

    /** Saves the scheduled doses of [views] at [now]; the caller has already checked the set rules. */
    fun record(loaded: Loaded, views: List<SlotView>, now: Long): List<Administration> {
        val input = loaded.input
        val meds = input.medications.associateBy { it.id }
        val col = Firebase.firestore.collection("households").document(loaded.hid).collection("administrations")
        val written = mutableListOf<Administration>()
        views.forEach { v ->
            val med = meds.getValue(v.schedule.medicationId)
            val doc = col.document()
            val a = ScheduleNotes.stamp(
                SlotRecording.entry(v, med, now, doc.id, input.myUid, loaded.myName, emptyList()),
                v.schedule, input.admins + written, input.slotStates.values.toList(),
            )
            doc.set(a.toMap())
            written += a
        }
        return written
    }

    /** Undoes a dose just recorded: marks it deleted, with a line in its history, as Undo does in the app. */
    fun undo(loaded: Loaded, adminId: String) {
        val edit = EditEntry(System.currentTimeMillis(), loaded.myName, listOf(FieldChange(EditFields.DELETED, "", "")))
        Firebase.firestore.collection("households").document(loaded.hid).collection("administrations").document(adminId)
            .update(mapOf("deleted" to true, "edits" to FieldValue.arrayUnion(edit.toMap())))
    }

    /** Loads fresh data and applies the plan. */
    suspend fun refresh(context: Context) {
        if (Firebase.auth.currentUser == null) {
            NotificationCenter.applyAll(context, null)
            return
        }
        val loaded = withTimeoutOrNull(20_000) { load() } ?: return
        NotificationCenter.applyAll(context, loaded.input)
    }
}

/** Runs [block] off the main thread while keeping the broadcast alive until it finishes. */
private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/**
 * Recomputes this phone's notifications: when the planned alarm goes off, after a restart or an
 * app update, when the clock or time zone changes, and when exact-alarm permission changes.
 */
class NotifyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MedTrackerApp.ensureSetUp(context)
        runAsync { BackgroundData.refresh(context.applicationContext) }
    }

    companion object {
        const val ACTION_CHECK = "com.yuval.medtracker.action.CHECK_NOTIFICATIONS"
    }
}

/** The Record button on a schedule reminder: saves the group's doses at the current time. */
class RecordActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(NotificationCenter.EXTRA_KEY) ?: return
        MedTrackerApp.ensureSetUp(context)
        val app = context.applicationContext
        runAsync {
            val loaded = withTimeoutOrNull(15_000) { BackgroundData.load() } ?: return@runAsync
            val input = loaded.input
            val p = NotificationPlanner.plan(input).firstOrNull { it.key == key && it.kind == NotifKind.SCHEDULE_REMINDER }
            if (p == null || !p.recordable) {
                // Something changed (recorded elsewhere, or a dose would now violate a set rule): just refresh.
                NotificationCenter.applyAll(app, input)
                return@runAsync
            }
            val recorded = ScheduleEngine.recordedSlots(input.admins)
            val views = p.slotKeys.mapNotNull { k ->
                val parsed = ScheduleEngine.parseKey(k) ?: return@mapNotNull null
                val sch = input.schedules.firstOrNull { it.id == parsed.scheduleId } ?: return@mapNotNull null
                ScheduleEngine.slots(sch, input.dayParts, parsed.date, parsed.date, recorded.keys, input.zone)
                    .firstOrNull { it.part == parsed.part }
                    ?.let { ScheduleEngine.view(it, sch, input.now, recorded, input.slotStates) }
            }
            val meds = input.medications.associateBy { it.id }
            val live = input.admins.filter { !it.deleted }
            val now = System.currentTimeMillis()
            if (!SlotRecording.noneWouldViolate(views, meds, input.relationships, live, now)) {
                NotificationCenter.applyAll(app, input)
                return@runAsync
            }
            val written = BackgroundData.record(loaded, views, now)
            NotificationCenter.cancel(app, key)
            // Give the writes a moment to reach the server so the other phone clears too.
            withTimeoutOrNull(8_000) { Firebase.firestore.waitForPendingWrites().await() }
            NotificationCenter.applyAll(app, input.copy(admins = input.admins + written, now = System.currentTimeMillis()))
        }
    }
}

/** The Skip button on a schedule reminder: skips the group's open doses without a reason, like Skip on Home. */
class SkipActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(NotificationCenter.EXTRA_KEY) ?: return
        MedTrackerApp.ensureSetUp(context)
        val app = context.applicationContext
        runAsync {
            val loaded = withTimeoutOrNull(15_000) { BackgroundData.load() } ?: return@runAsync
            val input = loaded.input
            val p = NotificationPlanner.plan(input).firstOrNull { it.key == key && it.kind == NotifKind.SCHEDULE_REMINDER }
            if (p == null) {
                NotificationCenter.applyAll(app, input)
                return@runAsync
            }
            val recorded = ScheduleEngine.recordedSlots(input.admins)
            val now = System.currentTimeMillis()
            val col = Firebase.firestore.collection("households").document(loaded.hid).collection("slotStates")
            val states = input.slotStates.toMutableMap()
            p.slotKeys.forEach { k ->
                if (k in recorded || states[k]?.skipped == true) return@forEach
                val parsed = ScheduleEngine.parseKey(k) ?: return@forEach
                val sch = input.schedules.firstOrNull { it.id == parsed.scheduleId } ?: return@forEach
                col.document(k).set(
                    mapOf(
                        "skipped" to true, "reason" to "", "byName" to loaded.myName, "at" to now,
                        "scheduleId" to sch.id, "recipientId" to sch.recipientId,
                    ),
                    SetOptions.merge(),
                )
                val old = states[k]
                states[k] = SlotState(k, sch.id, sch.recipientId, true, "", old?.reviewed ?: false, old?.offerHandled ?: false, loaded.myName, now)
            }
            NotificationCenter.cancel(app, key)
            // Give the writes a moment to reach the server so the other phone clears too.
            withTimeoutOrNull(8_000) { Firebase.firestore.waitForPendingWrites().await() }
            NotificationCenter.applyAll(app, input.copy(slotStates = states, now = System.currentTimeMillis()))
        }
    }
}
