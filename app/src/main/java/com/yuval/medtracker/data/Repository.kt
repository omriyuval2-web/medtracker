package com.yuval.medtracker.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

sealed interface HouseholdLookup {
    data object Loading : HouseholdLookup
    data object None : HouseholdLookup
    data class Found(val household: Household) : HouseholdLookup
}

/**
 * All Firestore and Firebase Auth access. Firestore keeps a local copy on the phone (offline
 * persistence), so every write succeeds immediately and syncs when the phone is back online.
 *
 * Layout:
 *  households/{hid}                     name, memberEmails, createdBy
 *  households/{hid}/members/{uid}       email, name
 *  households/{hid}/recipients/{id}
 *  households/{hid}/types/{id}
 *  households/{hid}/relationships/{medA__medB}  (medication relationship rules, one per pair)
 *  households/{hid}/medications/{id}
 *  households/{hid}/administrations/{id}   slotKey links an entry to a schedule slot
 *  households/{hid}/schedules/{id}         courses and ongoing schedules
 *  households/{hid}/slotStates/{slotKey}   skips and day-end answers, shared by all members
 *
 * Slots themselves are not stored: they are worked out from each schedule.
 */
class Repository(context: Context) {
    private val auth = Firebase.auth
    private val db = Firebase.firestore
    private val prefs = context.getSharedPreferences("medtracker", Context.MODE_PRIVATE)

    private val _lastSynced = MutableStateFlow(prefs.getLong(KEY_LAST_SYNCED, 0L).takeIf { it > 0 })
    val lastSynced: StateFlow<Long?> = _lastSynced.asStateFlow()

    private val _syncErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Problems reported by Firestore (e.g. a rule refused a read or write), keyed by what failed. */
    val syncErrors: StateFlow<Map<String, String>> = _syncErrors.asStateFlow()

    private fun reportError(key: String, e: Exception) {
        val text = (e as? FirebaseFirestoreException)?.let { "${it.code.name}: ${it.message}" } ?: (e.message ?: e.javaClass.simpleName)
        Log.w(TAG, "Firestore problem ($key)", e)
        _syncErrors.update { it + (key to text) }
    }

    private fun clearError(key: String) {
        if (key in _syncErrors.value) _syncErrors.update { it - key }
    }

    /** Reports a write that the server refused. Offline writes don't fail; they wait and sync later. */
    private fun <T> Task<T>.reportFailure(key: String): Task<T> = addOnFailureListener { reportError("write:$key", it) }

    private fun markSynced() {
        val now = System.currentTimeMillis()
        // Avoid writing preferences on every snapshot.
        if (now - (_lastSynced.value ?: 0L) > 5_000) prefs.edit().putLong(KEY_LAST_SYNCED, now).apply()
        _lastSynced.value = now
    }

    fun userFlow(): Flow<FirebaseUser?> = callbackFlow {
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun signOut() = auth.signOut()

    private fun hh(hid: String) = db.collection("households").document(hid)

    /** Finds the household whose member list contains this email (the one created, or added by someone). */
    /**
     * Listens to a query and keeps listening. Firestore stops a listener for good after an error
     * (for example, when a new household hasn't reached the server yet, the rules refuse the first
     * read), so on error we report it and start a fresh listener a few seconds later.
     */
    private fun Query.listenSnapshots(key: String, onSnapshot: (QuerySnapshot) -> Unit): Flow<Unit> = callbackFlow {
        var reg: ListenerRegistration? = null
        var retryDelay = 2_000L
        fun start() {
            reg = addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) {
                    reportError(key, err)
                    reg?.remove()
                    launch {
                        delay(retryDelay)
                        retryDelay = (retryDelay * 2).coerceAtMost(60_000L)
                        start()
                    }
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (!snap.metadata.isFromCache) {
                    markSynced()
                    clearError(key)
                    retryDelay = 2_000L
                }
                onSnapshot(snap)
            }
        }
        start()
        awaitClose { reg?.remove() }
    }

    fun householdFlow(email: String): Flow<HouseholdLookup> = callbackFlow {
        trySend(HouseholdLookup.Loading)
        db.collection("households")
            .whereArrayContains("memberEmails", email.trim().lowercase())
            .limit(1)
            .listenSnapshots("household") { snap ->
                val doc = snap.documents.firstOrNull()
                when {
                    doc != null -> trySend(HouseholdLookup.Found(doc.toHousehold()))
                    // An empty answer from the local cache may just mean "not downloaded yet".
                    snap.metadata.isFromCache -> trySend(HouseholdLookup.Loading)
                    else -> trySend(HouseholdLookup.None)
                }
            }
            .collect {}
        awaitClose()
    }.distinctUntilChanged()

