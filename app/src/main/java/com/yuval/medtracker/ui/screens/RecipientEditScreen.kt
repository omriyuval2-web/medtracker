package com.yuval.medtracker.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import java.text.BreakIterator

import com.yuval.medtracker.ui.activeOrPausedSchedules
import com.yuval.medtracker.ui.effectiveStatus
import com.yuval.medtracker.ui.scheduleName

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.PickDateDialog
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.SectionTitle
import com.yuval.medtracker.ui.fmtAge
import com.yuval.medtracker.ui.fmtIsoDate
import com.yuval.medtracker.ui.theme.RecipientColors
import java.time.LocalDate

@Composable
fun RecipientEditScreen(nav: NavController, id: String?) {
    val vm = LocalAppViewModel.current
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val existing = id?.let { rid -> recipients.firstOrNull { it.id == rid } }
    AppScreen(
        title = stringResource(if (id == null) R.string.recipient_title_new else R.string.recipient_title),
        nav = nav,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                id == null -> RecipientForm(
                    Recipient("", "", RecipientKind.PERSON, recipients.size % RecipientColors.size, "", false, null, null, null),
                    nav,
                )
                existing != null -> RecipientForm(existing, nav)
                else -> Text(stringResource(R.string.loading))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientForm(initial: Recipient, nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var colorIndex by rememberSaveable { mutableStateOf(initial.colorIndex) }
    var initials by rememberSaveable { mutableStateOf(initial.initials) }
    var emoji by rememberSaveable { mutableStateOf(initial.emoji ?: "") }
    var dob by rememberSaveable { mutableStateOf(initial.dateOfBirth) }
    var weight by rememberSaveable { mutableStateOf(initial.weight ?: "") }
    var archived by rememberSaveable { mutableStateOf(initial.archived) }
    var nameError by remember { mutableStateOf(false) }
    var showDob by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val preview = initial.copy(name = name, kind = kind, colorIndex = colorIndex, initials = initials, emoji = emoji.ifBlank { null })
    // Preview: the circle (emoji or initials) always appears with the name beside it.
    Row(verticalAlignment = Alignment.CenterVertically) {
        RecipientAvatar(preview, size = 56)
        Spacer(Modifier.width(12.dp))
        Text(name.ifBlank { stringResource(R.string.recipient_name) }, style = MaterialTheme.typography.titleMedium)
    }

    OutlinedTextField(
        value = name, onValueChange = { name = it; nameError = false },
        label = { Text(stringResource(R.string.recipient_name)) },
        isError = nameError,
        supportingText = { if (nameError) Text(stringResource(R.string.error_name_required)) },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )

    SectionTitle(stringResource(R.string.recipient_kind))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = kind == RecipientKind.PERSON,
            onClick = { kind = RecipientKind.PERSON },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
        ) { Text(stringResource(R.string.kind_person)) }
        SegmentedButton(
            selected = kind == RecipientKind.PET,
            onClick = { kind = RecipientKind.PET },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
        ) { Text(stringResource(R.string.kind_pet)) }
    }

    SectionTitle(stringResource(R.string.recipient_colour))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RecipientColors.forEachIndexed { i, c ->
            val cd = stringResource(R.string.recipient_colour_cd, i + 1)
            Box(
                Modifier
                    .size(36.dp)
                    .background(c, CircleShape)
                    .border(if (i == colorIndex) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    .clickable { colorIndex = i }
                    .semantics { contentDescription = cd },
            )
        }
    }

    OutlinedTextField(
        value = initials, onValueChange = { initials = it.take(3) },
        label = { Text(stringResource(R.string.recipient_initials)) },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )

    // Optional emoji for the circle (any emoji from the keyboard, or one of these).
    SectionTitle(stringResource(R.string.recipient_emoji))
    Text(stringResource(R.string.recipient_emoji_hint), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EMOJI_CHOICES.forEach { e ->
            FilterChip(selected = emoji == e, onClick = { emoji = if (emoji == e) "" else e }, label = { Text(e) })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = emoji,
            onValueChange = { emoji = firstGrapheme(it) },
            label = { Text(stringResource(R.string.recipient_emoji_other)) },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        if (emoji.isNotEmpty()) TextButton(onClick = { emoji = "" }) { Text(stringResource(R.string.action_clear)) }
    }

    SectionTitle(stringResource(R.string.recipient_dob))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            fmtIsoDate(dob)?.let { d -> context.fmtAge(dob)?.let { "$d · ${context.getString(R.string.recipient_age, it)}" } ?: d }
                ?: stringResource(R.string.recipient_dob_none),
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { showDob = true }) { Text(stringResource(R.string.action_set)) }
        if (dob != null) TextButton(onClick = { dob = null }) { Text(stringResource(R.string.action_clear)) }
    }

    OutlinedTextField(
        value = weight, onValueChange = { weight = it },
        label = { Text(stringResource(R.string.recipient_weight_label)) },
        supportingText = {
            fmtIsoDate(initial.weightUpdated)?.let { Text(stringResource(R.string.recipient_weight_updated, it)) }
        },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.recipient_display_only_note), style = MaterialTheme.typography.bodySmall)

    // Just for you: this member's own choices for this recipient (saved straight away, not with Save).
    if (initial.id.isNotEmpty()) {
        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp))
        SectionTitle(stringResource(R.string.forme_title))
        com.yuval.medtracker.ui.ReviewForMeSwitch(initial)
        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp))
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.recipient_archived))
            Text(stringResource(R.string.recipient_archived_hint), style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = archived, onCheckedChange = { archived = it })
    }

    Spacer(Modifier.height(8.dp))
    Button(
        onClick = {
            if (name.isBlank()) { nameError = true; return@Button }
            val w = weight.trim().ifEmpty { null }
            val weightUpdated = if (w != initial.weight) (if (w == null) null else LocalDate.now().toString()) else initial.weightUpdated
            vm.saveRecipient(
                initial.copy(
                    name = name.trim(), kind = kind, colorIndex = colorIndex, initials = initials.trim(), emoji = emoji.trim().ifBlank { null },
                    archived = archived, dateOfBirth = dob, weight = w, weightUpdated = weightUpdated,
                ),
            )
            nav.popBackStack()
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.action_save)) }

    if (initial.id.isNotEmpty()) {
        TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.recipient_delete)) }
    }
    Spacer(Modifier.height(24.dp))

    if (confirmDelete) {
        val admins by vm.administrations.collectAsStateWithLifecycle()
        val count = admins.count { !it.deleted && it.recipientId == initial.id }
        val withSchedules = vm.activeOrPausedSchedules(System.currentTimeMillis()) { it.recipientId == initial.id }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.recipient_delete_title, initial.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (count > 0) {
                        Text(pluralStringResource(R.plurals.recipient_delete_with_history, count, initial.name, count))
                        Text(stringResource(R.string.delete_archive_instead))
                    }
                    if (withSchedules.isNotEmpty()) {
                        Text(stringResource(R.string.recipient_delete_schedules))
                        withSchedules.forEach { sch ->
                            Text("• " + stringResource(R.string.schedules_row, vm.scheduleName(sch), scheduleStatusLabel(vm.effectiveStatus(sch, System.currentTimeMillis()))))
                        }
                    }
                    Text(stringResource(R.string.delete_cannot_undo))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteRecipient(initial.id)
                    nav.popBackStack()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showDob) {
        PickDateDialog(
            initial = dob?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now(),
            onPicked = { dob = it.toString() },
            onDismiss = { showDob = false },
        )
    }
}

/** Quick choices for the avatar emoji; any other emoji can be typed. */
private val EMOJI_CHOICES = listOf("🐶", "🐱", "🐰", "🐦", "🐠", "👶", "👧", "👦", "👩", "👨", "👵", "👴")

/** Keeps only the first character as people see it (an emoji can be several code units). */
private fun firstGrapheme(text: String): String {
    val t = text.trim()
    if (t.isEmpty()) return ""
    val it = BreakIterator.getCharacterInstance()
    it.setText(t)
    val end = it.next()
    return if (end == BreakIterator.DONE) t else t.substring(0, end)
}
