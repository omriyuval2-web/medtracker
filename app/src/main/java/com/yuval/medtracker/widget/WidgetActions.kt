package com.yuval.medtracker.widget

import android.content.Context
import android.os.Build
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yuval.medtracker.data.SlotRecording
import com.yuval.medtracker.data.WidgetPlanner
import com.yuval.medtracker.notify.NotificationCenter
import java.util.concurrent.TimeUnit

// What happens when something on the widget is tapped. The tap itself only changes what the widget
// shows; saving runs as background work, one at a time, so a dose can't be saved twice by quick taps.

/** An avatar, or All. */
class SelectAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[WHO].orEmpty()
        WidgetCenter.edit(context, glanceId) {
            it[WidgetKeys.SELECTED] = id
            it.remove(WidgetKeys.CONFIRM)
            it.remove(WidgetKeys.CONFIRM_AT)
        }
    }

    companion object { val WHO = ActionParameters.Key<String>("who") }
}

/** A Record button: the first tap asks "Confirm?", the second saves the doses it shows. */
class RecordTapAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val target = parameters[TARGET] ?: return
        val keys = parameters[KEYS] ?: return
        val now = System.currentTimeMillis()
        var save = false
        WidgetCenter.edit(context, glanceId) { p ->
            save = false
            if (p[WidgetKeys.BUSY] != null && now - (p[WidgetKeys.BUSY_AT] ?: 0) < BUSY_MS) return@edit
            // A "Confirm?" left on the screen long after its time counts as a first tap again.
            if (p[WidgetKeys.CONFIRM] == target && now - (p[WidgetKeys.CONFIRM_AT] ?: 0) < CONFIRM_MS + 2_000) {
                save = true
                p[WidgetKeys.BUSY] = target
                p[WidgetKeys.BUSY_AT] = now
                p.remove(WidgetKeys.CONFIRM)
                p.remove(WidgetKeys.CONFIRM_AT)
            } else {
                p[WidgetKeys.CONFIRM] = target
                p[WidgetKeys.CONFIRM_AT] = now
            }
            p.remove(WidgetKeys.FAILED_AT)
        }
        if (save) WidgetWork.record(context, glanceId, keys) else WidgetWork.tidyIn(context, CONFIRM_MS)
    }

    companion object {
        val TARGET = ActionParameters.Key<String>("target")
        val KEYS = ActionParameters.Key<String>("keys")
    }
}

/** Undo on a dose just recorded from the widget. */
class UndoTapAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[ADMIN] ?: return
        WidgetCenter.edit(context, glanceId) {
            it[WidgetKeys.BUSY] = "u:$id"
            it[WidgetKeys.BUSY_AT] = System.currentTimeMillis()
        }
        WidgetWork.undo(context, glanceId, id)
    }

    companion object { val ADMIN = ActionParameters.Key<String>("admin") }
}

object WidgetWork {
    private const val SAVE = "widget_save"
    private const val REFRESH = "widget_refresh"
    private const val TIDY = "widget_tidy"
    internal const val WIDGET = "widget"
    internal const val KEYS = "keys"
    internal const val UNDO = "undo"

    private fun OneTimeWorkRequest.Builder.soon() = apply {
        // Older phones would need a visible notification for this; there the work starts normally.
        if (Build.VERSION.SDK_INT >= 31) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
    }

    private fun save(context: Context, vararg data: Pair<String, Any?>) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            SAVE, ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<WidgetSaveWorker>().setInputData(workDataOf(*data)).soon().build(),
        )
    }

    fun record(context: Context, id: GlanceId, keys: String) =
        save(context, WIDGET to GlanceAppWidgetManager(context).getAppWidgetId(id), KEYS to keys)

    fun undo(context: Context, id: GlanceId, adminId: String) =
        save(context, WIDGET to GlanceAppWidgetManager(context).getAppWidgetId(id), UNDO to adminId)

    fun refresh(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            REFRESH, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WidgetRefreshWorker>().soon().build(),
        )
    }

    fun tidyIn(context: Context, ms: Long) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            TIDY, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetTidyWorker>().setInitialDelay(ms.coerceAtLeast(0) + 100, TimeUnit.MILLISECONDS).build(),
        )
    }
}

/** Reads the latest data and redraws the widgets (and notifications). */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val backend = WidgetCenter.backend
        if (!backend.signedIn()) NotificationCenter.applyAll(applicationContext, null)
        else backend.load()?.let { NotificationCenter.applyAll(applicationContext, it.input) }
        return Result.success()
    }
}

/** Takes back "Confirm?", Undo and messages once their time is up. */
class WidgetTidyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetCenter.tidy(applicationContext)?.let { kotlinx.coroutines.delay((it - System.currentTimeMillis()).coerceIn(0, UNDO_MS) + 100) }
        WidgetCenter.tidy(applicationContext)
        return Result.success()
    }
}

/**
 * Saves (or undoes) doses from a widget. It reads the latest data first, so a dose already recorded
 * on another phone isn't recorded again, and nothing is saved if a set rule would now be violated.
 */
class WidgetSaveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val id = GlanceAppWidgetManager(app).getGlanceIdBy(inputData.getInt(WidgetWork.WIDGET, 0))
        val backend = WidgetCenter.backend
        val loaded = runCatching { if (backend.signedIn()) backend.load() else null }.getOrNull()
        if (loaded == null) {
            WidgetCenter.edit(app, id) {
                it.remove(WidgetKeys.BUSY)
                it.remove(WidgetKeys.BUSY_AT)
                it[WidgetKeys.FAILED_AT] = System.currentTimeMillis()
            }
            if (!backend.signedIn()) NotificationCenter.applyAll(app, null)
            WidgetWork.tidyIn(app, FAILED_MS)
            return Result.success()
        }
        val now = System.currentTimeMillis()
        var input = loaded.input.copy(now = now)
        val undo = inputData.getString(WidgetWork.UNDO)
        var written = emptyList<com.yuval.medtracker.data.Administration>()
        if (undo != null) {
            backend.undo(loaded, undo)
            input = input.copy(admins = input.admins.map { if (it.id == undo) it.copy(deleted = true) else it })
        } else {
            val keys = inputData.getString(WidgetWork.KEYS).orEmpty().split('\n').toSet()
            // Only those still open: recorded or skipped elsewhere in the meantime are left alone.
            val views = WidgetPlanner.openViews(input).filter { it.slot.key in keys }
            val meds = input.medications.associateBy { it.id }
            if (SlotRecording.noneWouldViolate(views, meds, input.relationships, input.admins.filter { !it.deleted }, now)) {
                written = backend.record(loaded, views, now)
                input = input.copy(admins = input.admins + written)
            }
        }
        androidx.glance.appwidget.state.updateAppWidgetState(app, id) { p ->
            p.remove(WidgetKeys.BUSY)
            p.remove(WidgetKeys.BUSY_AT)
            val recent = p[WidgetKeys.RECENT].orEmpty().filter { it.substringBefore('|') != undo } + written.map { "${it.id}|$now" }
            if (recent.isEmpty()) p.remove(WidgetKeys.RECENT) else p[WidgetKeys.RECENT] = recent.toSet()
        }
        NotificationCenter.applyAll(app, input)
        WidgetWork.tidyIn(app, UNDO_MS)
        backend.settle()
        return Result.success()
    }
}
