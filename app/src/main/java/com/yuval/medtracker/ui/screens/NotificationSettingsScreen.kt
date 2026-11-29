package com.yuval.medtracker.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.yuval.medtracker.data.reviews
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.notify.NotificationCenter
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.PickTimeDialog
import com.yuval.medtracker.ui.RemindMeRow
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.effectiveStatus
import com.yuval.medtracker.ui.fmtMinutes
import com.yuval.medtracker.ui.partName
import com.yuval.medtracker.ui.scheduleName

/** Opens the system screen that turns battery optimisation off for this app. */
@SuppressLint("BatteryLife")
fun openBatterySettings(context: Context) {
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(request) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
}

fun openNotificationSettings(context: Context) {
    val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    runCatching { context.startActivity(i) }
}

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 31) {
        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
    }
}

/**
 * First launch: ask for notification permission, then to be exempted from battery optimisation
 * so reminders aren't delayed. Asked once; both can be changed later in Notification settings.
 */
@Composable
fun FirstRunPrompts() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("medtracker_ui", Context.MODE_PRIVATE) }
    var step by remember { mutableIntStateOf(if (prefs.getBoolean(KEY_FIRST_RUN, false)) 0 else 1) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { step = 2 }

    LaunchedEffect(step) {
        if (step == 1) {
            if (Build.VERSION.SDK_INT >= 33 && !NotificationCenter.canPost(context)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else step = 2
        }
        if (step == 2 && NotificationCenter.batteryUnrestricted(context)) {
            prefs.edit().putBoolean(KEY_FIRST_RUN, true).apply()
            step = 0
        }
    }
    if (step == 2) {
        fun done() {
            prefs.edit().putBoolean(KEY_FIRST_RUN, true).apply()
            step = 0
        }
        AlertDialog(
            onDismissRequest = { done() },
            title = { Text(stringResource(R.string.battery_prompt_title)) },
            text = { Text(stringResource(R.string.battery_prompt_body)) },
            confirmButton = { TextButton(onClick = { done(); openBatterySettings(context) }) { Text(stringResource(R.string.battery_prompt_allow)) } },
            dismissButton = { TextButton(onClick = { done() }) { Text(stringResource(R.string.battery_prompt_later)) } },
        )
    }
}

private const val KEY_FIRST_RUN = "firstRunPromptsAsked"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsScreen(nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val s by vm.myNotificationSettings.collectAsStateWithLifecycle()
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    val dayParts by vm.dayParts.collectAsStateWithLifecycle()
    vm.recipients.collectAsStateWithLifecycle().value
    vm.medications.collectAsStateWithLifecycle().value
    var canPost by remember { mutableStateOf(NotificationCenter.canPost(context)) }
    var canExact by remember { mutableStateOf(NotificationCenter.canExact(context)) }
    var battery by remember { mutableStateOf(NotificationCenter.batteryUnrestricted(context)) }
    var picking by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canPost = NotificationCenter.canPost(context)
        if (!granted) openNotificationSettings(context)
    }
    // Phone settings can change while away from the app, so check again on return.
    LifecycleResumeEffect(Unit) {
        canPost = NotificationCenter.canPost(context)
        canExact = NotificationCenter.canExact(context)
        battery = NotificationCenter.batteryUnrestricted(context)
        onPauseOrDispose { }
    }

    @Composable
    fun switchRow(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    @Composable
    fun statusRow(title: String, ok: Boolean, okText: Int, notOkText: Int, action: Int, onFix: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(if (ok) okText else notOkText),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
            if (!ok) OutlinedButton(onClick = onFix) { Text(stringResource(action)) }
        }
    }

    AppScreen(title = stringResource(R.string.notif_settings_title), nav = nav) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(R.string.notif_settings_hint), style = MaterialTheme.typography.bodySmall)

            SectionTitle(stringResource(R.string.notif_phone_title))
            statusRow(stringResource(R.string.notif_phone_notifications), canPost, R.string.notif_status_allowed, R.string.notif_status_not_allowed, R.string.notif_action_allow) {
                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings(context)
            }
            if (Build.VERSION.SDK_INT >= 31) {
                statusRow(stringResource(R.string.notif_phone_alarms), canExact, R.string.notif_status_allowed, R.string.notif_status_alarms_off, R.string.notif_action_open) {
                    openExactAlarmSettings(context)
                }
            }
            statusRow(stringResource(R.string.notif_phone_battery), battery, R.string.notif_status_unrestricted, R.string.notif_status_optimised, R.string.notif_action_change) {
                openBatterySettings(context)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.my_times_title))
            Text(stringResource(R.string.my_times_hint), style = MaterialTheme.typography.bodySmall)
            com.yuval.medtracker.data.DayPart.entries.forEach { p ->
                val household = dayParts.reminder(p)
                val mine = s.partTimes[p.key]
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(context.partName(p), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (mine != null) stringResource(R.string.my_times_own, fmtMinutes(household)) else stringResource(R.string.my_times_household),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AssistChip(onClick = { picking = "part:" + p.key }, label = { Text(fmtMinutes(mine ?: household), fontWeight = FontWeight.Medium) })
                    if (mine != null) TextButton(onClick = { vm.setMyPartTime(p, null) }) { Text(stringResource(R.string.my_times_reset)) }
                    else Spacer(Modifier.width(64.dp))
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.notif_reminders_title))
            Text(stringResource(R.string.notif_reminders_hint), style = MaterialTheme.typography.bodySmall)
            val now = System.currentTimeMillis()
            val current = schedules.filter { vm.effectiveStatus(it, now) != ScheduleStatus.ENDED && vm.recipient(it.recipientId)?.archived == false }
                .sortedWith(compareBy({ vm.recipient(it.recipientId)?.name?.lowercase() }, { vm.scheduleName(it).lowercase() }))
            if (current.isEmpty()) Text(stringResource(R.string.notif_reminders_none), style = MaterialTheme.typography.bodySmall)
            current.forEach { sch ->
                RemindMeRow(sch, title = stringResource(R.string.schedules_row, vm.recipient(sch.recipientId)?.name ?: "", vm.scheduleName(sch)))
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            switchRow(stringResource(R.string.notif_last_call_title), stringResource(R.string.notif_last_call_hint), s.lastCall) {
                vm.saveNotificationSettings(s.copy(lastCall = it))
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            switchRow(stringResource(R.string.notif_review_title), stringResource(R.string.notif_review_hint), s.dayEndReview) {
                vm.saveNotificationSettings(s.copy(dayEndReview = it))
            }
            AssistChip(onClick = { picking = "review" }, label = { Text(stringResource(R.string.notif_review_time, fmtMinutes(s.reviewTime))) })
            Text(stringResource(R.string.notif_review_time_hint), style = MaterialTheme.typography.bodySmall)
            val reviewable = vm.recipients.collectAsStateWithLifecycle().value.filter { !it.archived }.sortedBy { it.name.lowercase() }
            if (reviewable.isNotEmpty()) {
                Text(stringResource(R.string.notif_review_recipients), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    reviewable.forEach { r ->
                        androidx.compose.material3.FilterChip(
                            selected = s.reviews(r.id),
                            onClick = { vm.setReviewFor(r.id, !s.reviews(r.id)) },
                            label = { Text(r.name) },
                            leadingIcon = { com.yuval.medtracker.ui.RecipientAvatar(r, size = 22) },
                        )
                    }
                }
                Text(stringResource(R.string.notif_review_recipients_hint), style = MaterialTheme.typography.bodySmall)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            switchRow(stringResource(R.string.notif_quiet_title), stringResource(R.string.notif_quiet_hint), s.quietHours) {
                vm.saveNotificationSettings(s.copy(quietHours = it))
            }
            if (s.quietHours) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { picking = "qs" }, label = { Text(stringResource(R.string.notif_quiet_from, fmtMinutes(s.quietStart))) })
                    AssistChip(onClick = { picking = "qe" }, label = { Text(stringResource(R.string.notif_quiet_until, fmtMinutes(s.quietEnd))) })
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.notif_rule_clear_title), fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.notif_rule_clear_hint), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(24.dp))
        }
    }

    picking?.takeIf { it.startsWith("part:") }?.let { which ->
        val p = com.yuval.medtracker.data.DayPart.entries.first { "part:" + it.key == which }
        val v = s.partTimes[p.key] ?: dayParts.reminder(p)
        PickTimeDialog(v / 60, v % 60, onPicked = { h, m -> vm.setMyPartTime(p, h * 60 + m) }, onDismiss = { picking = null })
    }
    picking?.takeIf { !it.startsWith("part:") }?.let { which ->
        val v = when (which) {
            "review" -> s.reviewTime
            "qs" -> s.quietStart
            else -> s.quietEnd
        }
        PickTimeDialog(
            hour = v / 60,
            minute = v % 60,
            onPicked = { h, m ->
                val t = h * 60 + m
                vm.saveNotificationSettings(
                    when (which) {
                        "review" -> s.copy(reviewTime = t)
                        "qs" -> s.copy(quietStart = t)
                        else -> s.copy(quietEnd = t)
                    },
                )
            },
            onDismiss = { picking = null },
        )
    }
}
