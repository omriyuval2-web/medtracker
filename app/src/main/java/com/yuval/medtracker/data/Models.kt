package com.yuval.medtracker.data

/** One shared household. Only the Google accounts in [memberEmails] can read or write it. */
data class Household(
    val id: String,
    val name: String,
    val memberEmails: List<String>,
    val createdBy: String,
    /** The household's dose unit list. Null until first changed, meaning [STANDARD_UNITS]. */
    val units: List<String>? = null,
    /** Day-part windows and reminder times. Null until first changed, meaning the defaults. */
    val dayParts: DayPartSettings? = null,
)

/** A member who has signed in at least once (written by their own phone on first sign-in). */
data class Member(
    val uid: String,
    val email: String,
    val name: String,
    /** This member's default chip order on Home (recipient ids), set by a drag made while no chip has a pip. */
    val recipientOrder: List<String> = emptyList(),
    /** Today's dragged order, which overrides pip-first sorting until midnight. */
    val dayOrder: List<String> = emptyList(),
    /** ISO date [dayOrder] was saved; it applies only on that date. */
    val orderDate: String? = null,
    /** This member's own notification choices (never changed by anyone else). */
    val notifications: NotificationSettings = NotificationSettings(),
)

/** Per-member notification settings. Everything is off by default. Times are minutes after midnight. */
data class NotificationSettings(
    /**
     * What this member gets schedule reminders for ("Remind me"): a schedule id means all its day
     * parts; "scheduleId#part" means just that day part (e.g. only the midday half pill).
     */
    val remindSchedules: List<String> = emptyList(),
    /** 30 min before an opted-in slot's window closes, if the slot is still due. */
    val lastCall: Boolean = false,
    /** Day-end review notification at [reviewTime]. */
    val dayEndReview: Boolean = false,
    /** When this member's day-end review starts (also in the app). */
    val reviewTime: Int = 22 * 60,
    val quietHours: Boolean = false,
    val quietStart: Int = 22 * 60,
    val quietEnd: Int = 7 * 60,
    /** This member's own reminder time per day part (part key → minutes); missing = the household's time. */
    val partTimes: Map<String, Int> = emptyMap(),
    /**
     * Medications this member is reminded about at their own time ("scheduleId#part" → minutes),
     * in a separate reminder instead of with the day part's group.
     */
    val ownTimes: Map<String, Int> = emptyMap(),
    /** Recipients this member left out of their day-end review (in the app and the notification); everyone else is in. */
    val reviewOff: List<String> = emptyList(),
)

/** Whether this member's day-end review includes [recipientId] (yes unless they turned it off). */
fun NotificationSettings.reviews(recipientId: String): Boolean = recipientId !in reviewOff

/** This member's reminder time for a day part: their own, or the household's. */
fun NotificationSettings.partTime(part: DayPart, dayParts: DayPartSettings): Int =
    partTimes[part.key] ?: dayParts.reminder(part)

/** This member's own reminder time for one day part of a schedule, if it has one. */
fun NotificationSettings.ownTime(scheduleId: String, part: DayPart): Int? = ownTimes["$scheduleId#${part.key}"]

/** Sets (or with null clears) this member's own time for a day part. */
fun NotificationSettings.withPartTime(part: DayPart, minutes: Int?): NotificationSettings =
    copy(partTimes = if (minutes == null) partTimes - part.key else partTimes + (part.key to minutes))

/** Sets (or with null clears, back to the group) a medication's own reminder time. */
fun NotificationSettings.withOwnTime(scheduleId: String, part: DayPart, minutes: Int?): NotificationSettings {
    val k = "$scheduleId#${part.key}"
    return copy(ownTimes = if (minutes == null) ownTimes - k else ownTimes + (k to minutes))
}

/** Whether this member gets reminders for [part] of schedule [scheduleId]. */
fun NotificationSettings.remindsFor(scheduleId: String, part: DayPart): Boolean =
    scheduleId in remindSchedules || "$scheduleId#${part.key}" in remindSchedules

/** The day parts of a schedule (out of [parts]) this member gets reminders for. */
fun NotificationSettings.remindedParts(scheduleId: String, parts: List<DayPart>): Set<DayPart> =
    parts.filter { remindsFor(scheduleId, it) }.toSet()

/** Sets the reminded day parts of one schedule; all of [allParts] is stored as the whole schedule. */
fun NotificationSettings.withRemindParts(scheduleId: String, parts: Set<DayPart>, allParts: List<DayPart>): NotificationSettings {
    val others = remindSchedules.filter { it != scheduleId && !it.startsWith("$scheduleId#") }
    val mine = when {
        parts.isEmpty() -> emptyList()
        allParts.isNotEmpty() && parts.containsAll(allParts) -> listOf(scheduleId)
        else -> DayPart.entries.filter { it in parts }.map { "$scheduleId#${it.key}" }
    }
    return copy(remindSchedules = others + mine)
}

/** Who gets a rule-clear alert opted into on the record screen. */
enum class NotifyClear { ME, ALL }

enum class RecipientKind { PERSON, PET }

