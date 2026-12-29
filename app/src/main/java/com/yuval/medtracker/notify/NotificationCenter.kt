package com.yuval.medtracker.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yuval.medtracker.MainActivity
import com.yuval.medtracker.R
import com.yuval.medtracker.data.DayPart
import com.yuval.medtracker.data.NotifKind
import com.yuval.medtracker.data.NotificationPlanner
import com.yuval.medtracker.data.PlannedNotification
import com.yuval.medtracker.data.PlannerInput
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turns the plan into notifications on this phone: posts the ones that should be showing,
 * updates them when their content changes, clears the ones no longer relevant, and sets one
 * alarm for the next time anything changes. Every phone does this for its own member.
 */
object NotificationCenter {
    private const val TAG = "NotificationCenter"
    private const val PREFS = "medtracker_notifications"
    private const val KEY_POSTED = "posted"
    /** While a reminder is showing, look again this often so one recorded on the other phone clears here. */
    private const val RECHECK_MS = 10 * 60_000L
    private const val ALARM_REQUEST = 7001

    const val EXTRA_RECIPIENT = "notif_recipient"
    const val EXTRA_MEDICATION = "notif_medication"
    const val EXTRA_KEY = "notif_key"

    private val lock = Any()

    private fun channelId(kind: NotifKind) = when (kind) {
        NotifKind.SCHEDULE_REMINDER -> "schedule_reminders"
        NotifKind.RULE_CLEAR -> "rule_clear"
        NotifKind.LAST_CALL -> "slot_last_call"
        NotifKind.DAY_END_REVIEW -> "day_end_review"
    }

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotifKind.SCHEDULE_REMINDER to R.string.channel_reminders,
            NotifKind.RULE_CLEAR to R.string.channel_rule_clear,
            NotifKind.LAST_CALL to R.string.channel_last_call,
            NotifKind.DAY_END_REVIEW to R.string.channel_review,
        ).forEach { (kind, name) ->
            nm.createNotificationChannel(NotificationChannel(channelId(kind), context.getString(name), NotificationManager.IMPORTANCE_HIGH))
        }
    }

    fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    private fun idOf(key: String) = key.hashCode()

    /** Applies a fresh plan to the notifications and to the Home screen widgets. [input] null means signed out. */
    suspend fun applyAll(context: Context, input: PlannerInput?) {
        apply(context, input)
        com.yuval.medtracker.widget.WidgetCenter.push(context, input)
    }

    /** Applies a fresh plan. [input] null means signed out: clear everything. */
    fun apply(context: Context, input: PlannerInput?) = synchronized(lock) {
        val nm = NotificationManagerCompat.from(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val posted = prefs.getStringSet(KEY_POSTED, emptySet()).orEmpty()
            .mapNotNull { line -> line.split('|').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .toMap().toMutableMap()
        if (input == null) {
            posted.keys.forEach { nm.cancel(idOf(it)) }
            prefs.edit().remove(KEY_POSTED).apply()
            cancelAlarm(context)
            return
        }
        val plan = NotificationPlanner.plan(input)
        val active = plan.filter { it.active }
        val showing = runCatching {
            context.getSystemService(NotificationManager::class.java).activeNotifications.map { it.id }.toSet()
        }.getOrDefault(emptySet())

        if (!canPost(context)) Log.w(TAG, "notifications not allowed on this phone")
        if (canPost(context)) {
            active.forEach { p ->
                val previous = posted[p.key]
                // Shown again quietly (no new sound) when it was posted before.
                val built = build(context, p, input, silent = previous != null)
                val signature = built.first
                // A dose reminder stays until its doses are recorded or skipped: if it was swiped away, post it again.
                val dismissedReminder = p.kind == NotifKind.SCHEDULE_REMINDER && previous != null && idOf(p.key) !in showing
                // Post new ones; update ones still showing whose text changed; other kinds stay dismissed once dismissed.
                if (previous == null || dismissedReminder || (previous != signature && idOf(p.key) in showing)) {
                    @SuppressLint("MissingPermission")
                    val ok = runCatching { nm.notify(idOf(p.key), built.second) }
                        .onFailure { Log.w(TAG, "could not post ${p.key}", it) }.isSuccess
                    if (ok) posted[p.key] = signature
                }
            }
        }
        val activeKeys = active.map { it.key }.toSet()
        posted.keys.filter { it !in activeKeys }.forEach { key ->
            nm.cancel(idOf(key))
            posted.remove(key)
        }
        prefs.edit().putStringSet(KEY_POSTED, posted.map { (k, v) -> "$k|$v" }.toSet()).apply()

        var wake = NotificationPlanner.nextWake(plan, input.now, input.zone)
        if (active.any { it.kind != NotifKind.RULE_CLEAR }) wake = minOf(wake, input.now + RECHECK_MS)
        // A Home screen widget is redrawn when a dose becomes due or missed.
        if (com.yuval.medtracker.widget.WidgetCenter.hasWidgets(context)) {
            com.yuval.medtracker.data.WidgetPlanner.nextChange(input)?.let { wake = minOf(wake, it) }
        }
        setAlarm(context, wake)
    }

    private fun setAlarm(context: Context, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context)
        if (canExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        Log.d(TAG, "next check at ${Instant.ofEpochMilli(at)}")
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        ALARM_REQUEST,
        Intent(context, NotifyReceiver::class.java).setAction(NotifyReceiver.ACTION_CHECK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    private fun partName(context: Context, part: DayPart?) = context.getString(
        when (part) {
            DayPart.MORNING -> R.string.part_morning
            DayPart.ONCE -> R.string.part_once
            DayPart.MIDDAY -> R.string.part_midday
            DayPart.EVENING, null -> R.string.part_evening
        },
    )

    /** The notification and a signature of its content (to tell when it needs updating). */
    private fun build(context: Context, p: PlannedNotification, input: PlannerInput, silent: Boolean): Pair<String, android.app.Notification> {
        val recipient = input.recipients.firstOrNull { it.id == p.recipientId }?.name ?: ""
        val text = when (p.kind) {
            NotifKind.SCHEDULE_REMINDER ->
                context.resources.getQuantityString(R.plurals.notif_reminder, p.count, recipient, partName(context, p.part), p.count)
            NotifKind.RULE_CLEAR -> context.getString(R.string.notif_rule_clear, recipient, p.medicationName ?: "")
            NotifKind.LAST_CALL -> context.getString(
                R.string.notif_last_call, recipient, p.medicationName ?: "", partName(context, p.part),
                hm.format(Instant.ofEpochMilli(p.windowEnd ?: p.at).atZone(input.zone)),
            )
            NotifKind.DAY_END_REVIEW -> context.resources.getQuantityString(R.plurals.notif_review, p.count, p.count)
        }
        // Reminder detail: the doses in the group.
        val detail = if (p.kind == NotifKind.SCHEDULE_REMINDER) {
            p.slotKeys.mapNotNull { key ->
                val parsed = com.yuval.medtracker.data.ScheduleEngine.parseKey(key) ?: return@mapNotNull null
                val sch = input.schedules.firstOrNull { it.id == parsed.scheduleId } ?: return@mapNotNull null
                val med = input.medications.firstOrNull { it.id == sch.medicationId }
                val dose = com.yuval.medtracker.data.ScheduleEngine.versionFor(sch, parsed.date)?.doses?.get(parsed.part) ?: return@mapNotNull null
                val line = context.getString(R.string.notif_dose_line, med?.name ?: sch.medicationName, dose.amount, dose.unit.ifBlank { med?.unit ?: "" }).trim()
                val note = com.yuval.medtracker.data.ScheduleNotes.nextLabel(sch, input.admins, input.slotStates.values.toList())
                if (note.isBlank()) line else "$line · $note"
            }.joinToString("\n")
        } else null

        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_KEY, p.key)
            .putExtra(EXTRA_RECIPIENT, p.recipientId)
        // A rule-clear alert opens the record screen for that recipient and medication.
        if (p.kind == NotifKind.RULE_CLEAR) open.putExtra(EXTRA_MEDICATION, p.medicationId)
        val contentIntent = PendingIntent.getActivity(context, idOf(p.key), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val b = NotificationCompat.Builder(context, channelId(p.kind))
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle(text)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setWhen(p.at)
            .setShowWhen(true)
            .setCategory(if (p.kind == NotifKind.RULE_CLEAR) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_REMINDER)
        if (!detail.isNullOrBlank()) {
            b.setContentText(detail.lineSequence().joinToString(" · "))
            b.setStyle(NotificationCompat.BigTextStyle().bigText(detail))
        } else {
            // One sentence: shown as body text so it wraps in full when expanded.
            b.setContentTitle(null)
            b.setContentText(text)
            b.setStyle(NotificationCompat.BigTextStyle().bigText(text))
        }
        // Record button only when none of the doses would violate a set rule.
        if (p.kind == NotifKind.SCHEDULE_REMINDER && p.recordable) {
            val record = Intent(context, RecordActionReceiver::class.java).putExtra(EXTRA_KEY, p.key)
            val recordIntent = PendingIntent.getBroadcast(context, idOf(p.key) + 1, record, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            b.addAction(0, context.getString(R.string.notif_action_record), recordIntent)
        }
        if (p.kind == NotifKind.SCHEDULE_REMINDER) {
            // Can't be swiped away (Android 14 and later still allow it: then it is posted again at once).
            b.setOngoing(true).setAutoCancel(false)
            if (silent) b.setSilent(true)
            val skip = Intent(context, SkipActionReceiver::class.java).putExtra(EXTRA_KEY, p.key)
            val skipIntent = PendingIntent.getBroadcast(context, idOf(p.key) + 2, skip, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            b.addAction(0, context.getString(R.string.notif_action_skip), skipIntent)
            val check = Intent(context, NotifyReceiver::class.java).setAction(NotifyReceiver.ACTION_CHECK)
            b.setDeleteIntent(PendingIntent.getBroadcast(context, idOf(p.key) + 3, check, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        val signature = listOf(text, detail.orEmpty(), p.recordable.toString()).joinToString("¦").hashCode().toString()
        return signature to b.build()
    }

    /** Called once the Record button has saved the doses. */
    fun cancel(context: Context, key: String) {
        NotificationManagerCompat.from(context).cancel(idOf(key))
    }
}
