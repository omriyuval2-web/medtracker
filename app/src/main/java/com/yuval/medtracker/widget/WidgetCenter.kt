package com.yuval.medtracker.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.data.DayPart
import com.yuval.medtracker.data.PlannerInput
import com.yuval.medtracker.data.SlotView
import com.yuval.medtracker.data.WidgetNext
import com.yuval.medtracker.data.WidgetPlanner
import com.yuval.medtracker.data.WidgetRecipient
import com.yuval.medtracker.data.WidgetRow
import com.yuval.medtracker.data.WidgetSnapshot
import com.yuval.medtracker.notify.BackgroundData
import com.yuval.medtracker.ui.theme.ThemePrefs
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/** What each widget remembers on this phone. */
internal object WidgetKeys {
    /** Ticked recipients. */
    val RECIPIENTS = stringSetPreferencesKey("recipients")
    /** The avatar tapped on the widget; "" or absent = All. */
    val SELECTED = stringPreferencesKey("selected")
    val SNAPSHOT = stringPreferencesKey("snapshot")
    val THEME = stringPreferencesKey("theme")
    /** The button waiting for its second tap, and when it was first tapped. */
    val CONFIRM = stringPreferencesKey("confirm")
    val CONFIRM_AT = longPreferencesKey("confirmAt")
    /** The button whose doses are being saved. */
    val BUSY = stringPreferencesKey("busy")
    val BUSY_AT = longPreferencesKey("busyAt")
    /** Doses just recorded here ("administration id|time"), still offering Undo. */
    val RECENT = stringSetPreferencesKey("recent")
    val FAILED_AT = longPreferencesKey("failedAt")
}

internal const val CONFIRM_MS = 5_000L
internal const val UNDO_MS = 10_000L
internal const val FAILED_MS = 8_000L
internal const val BUSY_MS = 60_000L

internal fun recentIds(set: Set<String>?): Set<String> = set.orEmpty().map { it.substringBefore('|') }.toSet()

/** Where the widget reads and saves doses. Debug builds can swap it for made-up data. */
interface WidgetBackend {
    fun signedIn(): Boolean
    suspend fun load(): BackgroundData.Loaded?
    fun record(loaded: BackgroundData.Loaded, views: List<SlotView>, now: Long): List<Administration>
    fun undo(loaded: BackgroundData.Loaded, adminId: String)
    /** Gives the writes a moment to reach the server, so the other phone clears too. */
    suspend fun settle()
}

private object FirestoreBackend : WidgetBackend {
    override fun signedIn() = Firebase.auth.currentUser != null
    override suspend fun load() = withTimeoutOrNull(25_000) { BackgroundData.load() }
    override fun record(loaded: BackgroundData.Loaded, views: List<SlotView>, now: Long) = BackgroundData.record(loaded, views, now)
    override fun undo(loaded: BackgroundData.Loaded, adminId: String) = BackgroundData.undo(loaded, adminId)
    override suspend fun settle() {
        withTimeoutOrNull(8_000) { Firebase.firestore.waitForPendingWrites().await() }
    }
}

/** Keeps every MedTracker widget on this phone up to date. */
object WidgetCenter {
    var backend: WidgetBackend = FirestoreBackend

    private const val PREFS = "medtracker_widget"
    private const val PENDING = "pending"
    private const val PENDING_AT = "pendingAt"
    private const val PENDING_MS = 10 * 60_000L

    private val receivers = listOf(
        DueWidgetReceiver::class.java, PinSmallReceiver::class.java, PinWideReceiver::class.java, PinLargeReceiver::class.java,
    )

