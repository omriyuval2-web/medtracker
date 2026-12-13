package com.yuval.medtracker.data

import com.google.firebase.firestore.DocumentSnapshot

// Manual conversion between Firestore documents and the models, so nothing depends on reflection.

private fun Any?.asDouble(): Double? = (this as? Number)?.toDouble()
private fun Any?.asLong(): Long? = (this as? Number)?.toLong()
private fun Any?.asInt(): Int? = (this as? Number)?.toInt()

@Suppress("UNCHECKED_CAST")
private fun Any?.asMapList(): List<Map<String, Any?>> =
    (this as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

@Suppress("UNCHECKED_CAST")
private fun Any?.asStringList(): List<String> = (this as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

fun DocumentSnapshot.toHousehold() = Household(
    id = id,
    name = getString("name") ?: "",
    memberEmails = get("memberEmails").asStringList(),
    createdBy = getString("createdBy") ?: "",
    units = if (contains("units")) get("units").asStringList() else null,
    dayParts = (get("dayParts") as? Map<*, *>)?.toDayParts(),
)

private fun Map<*, *>.toDayParts(): DayPartSettings {
    val d = DayPartSettings()
    fun i(k: String, def: Int) = (this[k] as? Number)?.toInt() ?: def
    return DayPartSettings(
        morningStart = i("morningStart", d.morningStart),
        morningEnd = i("morningEnd", d.morningEnd),
        middayStart = i("middayStart", d.middayStart),
        middayEnd = i("middayEnd", d.middayEnd),
        eveningStart = i("eveningStart", d.eveningStart),
        eveningEnd = i("eveningEnd", d.eveningEnd),
        onceStart = i("onceStart", d.onceStart),
        onceEnd = i("onceEnd", d.onceEnd),
        morningReminder = i("morningReminder", d.morningReminder),
        onceReminder = i("onceReminder", d.onceReminder),
        middayReminder = i("middayReminder", d.middayReminder),
        eveningReminder = i("eveningReminder", d.eveningReminder),
    )
}

fun DayPartSettings.toMap(): Map<String, Any?> = mapOf(
    "morningStart" to morningStart,
    "morningEnd" to morningEnd,
    "middayStart" to middayStart,
    "middayEnd" to middayEnd,
    "eveningStart" to eveningStart,
    "eveningEnd" to eveningEnd,
    "onceStart" to onceStart,
    "onceEnd" to onceEnd,
    "morningReminder" to morningReminder,
    "onceReminder" to onceReminder,
    "middayReminder" to middayReminder,
    "eveningReminder" to eveningReminder,
)

fun DocumentSnapshot.toMember() = Member(
    uid = id,
    email = getString("email") ?: "",
    name = getString("name") ?: "",
    recipientOrder = get("recipientOrder").asStringList(),
    dayOrder = get("dayOrder").asStringList(),
    notifications = (get("notifications") as? Map<*, *>)?.toNotificationSettings() ?: NotificationSettings(),
    orderDate = getString("orderDate"),
)

private fun Map<*, *>.toNotificationSettings(): NotificationSettings {
    val d = NotificationSettings()
    fun i(k: String, def: Int) = (this[k] as? Number)?.toInt() ?: def
    fun b(k: String) = this[k] as? Boolean ?: false
    return NotificationSettings(
        remindSchedules = (this["remindSchedules"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
        lastCall = b("lastCall"),
        dayEndReview = b("dayEndReview"),
        reviewTime = i("reviewTime", d.reviewTime),
        quietHours = b("quietHours"),
        quietStart = i("quietStart", d.quietStart),
        quietEnd = i("quietEnd", d.quietEnd),
        partTimes = intMap(this["partTimes"]),
        ownTimes = intMap(this["ownTimes"]),
        reviewOff = (this["reviewOff"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
    )
}

private fun intMap(v: Any?): Map<String, Int> =
    (v as? Map<*, *>)?.mapNotNull { (k, n) -> (k as? String)?.let { key -> (n as? Number)?.let { key to it.toInt() } } }?.toMap() ?: emptyMap()

fun NotificationSettings.toMap(): Map<String, Any?> = mapOf(
    "remindSchedules" to remindSchedules,
    "lastCall" to lastCall,
    "dayEndReview" to dayEndReview,
    "reviewTime" to reviewTime,
    "quietHours" to quietHours,
    "quietStart" to quietStart,
    "quietEnd" to quietEnd,
    "partTimes" to partTimes,
    "ownTimes" to ownTimes,
    "reviewOff" to reviewOff,
)

fun DocumentSnapshot.toRecipient() = Recipient(
    id = id,
    name = getString("name") ?: "",
    kind = if (getString("kind") == RecipientKind.PET.name) RecipientKind.PET else RecipientKind.PERSON,
    colorIndex = get("colorIndex").asInt() ?: 0,
    initials = getString("initials") ?: "",
    archived = getBoolean("archived") ?: false,
    dateOfBirth = getString("dateOfBirth"),
    weight = getString("weight"),
    weightUpdated = getString("weightUpdated"),
    emoji = getString("emoji")?.takeIf { it.isNotBlank() },
)

fun Recipient.toMap(): Map<String, Any?> = mapOf(
    "name" to name,
    "kind" to kind.name,
    "colorIndex" to colorIndex,
    "initials" to initials,
    "archived" to archived,
    "dateOfBirth" to dateOfBirth,
    "weight" to weight,
    "weightUpdated" to weightUpdated,
    "emoji" to emoji,
)

fun DocumentSnapshot.toMedType() = MedType(
    id = id,
    name = getString("name") ?: "",
    offerTemperature = getBoolean("offerTemperature") ?: false,
    order = get("order").asInt() ?: 0,
)

fun MedType.toMap(): Map<String, Any?> = mapOf(
    "name" to name,
    "offerTemperature" to offerTemperature,
    "order" to order,
)

fun DocumentSnapshot.toRelationship(): MedRelationship? {
    val a = getString("medA") ?: return null
    val b = getString("medB") ?: return null
    return MedRelationship(id, a, b, get("hours").asDouble() ?: return null)
}

fun MedRelationship.toMap(): Map<String, Any?> = mapOf("medA" to medA, "medB" to medB, "hours" to hours)

fun DocumentSnapshot.toMedication(): Medication {
    @Suppress("UNCHECKED_CAST")
    val doses = (get("defaultDoses") as? Map<String, Any?>).orEmpty().mapNotNull { (rid, v) ->
        val m = v as? Map<*, *> ?: return@mapNotNull null
        val amount = m["amount"] as? String ?: return@mapNotNull null
        rid to DefaultDose(amount, m["unit"] as? String ?: "")
    }.toMap()
    return Medication(
        id = id,
        name = getString("name") ?: "",
        typeId = getString("typeId"),
        unit = getString("unit") ?: "",
        quickPicks = get("quickPicks").asStringList(),
        notes = getString("notes") ?: "",
        intervalHours = get("intervalHours").asDouble(),
        capCount = get("capCount").asInt(),
        capHours = get("capHours").asDouble(),
        archived = getBoolean("archived") ?: false,
        rulesSetUp = getBoolean("rulesSetUp") ?: true,
        defaultDoses = doses,
        icon = (get("icon") as? Map<*, *>)?.let { MedIcon.fromMap(it) },
        recipientIds = get("recipientIds").asStringList(),
    )
}

fun Medication.toMap(): Map<String, Any?> = mapOf(
    "name" to name,
    "nameLower" to name.trim().lowercase(),
    "typeId" to typeId,
    "unit" to unit,
    "quickPicks" to quickPicks,
    "notes" to notes,
    "intervalHours" to intervalHours,
    "capCount" to capCount,
    "capHours" to capHours,
    "archived" to archived,
    "rulesSetUp" to rulesSetUp,
    "defaultDoses" to defaultDoses.mapValues { mapOf("amount" to it.value.amount, "unit" to it.value.unit) },
    "icon" to icon?.toMap(),
    "recipientIds" to recipientIds,
)

fun ViolationSnapshot.toMap(): Map<String, Any?> = mapOf(
    "kind" to kind.name,
    "hours" to hours,
    "capCount" to capCount,
    "typeName" to typeName,
    "relatedName" to relatedName,
    "referenceAt" to referenceAt,
    "referenceMedication" to referenceMedication,
    "clearFrom" to clearFrom,
    "countInWindow" to countInWindow,
)

private fun Map<String, Any?>.toViolation(): ViolationSnapshot? {
    val kind = runCatching { RuleKind.valueOf(this["kind"] as? String ?: "") }.getOrNull() ?: return null
    return ViolationSnapshot(
        kind = kind,
        hours = this["hours"].asDouble() ?: 0.0,
        capCount = this["capCount"].asInt(),
        typeName = this["typeName"] as? String,
        relatedName = this["relatedName"] as? String,
        referenceAt = this["referenceAt"].asLong(),
        referenceMedication = this["referenceMedication"] as? String,
        clearFrom = this["clearFrom"].asLong(),
        countInWindow = this["countInWindow"].asInt(),
    )
}

fun EditEntry.toMap(): Map<String, Any?> = mapOf(
    "at" to at,
    "byName" to byName,
    "changes" to changes.map { mapOf("field" to it.field, "from" to it.from, "to" to it.to) },
)

private fun Map<String, Any?>.toEdit() = EditEntry(
    at = this["at"].asLong() ?: 0L,
    byName = this["byName"] as? String ?: "",
    changes = this["changes"].asMapList().map {
        FieldChange(it["field"] as? String ?: "", it["from"] as? String ?: "", it["to"] as? String ?: "")
    },
)

fun DocumentSnapshot.toAdministration() = Administration(
    id = id,
    recipientId = getString("recipientId") ?: "",
    medicationId = getString("medicationId") ?: "",
    medicationName = getString("medicationName") ?: "",
    typeId = getString("typeId"),
    amount = getString("amount") ?: "",
    unit = getString("unit") ?: "",
    givenAt = get("givenAt").asLong() ?: 0L,
    givenByUid = getString("givenByUid"),
    givenByName = getString("givenByName") ?: "",
    recordedByUid = getString("recordedByUid") ?: "",
    recordedByName = getString("recordedByName") ?: "",
    recordedAt = get("recordedAt").asLong() ?: 0L,
    note = getString("note") ?: "",
    temperature = get("temperature").asDouble(),
    violations = get("violations").asMapList().mapNotNull { it.toViolation() },
    recordedAnyway = getBoolean("recordedAnyway") ?: false,
    deleted = getBoolean("deleted") ?: false,
    edits = get("edits").asMapList().map { it.toEdit() },
    slotKey = getString("slotKey"),
    notifyClear = runCatching { NotifyClear.valueOf(getString("notifyClear") ?: "") }.getOrNull(),
    noteLoc = get("noteLoc").asInt(),
    noteUse = get("noteUse").asInt(),
    noteText = getString("noteText") ?: "",
)

fun Administration.toMap(): Map<String, Any?> = mapOf(
    "recipientId" to recipientId,
    "medicationId" to medicationId,
    "medicationName" to medicationName,
    "typeId" to typeId,
    "amount" to amount,
    "unit" to unit,
    "givenAt" to givenAt,
    "givenByUid" to givenByUid,
    "givenByName" to givenByName,
    "recordedByUid" to recordedByUid,
    "recordedByName" to recordedByName,
    "recordedAt" to recordedAt,
    "note" to note,
    "temperature" to temperature,
    "violations" to violations.map { it.toMap() },
    "recordedAnyway" to recordedAnyway,
    "deleted" to deleted,
    "edits" to edits.map { it.toMap() },
    "slotKey" to slotKey,
    "notifyClear" to notifyClear?.name,
    "noteLoc" to noteLoc,
    "noteUse" to noteUse,
    "noteText" to noteText,
)

// ---- Schedules ----

private fun Map<String, Any?>.toDose() = ScheduleDose(this["amount"] as? String ?: "", this["unit"] as? String ?: "")

private fun ScheduleDose.toMap() = mapOf("amount" to amount, "unit" to unit)

fun ScheduleVersion.toMap(): Map<String, Any?> = mapOf(
    "fromDate" to fromDate.toString(),
    "doses" to doses.entries.associate { (p, d) -> p.key to d.toMap() },
)

private fun Map<String, Any?>.toVersion(): ScheduleVersion? {
    val from = runCatching { java.time.LocalDate.parse(this["fromDate"] as? String ?: "") }.getOrNull() ?: return null
    @Suppress("UNCHECKED_CAST")
    val doses = (this["doses"] as? Map<String, Any?>).orEmpty().mapNotNull { (k, v) ->
        val part = DayPart.of(k) ?: return@mapNotNull null
        @Suppress("UNCHECKED_CAST")
        val m = v as? Map<String, Any?> ?: return@mapNotNull null
        part to m.toDose()
    }.toMap()
    return ScheduleVersion(from, doses)
}

fun SchedulePause.toMap(): Map<String, Any?> = mapOf("from" to from, "to" to to)

fun DocumentSnapshot.toSchedule(): Schedule? {
    val start = runCatching { java.time.LocalDate.parse(getString("startDate") ?: "") }.getOrNull() ?: return null
    return Schedule(
        id = id,
        recipientId = getString("recipientId") ?: "",
        medicationId = getString("medicationId") ?: "",
        medicationName = getString("medicationName") ?: "",
        kind = if (getString("kind") == ScheduleKind.COURSE.name) ScheduleKind.COURSE else ScheduleKind.ONGOING,
        days = get("days").asInt(),
        startDate = start,
        firstPart = DayPart.of(getString("firstPart")) ?: DayPart.MORNING,
        versions = get("versions").asMapList().mapNotNull { it.toVersion() },
        status = runCatching { ScheduleStatus.valueOf(getString("status") ?: "") }.getOrDefault(ScheduleStatus.ACTIVE),
        pauses = get("pauses").asMapList().mapNotNull { m -> m["from"].asLong()?.let { SchedulePause(it, m["to"].asLong()) } },
        endedAt = get("endedAt").asLong(),
        extraSlots = get("extraSlots").asInt() ?: 0,
        everyDays = get("everyDays").asInt() ?: 1,
        fixedNote = getString("fixedNote") ?: "",
        noteLocations = (get("noteLocations") as? List<*>).orEmpty().filterIsInstance<String>(),
        noteUses = get("noteUses").asInt() ?: 0,
        noteStartLoc = get("noteStartLoc").asInt() ?: 0,
        noteStartUse = get("noteStartUse").asInt() ?: 0,
        noteSetAt = get("noteSetAt").asLong() ?: 0L,
        createdAt = get("createdAt").asLong() ?: 0L,
        createdByName = getString("createdByName") ?: "",
    )
}

fun Schedule.toMap(): Map<String, Any?> = mapOf(
    "recipientId" to recipientId,
    "medicationId" to medicationId,
    "medicationName" to medicationName,
    "kind" to kind.name,
    "days" to days,
    "everyDays" to everyDays,
    "startDate" to startDate.toString(),
    "firstPart" to firstPart.key,
    "versions" to versions.map { it.toMap() },
    "status" to status.name,
    "pauses" to pauses.map { it.toMap() },
    "endedAt" to endedAt,
    "extraSlots" to extraSlots,
    "createdAt" to createdAt,
    "createdByName" to createdByName,
) + noteFields()

/** The schedule note's fields, also written on their own when only the note changes. */
fun Schedule.noteFields(): Map<String, Any?> = mapOf(
    "fixedNote" to fixedNote,
    "noteLocations" to noteLocations,
    "noteUses" to noteUses,
    "noteStartLoc" to noteStartLoc,
    "noteStartUse" to noteStartUse,
    "noteSetAt" to noteSetAt,
)

fun DocumentSnapshot.toSlotState() = SlotState(
    key = id,
    scheduleId = getString("scheduleId") ?: "",
    recipientId = getString("recipientId") ?: "",
    skipped = getBoolean("skipped") ?: false,
    reason = getString("reason") ?: "",
    reviewed = getBoolean("reviewed") ?: false,
    offerHandled = getBoolean("offerHandled") ?: false,
    byName = getString("byName") ?: "",
    at = get("at").asLong() ?: 0L,
    advanceLoc = getBoolean("advanceLoc") ?: false,
    advanceUse = getBoolean("advanceUse") ?: false,
)