    private fun <T> Query.listen(key: String, map: (DocumentSnapshot) -> T): Flow<List<T>> = callbackFlow {
        listenSnapshots(key) { snap -> trySend(snap.documents.map(map)) }.collect {}
        awaitClose()
    }.distinctUntilChanged()

    fun members(hid: String) = hh(hid).collection("members").listen("members") { it.toMember() }
    fun recipients(hid: String) = hh(hid).collection("recipients").listen("recipients") { it.toRecipient() }
    fun types(hid: String) = hh(hid).collection("types").listen("types") { it.toMedType() }
    fun medications(hid: String) = hh(hid).collection("medications").listen("medications") { it.toMedication() }
    fun administrations(hid: String) = hh(hid).collection("administrations").listen("administrations") { it.toAdministration() }
    fun schedules(hid: String) = hh(hid).collection("schedules").listen("schedules") { it.toSchedule() }
    fun slotStates(hid: String) = hh(hid).collection("slotStates").listen("slotStates") { it.toSlotState() }
    fun relationships(hid: String) = hh(hid).collection("relationships").listen("relationships") { it.toRelationship() }

    fun newId(hid: String, collection: String): String = hh(hid).collection(collection).document().id

    // ---- Household and members ----

    fun createHousehold(name: String, user: FirebaseUser, defaultTypes: List<MedType>) {
        val ref = db.collection("households").document()
        val batch = db.batch()
        batch.set(
            ref,
            mapOf(
                "name" to name,
                "memberEmails" to listOf(user.email!!.trim().lowercase()),
                "createdBy" to user.uid,
                "createdAt" to System.currentTimeMillis(),
            ),
        )
        defaultTypes.forEach { t -> batch.set(ref.collection("types").document(), t.toMap()) }
        batch.set(ref.collection("members").document(user.uid), memberMap(user))
        batch.commit().reportFailure("household")
    }

    private fun memberMap(user: FirebaseUser) = mapOf(
        "email" to (user.email ?: "").lowercase(),
        "name" to (user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: ""),
    )

    /** Called whenever a member opens the app, so others see their name in "Given by". */
    fun ensureMember(hid: String, user: FirebaseUser) {
        // Merge, so the member's saved chip order is kept.
        hh(hid).collection("members").document(user.uid).set(memberMap(user), SetOptions.merge()).reportFailure("member")
    }

    /**
     * Saves this member's dragged chip order as today's order, and also as the default order when
     * [asDefault] is true.
     */
    fun saveRecipientOrder(hid: String, uid: String, order: List<String>, date: String, asDefault: Boolean) {
        val data = mutableMapOf<String, Any?>("dayOrder" to order, "orderDate" to date)
        if (asDefault) data["recipientOrder"] = order
        hh(hid).collection("members").document(uid).set(data, SetOptions.merge()).reportFailure("member")
    }

    /** Saves this member's own notification settings. */
    fun saveNotificationSettings(hid: String, uid: String, settings: NotificationSettings) {
        hh(hid).collection("members").document(uid)
            .set(mapOf("notifications" to settings.toMap()), SetOptions.merge())
            .reportFailure("member")
    }

    fun saveDayParts(hid: String, settings: DayPartSettings) {
        hh(hid).update("dayParts", settings.toMap()).reportFailure("household")
    }

    fun renameHousehold(hid: String, name: String) {
        hh(hid).update("name", name).reportFailure("household")
    }

    fun addMemberEmail(hid: String, email: String) {
        hh(hid).update("memberEmails", FieldValue.arrayUnion(email.trim().lowercase())).reportFailure("household")
    }

    /**
     * Adds or removes a dose unit. The first change writes the whole list (built-in units plus the
     * change); after that, arrayUnion/arrayRemove keep two phones' changes from overwriting each other.
     */
    fun addUnit(hid: String, unit: String, currentStored: List<String>?) {
        // arrayUnion merges, so several quick additions (even before the list exists) all survive.
        val items = if (currentStored == null) STANDARD_UNITS + unit else listOf(unit)
        hh(hid).update("units", FieldValue.arrayUnion(*items.toTypedArray())).reportFailure("household")
    }

    fun removeUnit(hid: String, unit: String, currentStored: List<String>?) {
        val value: Any = if (currentStored == null) STANDARD_UNITS - unit else FieldValue.arrayRemove(unit)
        hh(hid).update("units", value).reportFailure("household")
    }

    fun removeMemberEmail(hid: String, email: String) {
        hh(hid).update("memberEmails", FieldValue.arrayRemove(email)).reportFailure("household")
    }

