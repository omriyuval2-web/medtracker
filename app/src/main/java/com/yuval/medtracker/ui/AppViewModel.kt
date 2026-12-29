package com.yuval.medtracker.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.yuval.medtracker.R
import com.yuval.medtracker.data.partTime
import com.yuval.medtracker.data.withOwnTime
import com.yuval.medtracker.data.withPartTime
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.data.DayPartSettings
import com.yuval.medtracker.data.SlotState
import com.yuval.medtracker.data.remindedParts
import com.yuval.medtracker.data.withRemindParts
import com.yuval.medtracker.data.EditEntry
import com.yuval.medtracker.data.Household
import com.yuval.medtracker.data.HouseholdLookup
import com.yuval.medtracker.data.MedType
import com.yuval.medtracker.data.relatedTo
import com.yuval.medtracker.data.Medication
import com.yuval.medtracker.data.Member
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.Repository
import com.yuval.medtracker.data.RuleEngine
import com.yuval.medtracker.data.onlineFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** Holds the signed-in user's household data, live from Firestore, for every screen. */
@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository(app)
    private val prefs = app.getSharedPreferences("medtracker_ui", Context.MODE_PRIVATE)

    val user: StateFlow<FirebaseUser?> = repo.userFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, Firebase.auth.currentUser)

    val householdLookup: StateFlow<HouseholdLookup> = user
        .map { it?.email }
        .distinctUntilChanged()
        .flatMapLatest { email -> if (email == null) flowOf(HouseholdLookup.None) else repo.householdFlow(email) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, HouseholdLookup.Loading)

    val household: StateFlow<Household?> = householdLookup
        .map { (it as? HouseholdLookup.Found)?.household }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val hid: Flow<String?> = household.map { it?.id }.distinctUntilChanged()

    private fun <T> perHousehold(source: (String) -> Flow<List<T>>): StateFlow<List<T>> =
        hid.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else source(id) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val members = perHousehold(repo::members)
    val recipients = perHousehold(repo::recipients)
    val types = perHousehold { id -> repo.types(id).map { list -> list.sortedWith(compareBy({ it.order }, { it.name.lowercase() })) } }
    val medications = perHousehold { id -> repo.medications(id).map { list -> list.sortedBy { it.name.lowercase() } } }
    val administrations = perHousehold { id -> repo.administrations(id).map { list -> list.sortedByDescending { it.givenAt } } }
    val schedules = perHousehold { id -> repo.schedules(id).map { list -> list.filterNotNull().sortedBy { it.createdAt } } }
    /** Relationship rules between two medications. */
    val relationships = perHousehold { id -> repo.relationships(id).map { list -> list.filterNotNull() } }
    private val slotStateList = perHousehold(repo::slotStates)
    /** Shared slot states (skips, day-end answers), by slot key. */
    val slotStates: StateFlow<Map<String, SlotState>> = slotStateList
        .map { list -> list.associateBy { it.key } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    /** Day-part windows and reminder times (household setting, defaults until changed). */
    val dayParts: StateFlow<DayPartSettings> = household
        .map { it?.dayParts ?: DayPartSettings() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DayPartSettings())

    val online: StateFlow<Boolean> = onlineFlow(app).stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val lastSynced: StateFlow<Long?> = repo.lastSynced
    val syncErrors: StateFlow<Map<String, String>> = repo.syncErrors

    private val _selectedRecipientId = MutableStateFlow(prefs.getString(KEY_RECIPIENT, null))
    /** The recipient in view (Home); also the last used one, so Record and History preselect it. */
    val selectedRecipientId: StateFlow<String?> = _selectedRecipientId.asStateFlow()

    /** History filters, kept here so they survive opening an entry and coming back. */
    val historyFilters = MutableStateFlow(com.yuval.medtracker.ui.screens.HistoryFilters())

    fun selectRecipient(id: String?) {
        _selectedRecipientId.value = id
        prefs.edit().putString(KEY_RECIPIENT, id).apply()
    }

    // ---- Notifications (Phase 3) ----

    /** This member's own notification settings. */
    val myNotificationSettings: StateFlow<com.yuval.medtracker.data.NotificationSettings> = combine(members, user) { list, u ->
        list.firstOrNull { it.uid == u?.uid }?.notifications ?: com.yuval.medtracker.data.NotificationSettings()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, com.yuval.medtracker.data.NotificationSettings())

    fun saveNotificationSettings(settings: com.yuval.medtracker.data.NotificationSettings) =
        withHid { repo.saveNotificationSettings(it, myUid(), settings) }

    /** "Remind me" on a schedule, for this member only: on = all its day parts, off = none. */
    fun setRemindMe(scheduleId: String, on: Boolean) {
        val s = myNotificationSettings.value
        val cleared = s.remindSchedules.filter { it != scheduleId && !it.startsWith("$scheduleId#") }
        saveNotificationSettings(s.copy(remindSchedules = if (on) cleared + scheduleId else cleared))
    }

    /** Turns reminders for one day part of a schedule on or off, for this member only. */
    fun setRemindPart(scheduleId: String, part: com.yuval.medtracker.data.DayPart, on: Boolean, allParts: List<com.yuval.medtracker.data.DayPart>) {
        val s = myNotificationSettings.value
        val current = s.remindedParts(scheduleId, allParts)
        val next = if (on) current + part else current - part
        saveNotificationSettings(s.withRemindParts(scheduleId, next, allParts))
    }

    /** This member's own reminder time for a day part; null goes back to the household's. */
    /** Keeps [recipientId] in (or leaves them out of) this member's day-end review. */
    fun setReviewFor(recipientId: String, on: Boolean) {
        val s = myNotificationSettings.value
        saveNotificationSettings(s.copy(reviewOff = if (on) s.reviewOff - recipientId else (s.reviewOff + recipientId).distinct()))
    }

    fun setMyPartTime(part: com.yuval.medtracker.data.DayPart, minutes: Int?) {
        val s = myNotificationSettings.value
        val same = minutes == dayParts.value.reminder(part)
        saveNotificationSettings(s.withPartTime(part, if (same) null else minutes))
    }

    /**
     * A medication's own reminder time for one day part, for this member only; null (or the
     * member's day part time) puts it back in the group's reminder.
     */
    fun setOwnTime(scheduleId: String, part: com.yuval.medtracker.data.DayPart, minutes: Int?) {
        val s = myNotificationSettings.value
        val same = minutes == s.partTime(part, dayParts.value)
        saveNotificationSettings(s.withOwnTime(scheduleId, part, if (same) null else minutes))
    }

    /** Where a tapped notification asks to go: recipient (Home), and a medication for the record screen. */
    val pendingOpen = MutableStateFlow<Pair<String, String?>?>(null)

    /** Everything the notification planner needs, from the live data. */
    private fun plannerInput(): com.yuval.medtracker.data.PlannerInput? {
        val u = user.value ?: return null
        if (household.value == null) return null
        return com.yuval.medtracker.data.PlannerInput(
            now = System.currentTimeMillis(),
            zone = java.time.ZoneId.systemDefault(),
            myUid = u.uid,
            settings = myNotificationSettings.value,
            dayParts = dayParts.value,
            recipients = recipients.value.filter { !it.archived },
            medications = medications.value,
            types = types.value,
            relationships = relationships.value,
            schedules = schedules.value,
            slotStates = slotStates.value,
            admins = administrations.value,
            recipientOrder = members.value.firstOrNull { it.uid == u.uid }?.recipientOrder.orEmpty(),
        )
    }

    init {
        // While the app is open, every change from any phone recomputes this phone's notifications.
        val app = getApplication<Application>()
        combine(
            listOf(household, members, recipients, medications, types, relationships, schedules, slotStates, administrations, dayParts, myNotificationSettings),
        ) { }
            .debounce(1_000)
            .onEach {
                val input = plannerInput()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    if (input != null) com.yuval.medtracker.notify.NotificationCenter.applyAll(app, input)
                    else if (user.value == null) com.yuval.medtracker.notify.NotificationCenter.applyAll(app, null)
                }
            }
            .launchIn(viewModelScope)
    }

    init {
        // Each member writes their own profile so others see their name in "Given by".
        householdLookup.filterIsInstance<HouseholdLookup.Found>()
            .map { it.household.id }
            .distinctUntilChanged()
            .onEach { id -> user.value?.let { repo.ensureMember(id, it) } }
            .launchIn(viewModelScope)
    }

    // ---- Helpers used by several screens ----

    fun myUid(): String = user.value?.uid ?: ""

    fun myName(): String {
        val u = user.value ?: return ""
        return members.value.firstOrNull { it.uid == u.uid }?.name?.takeIf { it.isNotBlank() }
            ?: u.displayName?.takeIf { it.isNotBlank() } ?: u.email ?: ""
    }

    /** Current display name for a member uid, falling back to the name stored on the entry. */
    fun nameOf(uid: String?, fallback: String): String =
        uid?.let { id -> members.value.firstOrNull { it.uid == id }?.name?.takeIf { it.isNotBlank() } } ?: fallback

    fun medication(id: String?): Medication? = medications.value.firstOrNull { it.id == id }
    fun type(id: String?): MedType? = types.value.firstOrNull { it.id == id }
    fun recipient(id: String?): Recipient? = recipients.value.firstOrNull { it.id == id }

    /** A medication's relationships (the other medication and hours), for the rule checks and its page. */
    fun relatedTo(medId: String, list: List<com.yuval.medtracker.data.MedRelationship> = relationships.value) =
        list.relatedTo(medId) { other -> medication(other)?.name }

    fun adminsFor(recipientId: String, all: List<Administration> = administrations.value) =
        all.filter { it.recipientId == recipientId && !it.deleted }

    fun nextClearTime(med: Medication, recipientId: String, now: Long, all: List<Administration> = administrations.value): Long? =
        RuleEngine.nextClearTime(med, relatedTo(med.id), adminsFor(recipientId, all), now)

    fun editEntry(changes: List<com.yuval.medtracker.data.FieldChange>) =
        EditEntry(at = System.currentTimeMillis(), byName = myName(), changes = changes)

    // ---- Writes (all work offline; Firestore syncs them later) ----

    private fun withHid(block: (String) -> Unit) { household.value?.id?.let(block) }

    fun createHousehold(name: String) {
        val u = user.value ?: return
        val ctx = getApplication<Application>()
        val defaults = listOf(
            MedType("", ctx.getString(R.string.type_default_fever), offerTemperature = true, order = 0),
            MedType("", ctx.getString(R.string.type_default_antibiotic), offerTemperature = false, order = 1),
            MedType("", ctx.getString(R.string.type_default_antihistamine), offerTemperature = false, order = 2),
            MedType("", ctx.getString(R.string.type_default_other), offerTemperature = false, order = 3),
        )
        repo.createHousehold(name, u, defaults)
    }

    fun renameHousehold(name: String) = withHid { repo.renameHousehold(it, name) }
    fun addMemberEmail(email: String) = withHid { repo.addMemberEmail(it, email) }
    fun removeMemberEmail(email: String) = withHid { repo.removeMemberEmail(it, email) }

    /** The household's dose units, shared by both phones, offered in every unit field. */
    val unitOptions: StateFlow<List<String>> = household
        .map { h -> (h?.units ?: com.yuval.medtracker.data.STANDARD_UNITS).distinctBy { it.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.yuval.medtracker.data.STANDARD_UNITS)

    /** Adds a unit unless it's already in the list (ignoring case). Returns false if it was. */
    fun addUnit(unit: String): Boolean {
        val u = unit.trim()
        if (u.isEmpty() || unitOptions.value.any { it.equals(u, ignoreCase = true) }) return false
        withHid { repo.addUnit(it, u, household.value?.units) }
        return true
    }

    /** Medications whose default unit or any recipient default dose uses [unit] (ignoring case). */
    fun medicationsUsingUnit(unit: String): List<Medication> = medications.value.filter { m ->
        m.unit.trim().equals(unit, ignoreCase = true) ||
            m.defaultDoses.values.any { it.unit.trim().equals(unit, ignoreCase = true) }
    }

    /** Removes a unit only if no medication uses it. Returns the medications that block it (empty = removed). */
    fun removeUnit(unit: String): List<Medication> {
        val blocking = medicationsUsingUnit(unit)
        if (blocking.isEmpty()) withHid { repo.removeUnit(it, unit, household.value?.units) }
        return blocking
    }

    fun saveRecipient(r: Recipient): String? = household.value?.id?.let { repo.saveRecipient(it, r) }
    /** Saves a type and returns its id. */
    fun saveType(t: MedType): String? = household.value?.id?.let { repo.saveType(it, t) }
    fun deleteType(id: String) = withHid { repo.deleteType(it, id) }
    /** Adds or changes the relationship between two medications; it shows on both pages. */
    fun saveRelationship(medA: String, medB: String, hours: Double) = withHid { repo.saveRelationship(it, medA, medB, hours) }
    fun deleteRelationship(id: String) = withHid { repo.deleteRelationships(it, listOf(id)) }
    /** "Kaizy" or "Yuval, Noa": the names of the given recipients, in the household's order. */
    fun recipientNames(ids: List<String>): String =
        recipients.value.filter { it.id in ids }.joinToString(", ") { it.name }

    fun saveMedication(m: Medication): String? = household.value?.id?.let { repo.saveMedication(it, m) }
    /** Live (not already deleted) history entries for a recipient or a medication. */
    fun liveEntriesForRecipient(id: String) = administrations.value.filter { !it.deleted && it.recipientId == id }
    fun liveEntriesForMedication(id: String) = administrations.value.filter { !it.deleted && it.medicationId == id }

    private fun deletedEdit() = editEntry(listOf(com.yuval.medtracker.data.FieldChange(com.yuval.medtracker.data.EditFields.DELETED, "", "")))

    /** Deletes a medication (only offered when none of its schedules is active or paused) and its ended schedules. */
    fun deleteMedication(id: String) = withHid {
        repo.deleteRelationships(it, relationships.value.filter { r -> r.other(id) != null }.map { r -> r.id })
        repo.deleteSchedules(it, schedules.value.filter { s -> s.medicationId == id }.map { s -> s.id })
        repo.deleteWithHistory(it, "medications", id, liveEntriesForMedication(id).map { a -> a.id }, deletedEdit())
    }

    /** Deletes a recipient with all their schedules. */
    fun deleteRecipient(id: String) = withHid {
        repo.deleteSchedules(it, schedules.value.filter { s -> s.recipientId == id }.map { s -> s.id })
        repo.deleteWithHistory(it, "recipients", id, liveEntriesForRecipient(id).map { a -> a.id }, deletedEdit())
        if (selectedRecipientId.value == id) selectRecipient(null)
    }

    /** Saves an entry and returns its id. */
    fun addAdministration(a: Administration): String? = household.value?.id?.let { repo.addAdministration(it, a) }

    fun editAdministration(id: String, fields: Map<String, Any?>, edit: EditEntry) =
        withHid { repo.editAdministration(it, id, fields, edit) }

    fun setAdministrationDeleted(id: String, deleted: Boolean) = withHid {
        val field = if (deleted) com.yuval.medtracker.data.EditFields.DELETED else com.yuval.medtracker.data.EditFields.RESTORED
        repo.setAdministrationDeleted(
            it, id, deleted,
            editEntry(listOf(com.yuval.medtracker.data.FieldChange(field, "", ""))),
        )
    }

    fun signOutLocal() {
        selectRecipient(null)
        repo.signOut()
    }

    companion object {
        private const val KEY_RECIPIENT = "selectedRecipient"
    }
}

/** Members to offer under "Given by": everyone who has signed in, current user first. */
fun List<Member>.forGivenBy(myUid: String): List<Member> =
    sortedWith(compareBy({ it.uid != myUid }, { it.name.lowercase() }))
