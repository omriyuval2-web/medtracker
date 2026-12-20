package com.yuval.medtracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.R

/** What changed in each version, newest first (add the new version at the top with every release). */
val WHATS_NEW = listOf(
    "3.23" to R.string.whatsnew_3_23,
    "3.22" to R.string.whatsnew_3_22,
    "3.21" to R.string.whatsnew_3_21,
    "3.20" to R.string.whatsnew_3_20,
    "3.19" to R.string.whatsnew_3_19,
    "3.18" to R.string.whatsnew_3_18,
    "3.17" to R.string.whatsnew_3_17,
    "3.16" to R.string.whatsnew_3_16,
    "3.15.1" to R.string.whatsnew_3_15,
    "3.14" to R.string.whatsnew_3_14,
    "3.13" to R.string.whatsnew_3_13,
    "3.12" to R.string.whatsnew_3_12,
    "3.11" to R.string.whatsnew_3_11,
    "3.10" to R.string.whatsnew_3_10,
    "3.9" to R.string.whatsnew_3_9,
    "3.8" to R.string.whatsnew_3_8,
    "3.7" to R.string.whatsnew_3_7,
    "3.6" to R.string.whatsnew_3_6,
    "3.5" to R.string.whatsnew_3_5,
    "3.4" to R.string.whatsnew_3_4,
    "3.3" to R.string.whatsnew_3_3,
    "3.2" to R.string.whatsnew_3_2,
    "3.1" to R.string.whatsnew_3_1,
    "3.0" to R.string.whatsnew_3_0,
    "2.0" to R.string.whatsnew_2_0,
    "1.4" to R.string.whatsnew_1_4,
    "1.3" to R.string.whatsnew_1_3,
    "1.2" to R.string.whatsnew_1_2,
    "1.1" to R.string.whatsnew_1_1,
    "1.0" to R.string.whatsnew_1_0,
)

/** The app's version and a folded "What's new" list, for About. */
@Composable
fun VersionAndWhatsNew() {
    val context = LocalContext.current
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.about_version, version), fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.about_whats_new), color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Icon(
                if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                stringResource(if (open) R.string.action_fold else R.string.action_unfold),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (open) {
            WHATS_NEW.forEach { (v, res) ->
                Text(v, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                Text(stringResource(res), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
