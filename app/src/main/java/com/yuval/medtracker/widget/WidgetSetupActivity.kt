package com.yuval.medtracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.yuval.medtracker.MainActivity
import com.yuval.medtracker.R
import com.yuval.medtracker.data.ChipOrder
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.theme.MedTrackerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Starting sizes offered in Settings; any widget can be resized afterwards. */
private enum class WidgetSize(val label: Int, val receiver: Class<*>) {
    SMALL(R.string.widget_size_small, PinSmallReceiver::class.java),
    WIDE(R.string.widget_size_wide, PinWideReceiver::class.java),
    LARGE(R.string.widget_size_large, PinLargeReceiver::class.java),
}

/**
 * Chooses a widget's recipients. Opened by the phone when a widget is placed or its settings are
 * opened, and by "Add widget" in Settings, where it also asks for a starting size.
 */
class WidgetSetupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val placing = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        // Backing out while placing a widget cancels it.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        setContent {
            MedTrackerTheme {
                Surface(Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    var recipients by remember { mutableStateOf<List<Recipient>?>(null) }
                    var ticked by remember { mutableStateOf<Set<String>>(emptySet()) }
                    var existing by remember { mutableStateOf(false) }
                    var problem by remember { mutableStateOf<Int?>(null) }
                    var attempt by remember { mutableStateOf(0) }
                    LaunchedEffect(attempt) {
                        problem = null
                        if (!WidgetCenter.backend.signedIn()) { problem = R.string.widget_setup_signed_out; return@LaunchedEffect }
                        val input = WidgetCenter.backend.load()?.input
                        if (input == null) { problem = R.string.widget_setup_failed; return@LaunchedEffect }
                        val saved = if (placing) runCatching {
                            val id = GlanceAppWidgetManager(this@WidgetSetupActivity).getGlanceIdBy(widgetId)
                            getAppWidgetState(this@WidgetSetupActivity, PreferencesGlanceStateDefinition, id)[WidgetKeys.RECIPIENTS]
                        }.getOrNull() else null
                        existing = saved != null
                        val byId = input.recipients.sortedBy { it.name.lowercase() }.associateBy { it.id }
                        val list = ChipOrder.sort(byId.keys.toList(), emptySet(), input.recipientOrder, emptyList()).map { byId.getValue(it) }
                        val start = saved ?: WidgetCenter.pendingRecipients(this@WidgetSetupActivity).takeIf { placing }
                        ticked = list.map { it.id }.filter { start == null || it in start }.toSet()
                        recipients = list
                    }
                    WidgetSetup(
                        recipients, ticked, problem, pinning = !placing, existing = existing,
                        onToggle = { id -> ticked = if (id in ticked) ticked - id else ticked + id },
                        onRetry = { attempt++ },
                        onDone = { size ->
                            if (placing) scope.launch { save(widgetId, ticked) } else pin(size, ticked)
                        },
                    )
                }
            }
        }
    }

    private suspend fun save(widgetId: Int, ids: Set<String>) {
        saveRecipients(applicationContext, widgetId, ids)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }

    /** Asks the phone's Home screen to add the widget; the phone shows its own confirmation. */
    private fun pin(size: WidgetSize, ids: Set<String>) {
        WidgetCenter.setPending(this, ids)
        val added = PendingIntent.getBroadcast(
            this, 0,
            Intent(this, WidgetPinnedReceiver::class.java).putStringArrayListExtra(WidgetPinnedReceiver.RECIPIENTS, ArrayList(ids)),
            // The phone fills in the new widget's id.
            PendingIntent.FLAG_UPDATE_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
        )
        val manager = AppWidgetManager.getInstance(this)
        val asked = manager.isRequestPinAppWidgetSupported &&
            runCatching { manager.requestPinAppWidget(ComponentName(this, size.receiver), null, added) }.getOrDefault(false)
        if (asked) finish() else Toast.makeText(this, R.string.widget_pin_unsupported, Toast.LENGTH_LONG).show()
    }

    companion object {
        suspend fun saveRecipients(context: Context, widgetId: Int, ids: Set<String>) {
            WidgetCenter.edit(context, GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)) {
                it[WidgetKeys.RECIPIENTS] = ids
                it.remove(WidgetKeys.SELECTED)
            }
            WidgetWork.refresh(context)
        }
    }
}

/** The phone added the widget asked for in Settings: give it the recipients ticked there. */
class WidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val ids = intent.getStringArrayListExtra(RECIPIENTS)?.toSet() ?: return
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetSetupActivity.saveRecipients(context.applicationContext, id, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object { const val RECIPIENTS = "recipients" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WidgetSetup(
    recipients: List<Recipient>?,
    ticked: Set<String>,
    problem: Int?,
    pinning: Boolean,
    existing: Boolean,
    onToggle: (String) -> Unit,
    onRetry: () -> Unit,
    onDone: (WidgetSize) -> Unit,
) {
    var size by remember { mutableStateOf(WidgetSize.SMALL) }
    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.widget_setup_title), style = MaterialTheme.typography.headlineSmall)
        if (problem != null) {
            Text(stringResource(problem))
            val context = LocalContext.current
            if (problem == R.string.widget_setup_signed_out) {
                Button({ context.startActivity(Intent(context, MainActivity::class.java)) }) { Text(stringResource(R.string.widget_open_app)) }
            } else Button(onRetry) { Text(stringResource(R.string.widget_try_again)) }
            return@Column
        }
        if (recipients == null) {
            CircularProgressIndicator(Modifier.padding(24.dp).align(Alignment.CenterHorizontally))
            return@Column
        }
        Text(stringResource(R.string.widget_setup_question))
        recipients.forEach { r ->
            Row(
                Modifier.fillMaxWidth().toggleable(r.id in ticked, role = Role.Checkbox) { onToggle(r.id) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(r.id in ticked, null, Modifier.padding(12.dp))
                RecipientAvatar(r, 32)
                Text(r.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
            }
        }
        if (pinning) {
            Text(stringResource(R.string.widget_size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WidgetSize.entries.forEach { s -> FilterChip(size == s, { size = s }, { Text(stringResource(s.label)) }) }
            }
            Text(stringResource(R.string.widget_size_hint), style = MaterialTheme.typography.bodySmall)
        }
        Button({ onDone(size) }, Modifier.fillMaxWidth(), enabled = ticked.isNotEmpty()) {
            Text(stringResource(if (existing) R.string.action_save else R.string.widget_add))
        }
    }
}

/** "Home screen widget" in Settings. */
@Composable
fun WidgetSetting() {
    val context = LocalContext.current
    Column {
        Text(stringResource(R.string.widget_setting_text))
        OutlinedButton({ context.startActivity(Intent(context, WidgetSetupActivity::class.java)) }) { Text(stringResource(R.string.widget_add)) }
    }
}
