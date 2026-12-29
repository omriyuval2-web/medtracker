package com.yuval.medtracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.yuval.medtracker.R
import com.yuval.medtracker.ui.theme.ThemeMode
import com.yuval.medtracker.ui.theme.ThemePrefs
import kotlinx.coroutines.launch

/** Light, dark or the phone's setting: saved on this phone only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSetting() {
    val context = LocalContext.current.applicationContext
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val mode by ThemePrefs.state(context)
    val options = listOf(
        ThemeMode.SYSTEM to R.string.appearance_system,
        ThemeMode.LIGHT to R.string.appearance_light,
        ThemeMode.DARK to R.string.appearance_dark,
    )
    Column {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (m, label) ->
                SegmentedButton(
                    selected = mode == m,
                    onClick = {
                        ThemePrefs.set(context, m)
                        scope.launch { com.yuval.medtracker.widget.WidgetCenter.redraw(context) }
                    },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(stringResource(label)) }
            }
        }
        Text(stringResource(R.string.appearance_hint), style = MaterialTheme.typography.bodySmall)
    }
}
