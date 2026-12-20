package com.yuval.medtracker.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuval.medtracker.R
import com.yuval.medtracker.update.Updater

/**
 * Returns a function that starts updating to a release: first, once, the "Allow updates" dialog and
 * MedTracker's "Install unknown apps" switch; then the download and Android's installer.
 */
@Composable
fun rememberUpdateStarter(): (Updater.Release) -> Unit {
    val context = LocalContext.current
    var asking by remember { mutableStateOf<Updater.Release?>(null) }
    var waiting by remember { mutableStateOf<Updater.Release?>(null) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val r = waiting
        waiting = null
        if (r != null && Updater.canInstall(context)) Updater.download(context, r)
    }
    asking?.let { r ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(R.string.update_allow_title)) },
            text = { Text(stringResource(R.string.update_allow_body)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    waiting = r
                    settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
                }) { Text(stringResource(R.string.update_open_settings)) }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(stringResource(R.string.update_not_now)) } },
        )
    }
    return { r -> if (Updater.canInstall(context)) Updater.download(context, r) else asking = r }
}

@Composable
private fun ReleaseNotesDialog(r: Updater.Release, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_notes_title, r.version)) },
        text = { Text(r.notes.ifBlank { stringResource(R.string.update_no_notes) }, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

/** The banner at the top of Today when a newer version is out, and while it downloads. */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    val dismissed by Updater.dismissed.collectAsStateWithLifecycle()
    val start = rememberUpdateStarter()
    var notesFor by remember { mutableStateOf<Updater.Release?>(null) }
    notesFor?.let { ReleaseNotesDialog(it) { notesFor = null } }
    val s = state
    if (s is Updater.State.Available && s.release.version == dismissed) return
    if (s !is Updater.State.Available && s !is Updater.State.Downloading) return
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 10.dp)) {
            when (s) {
                is Updater.State.Available -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.update_available, s.release.version),
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { Updater.dismiss(context, s.release.version) }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.update_later), Modifier.size(20.dp))
                        }
                    }
                    s.release.notes.lineSequence().firstOrNull { it.isNotBlank() }?.let {
                        Text(it.trim(), style = MaterialTheme.typography.bodySmall, maxLines = 2, modifier = Modifier.padding(end = 10.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 10.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { notesFor = s.release }) { Text(stringResource(R.string.about_whats_new)) }
                        Spacer(Modifier.width(6.dp))
                        Button(onClick = { start(s.release) }) { Text(stringResource(R.string.update_action)) }
                    }
                }
                is Updater.State.Downloading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.update_downloading, s.release.version, (s.progress * 100).toInt()),
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { Updater.cancel(context) }) { Text(stringResource(R.string.action_cancel)) }
                    }
                    LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(end = 10.dp, top = 6.dp))
                }
                else -> {}
            }
        }
    }
}

/** Settings › About: the installed version, whether it's up to date, and Check for updates / Update. */
@Composable
fun UpdateLine() {
    val context = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    val start = rememberUpdateStarter()
    val version = remember { Updater.installedVersion(context) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.about_version, version), fontWeight = FontWeight.Medium)
            val line = when (val s = state) {
                is Updater.State.Checking -> stringResource(R.string.update_checking)
                is Updater.State.UpToDate -> stringResource(R.string.update_up_to_date, fmtClock(s.at))
                is Updater.State.Available -> stringResource(R.string.update_available, s.release.version)
                is Updater.State.Downloading -> stringResource(R.string.update_downloading, s.release.version, (s.progress * 100).toInt())
                is Updater.State.Failed -> stringResource(R.string.update_failed)
                Updater.State.Idle -> null
            }
            if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (val s = state) {
            is Updater.State.Available -> Button(onClick = { start(s.release) }) { Text(stringResource(R.string.update_action)) }
            is Updater.State.Failed -> TextButton(onClick = { Updater.check(context) }) { Text(stringResource(R.string.update_try_again)) }
            is Updater.State.Idle, is Updater.State.UpToDate -> TextButton(onClick = { Updater.check(context) }) { Text(stringResource(R.string.update_check)) }
            else -> {}
        }
    }
}
