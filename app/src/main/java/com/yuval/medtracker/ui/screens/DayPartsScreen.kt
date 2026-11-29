package com.yuval.medtracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.DayPart
import com.yuval.medtracker.data.DayPartProblem
import com.yuval.medtracker.data.DayPartSettings
import com.yuval.medtracker.ui.AmberBox
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.LocalAppMessages
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.PickTimeDialog
import com.yuval.medtracker.ui.fmtMinutes
import com.yuval.medtracker.ui.partName
import com.yuval.medtracker.ui.saveDayParts

/** Which time is being edited. */
private enum class DpField { MS, ME, DS, DE, ES, EE, OS, OE, MR, OR, DR, ER }

private fun DayPartSettings.get(f: DpField) = when (f) {
    DpField.MS -> morningStart; DpField.ME -> morningEnd
    DpField.DS -> middayStart; DpField.DE -> middayEnd
    DpField.ES -> eveningStart; DpField.EE -> eveningEnd
    DpField.OS -> onceStart; DpField.OE -> onceEnd
    DpField.MR -> morningReminder; DpField.OR -> onceReminder; DpField.DR -> middayReminder; DpField.ER -> eveningReminder
}

private fun DayPartSettings.with(f: DpField, v: Int) = when (f) {
    DpField.MS -> copy(morningStart = v); DpField.ME -> copy(morningEnd = v)
    DpField.DS -> copy(middayStart = v); DpField.DE -> copy(middayEnd = v)
    DpField.ES -> copy(eveningStart = v); DpField.EE -> copy(eveningEnd = v)
    DpField.OS -> copy(onceStart = v); DpField.OE -> copy(onceEnd = v)
    DpField.MR -> copy(morningReminder = v); DpField.OR -> copy(onceReminder = v)
    DpField.DR -> copy(middayReminder = v); DpField.ER -> copy(eveningReminder = v)
}

private fun problemText(p: DayPartProblem) = when (p) {
    DayPartProblem.MORNING_WINDOW -> R.string.dayparts_problem_morning_window
    DayPartProblem.MIDDAY_WINDOW -> R.string.dayparts_problem_midday_window
    DayPartProblem.EVENING_WINDOW -> R.string.dayparts_problem_evening_window
    DayPartProblem.ONCE_WINDOW -> R.string.dayparts_problem_once_window
    DayPartProblem.MORNING_MIDDAY_OVERLAP -> R.string.dayparts_problem_morning_midday
    DayPartProblem.MIDDAY_EVENING_OVERLAP -> R.string.dayparts_problem_midday_evening
    DayPartProblem.MORNING_REMINDER -> R.string.dayparts_problem_morning_reminder
    DayPartProblem.MIDDAY_REMINDER -> R.string.dayparts_problem_midday_reminder
    DayPartProblem.EVENING_REMINDER -> R.string.dayparts_problem_evening_reminder
    DayPartProblem.ONCE_REMINDER -> R.string.dayparts_problem_once_reminder
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayPartsScreen(nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val messages = LocalAppMessages.current
    val stored by vm.dayParts.collectAsStateWithLifecycle()
    var edited by remember { mutableStateOf<DayPartSettings?>(null) }
    var picking by rememberSaveable { mutableStateOf<DpField?>(null) }
    LaunchedEffect(stored) { if (edited == null) edited = stored }
    val s = edited ?: stored
    val problems = s.problems()

    @Composable
    fun timeChip(label: Int, f: DpField) {
        AssistChip(onClick = { picking = f }, label = { Text(stringResource(label, fmtMinutes(s.get(f)))) })
    }

    @Composable
    fun section(part: DayPart, content: @Composable () -> Unit) {
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(context.partName(part), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                content()
            }
        }
    }

    AppScreen(title = stringResource(R.string.dayparts_title), nav = nav) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.dayparts_hint), style = MaterialTheme.typography.bodySmall)

            section(DayPart.MORNING) {
                Text(stringResource(R.string.dayparts_window), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { timeChip(R.string.dayparts_opens, DpField.MS); timeChip(R.string.dayparts_closes, DpField.ME) }
                timeChip(R.string.dayparts_reminder_value, DpField.MR)
            }
            section(DayPart.ONCE) {
                Text(stringResource(R.string.dayparts_window), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { timeChip(R.string.dayparts_opens, DpField.OS); timeChip(R.string.dayparts_closes, DpField.OE) }
                timeChip(R.string.dayparts_reminder_value, DpField.OR)
            }
            section(DayPart.MIDDAY) {
                Text(stringResource(R.string.dayparts_window), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { timeChip(R.string.dayparts_opens, DpField.DS); timeChip(R.string.dayparts_closes, DpField.DE) }
                timeChip(R.string.dayparts_reminder_value, DpField.DR)
            }
            section(DayPart.EVENING) {
                Text(stringResource(R.string.dayparts_window), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { timeChip(R.string.dayparts_opens, DpField.ES); timeChip(R.string.dayparts_closes, DpField.EE) }
                timeChip(R.string.dayparts_reminder_value, DpField.ER)
            }

            if (problems.isNotEmpty()) {
                // A form error (red), not a medication status.
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.dayparts_fix), fontWeight = FontWeight.Medium)
                        problems.forEach { Text(stringResource(problemText(it))) }
                    }
                }
            }
            TextButton(onClick = { edited = DayPartSettings() }) { Text(stringResource(R.string.dayparts_reset)) }
            Button(
                onClick = {
                    vm.saveDayParts(s)
                    messages.show(context.getString(R.string.dayparts_saved))
                    nav.popBackStack()
                },
                enabled = problems.isEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.action_save)) }
            Spacer(Modifier.height(24.dp))
        }
    }

    picking?.let { f ->
        val v = s.get(f)
        PickTimeDialog(
            hour = v / 60,
            minute = v % 60,
            onPicked = { h, m -> edited = s.with(f, h * 60 + m) },
            onDismiss = { picking = null },
        )
    }
}