data class Recipient(
    val id: String,
    val name: String,
    val kind: RecipientKind,
    val colorIndex: Int,
    val initials: String,
    val archived: Boolean,
    /** ISO date (yyyy-MM-dd), display only. */
    val dateOfBirth: String?,
    /** Free text such as "18 kg", display only. Never used in any rule or calculation. */
    val weight: String?,
    /** ISO date the weight was last changed. */
    val weightUpdated: String?,
    /** Optional emoji shown in the avatar circle instead of the initials. The name is always shown too. */
    val emoji: String? = null,
)

data class MedType(
    val id: String,
    val name: String,
    val offerTemperature: Boolean,
    val order: Int,
)

data class DefaultDose(val amount: String, val unit: String)

data class Medication(
    val id: String,
    val name: String,
    val typeId: String?,
    val unit: String,
    val quickPicks: List<String>,
    val notes: String,
    /** Own interval rule: minimum hours between two administrations to the same recipient. */
    val intervalHours: Double?,
    /** Window cap rule: at most [capCount] administrations in any rolling [capHours]. */
    val capCount: Int?,
    val capHours: Double?,
    val archived: Boolean,
    /** False when created from the record screen and never edited since ("Rules not set up"). */
    val rulesSetUp: Boolean,
    /** Recipient id -> default dose for that recipient. */
    val defaultDoses: Map<String, DefaultDose>,
    /** What it looks like, drawn by the app next to its name (no image is stored). Null = no icon. */
    val icon: MedIcon? = null,
    /**
     * Who this medication is usually given to. Empty = everyone. Only decides where Record (and
     * Add schedule) list it without "Show all"; it never blocks recording it for anyone.
     */
    val recipientIds: List<String> = emptyList(),
) {
    /** True when this medication is listed for [recipientId] without "Show all". */
    fun isFor(recipientId: String) = recipientIds.isEmpty() || recipientId in recipientIds
    val hasIntervalRule get() = intervalHours != null && intervalHours > 0
    val hasCapRule get() = capCount != null && capCount > 0 && capHours != null && capHours > 0
}

/**
 * Existing (not archived) medications whose name matches what is typed in "New medication":
 * either name contains the other, ignoring capitals and spaces at the ends, from 3 letters.
 * Exact matches come first. Used to offer the existing one instead of a duplicate.
 */
fun matchingMedications(typed: String, meds: List<Medication>): List<Medication> {
    val t = typed.trim().lowercase()
    if (t.length < 3) return emptyList()
    return meds.filter { m ->
        val n = m.name.trim().lowercase()
        !m.archived && n.isNotEmpty() && (n.contains(t) || (n.length >= 3 && t.contains(n)))
    }.sortedWith(compareBy({ it.name.trim().lowercase() != t }, { it.name.lowercase() }))
}

/** TYPE_RELATIONSHIP is no longer checked; it stays so entries saved with it still show their rule check. */
enum class RuleKind { OWN_INTERVAL, TYPE_RELATIONSHIP, MED_RELATIONSHIP, WINDOW_CAP }

/**
 * A set rule that the administration would have violated when it was saved. Stored on the
 * administration so later rule changes never rewrite history.
 */
data class ViolationSnapshot(
    val kind: RuleKind,
    val hours: Double,
    val capCount: Int?,
    val typeName: String?,
    /** The other medication of a relationship rule. */
    val relatedName: String? = null,
    /** Time of the administration that caused the violation, if any. */
    val referenceAt: Long?,
    val referenceMedication: String?,
    val clearFrom: Long?,
    val countInWindow: Int?,
)

data class FieldChange(val field: String, val from: String, val to: String)

data class EditEntry(val at: Long, val byName: String, val changes: List<FieldChange>)

data class Administration(
    val id: String,
    val recipientId: String,
    val medicationId: String,
    val medicationName: String,
    val typeId: String?,
    val amount: String,
    val unit: String,
    val givenAt: Long,
    /** Null when given by a non-member caregiver. */
    val givenByUid: String?,
    val givenByName: String,
    val recordedByUid: String,
    val recordedByName: String,
    val recordedAt: Long,
    val note: String,
    val temperature: Double?,
    val violations: List<ViolationSnapshot>,
    val recordedAnyway: Boolean,
    val deleted: Boolean,
    val edits: List<EditEntry>,
    /** The schedule slot this entry fills (see ScheduleEngine.slotKey), or null. */
    val slotKey: String? = null,
    /** Rule-clear alert opted into when recording: for the recorder only, or all members. */
    val notifyClear: NotifyClear? = null,
    /** The schedule note this dose used: the place and use (indices) and the text as shown then. */
    val noteLoc: Int? = null,
    val noteUse: Int? = null,
    val noteText: String = "",
)

object EditFields {
    const val TIME = "time"
    const val AMOUNT = "amount"
    const val UNIT = "unit"
    const val GIVEN_BY = "givenBy"
    const val NOTE = "note"
    const val TEMPERATURE = "temperature"
    const val DELETED = "deleted"
    const val RESTORED = "restored"
    const val SLOT = "slot"
}

val STANDARD_UNITS = listOf("ml", "mg", "tablet", "drops", "puffs", "sachet")
