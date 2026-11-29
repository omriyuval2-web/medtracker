package com.yuval.medtracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Member
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// Material date pickers work in UTC midnight milliseconds.
private fun LocalDate.toPickerMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.fromPickerMillis(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDateDialog(
    initial: LocalDate,
    onPicked: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    maxDate: LocalDate? = LocalDate.now(),
    minDate: LocalDate? = null,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toPickerMillis(),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val d = utcTimeMillis.fromPickerMillis()
                return (maxDate == null || !d.isAfter(maxDate)) && (minDate == null || !d.isBefore(minDate))
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPicked(it.fromPickerMillis()) }
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) { DatePicker(state = state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDateRangeDialog(onPicked: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val start = state.selectedStartDateMillis!!.fromPickerMillis()
                    val end = state.selectedEndDateMillis?.fromPickerMillis() ?: start
                    onPicked(start, end)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) { DateRangePicker(state = state, modifier = Modifier.heightIn(max = 520.dp)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickTimeDialog(hour: Int, minute: Int, onPicked: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onPicked(state.hour, state.minute)
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        text = { TimePicker(state = state) },
    )
}

/** A read-only dropdown field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(
    label: String,
    selectedText: String,
    options: List<T>,
    optionText: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(optionText(option)) }, onClick = {
                    onSelect(option)
                    expanded = false
                })
            }
        }
    }
}

/** An editable text field with suggestions, e.g. a unit ("ml") that can also be custom text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestField(
    label: String,
    value: String,
    suggestions: List<String>,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            suggestions.forEach { s ->
                DropdownMenuItem(text = { Text(s) }, onClick = {
                    onValueChange(s)
                    expanded = false
                })
            }
        }
    }
}

/**
 * "Given by": a member (defaults to me) or a non-member caregiver with a typed name.
 * [selectedUid] null means "Other caregiver".
 */
@Composable
fun GivenByField(
    members: List<Member>,
    myUid: String,
    myFallbackName: String,
    selectedUid: String?,
    otherName: String,
    onSelect: (String?) -> Unit,
    onOtherName: (String) -> Unit,
) {
    val options: List<String?> = members.forGivenBy(myUid).map { it.uid }.let { if (myUid in it) it else listOf(myUid) + it } + listOf(null)
    val meLabel = stringResource(R.string.record_given_by_me, members.firstOrNull { it.uid == myUid }?.name ?: myFallbackName)
    val otherLabel = stringResource(R.string.record_given_by_other)
    fun label(uid: String?): String = when (uid) {
        null -> otherLabel
        myUid -> meLabel
        else -> members.firstOrNull { it.uid == uid }?.let { it.name.ifBlank { it.email } } ?: uid
    }
    Column {
        DropdownField(
            label = stringResource(R.string.record_given_by),
            selectedText = label(selectedUid),
            options = options,
            optionText = { label(it) },
            onSelect = onSelect,
            modifier = Modifier.fillMaxWidth(),
        )
        if (selectedUid == null) {
            OutlinedTextField(
                value = otherName,
                onValueChange = onOtherName,
                label = { Text(stringResource(R.string.record_other_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

/** A dialog with checkboxes; an empty selection means "all". */
@Composable
fun <K> MultiSelectDialog(
    title: String,
    options: List<Pair<K, String>>,
    selected: Set<K>,
    onDone: (Set<K>) -> Unit,
    onDismiss: () -> Unit,
) {
    var current by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                item {
                    Row(Modifier.fillMaxWidth().clickable { current = emptySet() }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = current.isEmpty(), onCheckedChange = { current = emptySet() })
                        Text(stringResource(R.string.filter_select_all))
                    }
                }
                items(options) { (key, text) ->
                    val checked = key in current
                    Row(
                        Modifier.fillMaxWidth().clickable { current = if (checked) current - key else current + key },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { current = if (checked) current - key else current + key })
                        Text(text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(current); onDismiss() }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