    // ---- Recipients, types, medications ----

    fun saveRecipient(hid: String, r: Recipient): String {
        val id = r.id.ifEmpty { newId(hid, "recipients") }
        hh(hid).collection("recipients").document(id).set(r.toMap()).reportFailure("recipients")
        return id
    }

    fun saveType(hid: String, t: MedType): String {
        val id = t.id.ifEmpty { newId(hid, "types") }
        hh(hid).collection("types").document(id).set(t.toMap()).reportFailure("types")
        return id
    }

    fun deleteType(hid: String, id: String) {
        hh(hid).collection("types").document(id).delete().reportFailure("types")
    }

    fun saveMedication(hid: String, m: Medication): String {
        val id = m.id.ifEmpty { newId(hid, "medications") }
        hh(hid).collection("medications").document(id).set(m.toMap()).reportFailure("medications")
        return id
    }

    /** Adds or changes the relationship between two medications (one document per pair). */
    fun saveRelationship(hid: String, medA: String, medB: String, hours: Double) {
        val r = MedRelationship(MedRelationship.idFor(medA, medB), medA, medB, hours)
        hh(hid).collection("relationships").document(r.id).set(r.toMap()).reportFailure("relationships")
    }

    fun deleteRelationships(hid: String, ids: List<String>) {
        ids.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(hh(hid).collection("relationships").document(it)) }
            batch.commit().reportFailure("relationships")
        }
    }

    fun deleteMedication(hid: String, id: String) {
        hh(hid).collection("medications").document(id).delete().reportFailure("medications")
    }

    // ---- Administrations ----

    fun addAdministration(hid: String, a: Administration): String {
        val id = a.id.ifEmpty { newId(hid, "administrations") }
        hh(hid).collection("administrations").document(id).set(a.toMap()).reportFailure("administrations")
        return id
    }

    /**
     * Updates only the changed fields and appends the audit line, so if two members edit the
     * same entry the last write wins but both audit lines are kept.
     */
    fun editAdministration(hid: String, id: String, fields: Map<String, Any?>, edit: EditEntry) {
        val update = HashMap<String, Any?>(fields)
        update["edits"] = FieldValue.arrayUnion(edit.toMap())
        hh(hid).collection("administrations").document(id).update(update).reportFailure("administrations")
    }

    // ---- Schedules and slots ----

    fun saveSchedule(hid: String, sch: Schedule): String {
        val id = sch.id.ifEmpty { newId(hid, "schedules") }
        hh(hid).collection("schedules").document(id).set(sch.toMap()).reportFailure("schedules")
        return id
    }

    /** Changes some fields of a schedule (pause, resume, end, extend, add a slot, edit from a date). */
    fun updateSchedule(hid: String, id: String, fields: Map<String, Any?>) {
        hh(hid).collection("schedules").document(id).update(fields).reportFailure("schedules")
    }

    /** Merges fields into a slot's shared state (skip, day-end answer, add-a-slot offer). */
    fun setSlotState(hid: String, key: String, scheduleId: String, recipientId: String, fields: Map<String, Any?>) {
        val data = HashMap<String, Any?>(fields)
        data["scheduleId"] = scheduleId
        data["recipientId"] = recipientId
        hh(hid).collection("slotStates").document(key).set(data, SetOptions.merge()).reportFailure("slotStates")
    }

    fun deleteSchedules(hid: String, ids: List<String>) {
        ids.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(hh(hid).collection("schedules").document(it)) }
            batch.commit().reportFailure("schedules")
        }
    }

    fun setAdministrationDeleted(hid: String, id: String, deleted: Boolean, edit: EditEntry) {
        editAdministration(hid, id, mapOf("deleted" to deleted), edit)
    }

    /**
     * Deletes a recipient or medication document. Its history entries are soft-deleted first
     * (with an audit line), because the rules never allow administrations to be erased.
     */
    fun deleteWithHistory(hid: String, collection: String, id: String, adminIds: List<String>, edit: EditEntry) {
        val admins = hh(hid).collection("administrations")
        // A Firestore batch holds at most 500 writes.
        adminIds.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { aid ->
                batch.update(admins.document(aid), mapOf("deleted" to true, "edits" to FieldValue.arrayUnion(edit.toMap())))
            }
            batch.commit().reportFailure("administrations")
        }
        hh(hid).collection(collection).document(id).delete().reportFailure(collection)
    }

    companion object {
        private const val TAG = "Repository"
        private const val KEY_LAST_SYNCED = "lastSynced"
    }
}
