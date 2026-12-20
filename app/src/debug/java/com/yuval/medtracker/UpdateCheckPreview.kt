package com.yuval.medtracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/* Debug only: mock-ups for checking for updates from GitHub Releases. */

@Composable
private fun UNote(text: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("MOCK-UP NOTE: $text", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun UCaption(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

/** The banner at the top of Today. */
@Composable
private fun Banner(progress: Float?) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (progress == null) "Version 3.24 is available" else "Downloading 3.24…  ${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                )
                if (progress == null) IconButton({}) { Icon(Icons.Filled.Close, "Later", Modifier.size(20.dp)) }
                else TextButton({}) { Text("Cancel") }
            }
            if (progress == null) {
                Text("• Day-end review: Record all, next to Skip all", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 10.dp), horizontalArrangement = Arrangement.End) {
                    TextButton({}) { Text("What's new") }
                    Spacer(Modifier.width(6.dp))
                    Button({}) { Text("Update") }
                }
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(end = 10.dp, top = 6.dp))
            }
        }
    }
}

@Composable
private fun TodayStub() {
    Text("Today", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Morning", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Vitamin D · 1 drop", style = MaterialTheme.typography.bodyMedium)
            Text("Apoquel · 1 pill", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SystemDialog(title: String, body: String, ok: String) {
    Surface(color = Color(0xFF2B2930), shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
            Text(body, color = Color(0xFFCAC4D0))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({}) { Text("Cancel", color = Color(0xFFD0BCFF)) }
                TextButton({}) { Text(ok, color = Color(0xFFD0BCFF)) }
            }
        }
    }
}

@Composable
fun UpdateCheckPreview(step: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (step) {
            1 -> {
                UCaption("On opening the app, when a new version is out")
                Banner(null)
                TodayStub()
                UNote("checked when the app opens, at most every 6 hours. The line under the title is the first line of that version's What's new. × hides it until the next version comes out; Settings still offers it.")
                UCaption("After tapping Update")
                Banner(0.45f)
                UNote("the download (about 16 MB) carries on if you leave the app; Android shows its usual download notification.")
            }
            2 -> {
                UCaption("First time only: the app explains before Android asks")
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Allow updates", style = MaterialTheme.typography.headlineSmall)
                        Text("To install new versions, Android needs you to let MedTracker install apps. You'll only do this once.")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton({}) { Text("Not now") }; TextButton({}) { Text("Open settings") }
                        }
                    }
                }
                UNote("Open settings goes straight to MedTracker's \"Install unknown apps\" switch. Turn it on and go back; the update carries on.")
                UCaption("Then Android's own installer (every update)")
                SystemDialog("MedTracker", "Do you want to update this app?", "Update")
                UNote("this screen is Android's, not ours, so it looks a little different on each phone. After Update, MedTracker reopens on the new version with you still signed in.")
            }
            else -> {
                UCaption("Settings › About")
                listOf(
                    Triple("Version 3.23", "Up to date · checked 10:42", "Check for updates"),
                    Triple("Version 3.23", "Checking…", null),
                    Triple("Version 3.23", "Version 3.24 is available", "Update"),
                    Triple("Version 3.23", "Couldn't check. No internet?", "Try again"),
                ).forEachIndexed { n, (a, b, btn) ->
                    if (n > 0) HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(a, style = MaterialTheme.typography.bodyLarge)
                            Text(b, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (btn != null) {
                            if (btn == "Update") Button({}) { Text(btn) } else TextButton({}) { Text(btn) }
                        }
                    }
                }
                UNote("four states of the same line under About, shown together here. \"What's new\" in About keeps working as now.")
                UCaption("Where versions come from")
                UNote("after each build I publish a GitHub Release (tag v3.24) with the APK and that version's What's new. The app only reads it: no sign-in, no keys in the app.")
            }
        }
    }
}

/** The real banner and About line, against the real GitHub Releases, pretending 3.0 is installed. */
@Composable
fun UpdateLivePreview() {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.yuval.medtracker.update.Updater.versionOverride = "3.0"
        com.yuval.medtracker.update.Updater.check(context)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UCaption("Live: banner")
        com.yuval.medtracker.ui.UpdateBanner()
        UCaption("Live: Settings › About")
        com.yuval.medtracker.ui.UpdateLine()
    }
}