    fun hasWidgets(context: Context): Boolean {
        val m = AppWidgetManager.getInstance(context) ?: return false
        return receivers.any { m.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    }

    private suspend fun ids(context: Context): List<GlanceId> =
        GlanceAppWidgetManager(context).getGlanceIds(DueWidget::class.java)

    /** Changes one widget's state and redraws it. */
    internal suspend fun edit(context: Context, id: GlanceId, change: (MutablePreferences) -> Unit) {
        updateAppWidgetState(context, id) { change(it) }
        DueWidget().update(context, id)
    }

    internal suspend fun editAll(context: Context, change: (MutablePreferences) -> Unit) {
        if (hasWidgets(context)) ids(context).forEach { id -> runCatching { edit(context, id, change) } }
    }

    /** Fresh data for every widget; null means signed out. */
    suspend fun push(context: Context, input: PlannerInput?) {
        if (!hasWidgets(context)) return
        val snapshot = (input?.let { WidgetPlanner.snapshot(it.copy(now = System.currentTimeMillis())) } ?: WidgetSnapshot(false)).toJson()
        val theme = ThemePrefs.state(context.applicationContext).value.name
        val pending = pendingRecipients(context)
        editAll(context) { p ->
            p[WidgetKeys.SNAPSHOT] = snapshot
            p[WidgetKeys.THEME] = theme
            if (p[WidgetKeys.RECIPIENTS] == null && pending != null) p[WidgetKeys.RECIPIENTS] = pending
        }
    }

    /** The app's Appearance setting changed. */
    suspend fun redraw(context: Context) {
        val theme = ThemePrefs.state(context.applicationContext).value.name
        editAll(context) { it[WidgetKeys.THEME] = theme }
    }

    // ---- Recipients chosen in the app for a widget the launcher is about to add ----

    fun setPending(context: Context, recipients: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(PENDING, recipients).putLong(PENDING_AT, System.currentTimeMillis()).apply()
    }

    fun pendingRecipients(context: Context): Set<String>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - prefs.getLong(PENDING_AT, 0) > PENDING_MS) return null
        return prefs.getStringSet(PENDING, null)?.toSet()
    }

    /** Clears confirmations, Undo and messages whose time is up. Returns when the next one is, or null. */
    internal suspend fun tidy(context: Context): Long? {
        val now = System.currentTimeMillis()
        var next: Long? = null
        fun later(at: Long) { next = minOf(next ?: at, at) }
        editAll(context) { p -> tidied(p, now).forEach { later(it) } }
        return next
    }

    private fun tidied(p: MutablePreferences, now: Long): List<Long> {
        val later = mutableListOf<Long>()
        fun check(at: Preferences.Key<Long>, ms: Long, vararg remove: Preferences.Key<*>) {
            val end = (p[at] ?: return) + ms
            if (end <= now) (remove.toList() + at).forEach { p.remove(it) } else later += end
        }
        check(WidgetKeys.CONFIRM_AT, CONFIRM_MS, WidgetKeys.CONFIRM)
        check(WidgetKeys.BUSY_AT, BUSY_MS, WidgetKeys.BUSY)
        check(WidgetKeys.FAILED_AT, FAILED_MS)
        val keep = p[WidgetKeys.RECENT].orEmpty().filter { (it.substringAfter('|').toLongOrNull() ?: 0) + UNDO_MS > now }.toSet()
        if (keep.isEmpty()) p.remove(WidgetKeys.RECENT) else p[WidgetKeys.RECENT] = keep
        keep.forEach { later += it.substringAfter('|').toLong() + UNDO_MS }
        return later
    }
}

// ---- Snapshot as text, so a widget can draw without opening the database ----

internal fun WidgetSnapshot.toJson(): String = JSONObject().apply {
    put("in", signedIn)
    put("who", JSONArray(recipients.map { JSONArray(listOf(it.id, it.name, it.emoji, it.initials, it.colorIndex)) }))
    put("rows", JSONArray(rows.map { r ->
        JSONObject().put("k", r.key).put("r", r.recipientId).put("m", r.medicationId).put("p", r.part.key).put("n", r.name)
            .put("d", r.dose).put("x", r.missed).put("v", r.breaksRule).putOpt("a", r.adminId).putOpt("t", r.recordedAt)
    }))
    put("rg", JSONArray(ruleGroups.toList()))
    put("rr", JSONArray(ruleRecipients.toList()))
    put("next", JSONObject().also { o -> next.forEach { (id, n) -> o.put(id, JSONArray(listOf(n.part.key, n.at))) } })
}.toString()

private fun JSONArray.strings() = (0 until length()).map { getString(it) }

internal fun widgetSnapshot(text: String?): WidgetSnapshot? = text?.let {
    runCatching {
        val o = JSONObject(it)
        val who = o.getJSONArray("who")
        val rows = o.getJSONArray("rows")
        val next = o.getJSONObject("next")
        WidgetSnapshot(
            signedIn = o.getBoolean("in"),
            recipients = (0 until who.length()).map { i ->
                who.getJSONArray(i).let { a -> WidgetRecipient(a.getString(0), a.getString(1), a.getString(2), a.getString(3), a.getInt(4)) }
            },
            rows = (0 until rows.length()).map { i ->
                rows.getJSONObject(i).let { r ->
                    WidgetRow(
                        r.getString("k"), r.getString("r"), r.getString("m"), DayPart.of(r.getString("p"))!!, r.getString("n"),
                        r.getString("d"), r.getBoolean("x"), r.getBoolean("v"),
                        if (r.has("a")) r.getString("a") else null, if (r.has("t")) r.getLong("t") else null,
                    )
                }
            },
            ruleGroups = o.getJSONArray("rg").strings().toSet(),
            ruleRecipients = o.getJSONArray("rr").strings().toSet(),
            next = next.keys().asSequence().associateWith { id ->
                next.getJSONArray(id).let { a -> WidgetNext(DayPart.of(a.getString(0))!!, a.getLong(1)) }
            },
        )
    }.getOrNull()
}
