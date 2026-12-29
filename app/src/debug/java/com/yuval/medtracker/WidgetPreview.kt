package com.yuval.medtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.theme.LocalIsDark
import com.yuval.medtracker.ui.theme.LocalStatusColors
import com.yuval.medtracker.ui.todayPalette

/* Debug only: mock-ups for the Home screen widget, drawn at about the size of 2 by 2 cells. */

private val wKaizy = Recipient("k", "Kaizy", RecipientKind.PET, 2, "", false, null, null, null, emoji = "🐶")
private val wOmri = Recipient("o", "Omri", RecipientKind.PERSON, 0, "", false, null, null, null, emoji = "👨")
private val wJuli = Recipient("j", "Juli", RecipientKind.PERSON, 1, "", false, null, null, null, emoji = "👩")
private val wOlivia = Recipient("v", "Olivia", RecipientKind.PERSON, 3, "", false, null, null, null, emoji = "👶")

private enum class WState { READY, CONFIRM, DONE, RULE }
private data class WDose(val name: String, val dose: String, val state: WState = WState.READY)
private data class WGroup(val who: Recipient, val part: String, val missed: Boolean, val doses: List<WDose>, val confirm: Boolean = false)

private val W = 172.dp
private val H = 196.dp

@Composable
private fun WNote(text: String) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("MOCK-UP NOTE: $text", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(8.dp))
    }
}

/** A stretch of Home screen behind the widgets. */
@Composable
private fun Wallpaper(content: @Composable () -> Unit) {
    val dark = LocalIsDark.current
    val colors = if (dark) listOf(Color(0xFF22313F), Color(0xFF3B2F4A)) else listOf(Color(0xFF9CC5D8), Color(0xFFC9B6DB))
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(colors), RoundedCornerShape(16.dp)).padding(8.dp)) { content() }
}

@Composable
private fun Pair2(a: Pair<String, @Composable () -> Unit>, b: Pair<String, @Composable () -> Unit>) {
    Wallpaper {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            listOf(a, b).forEach { (cap, w) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(W)) {
                    w()
                    Text(cap, fontSize = 12.sp, textAlign = TextAlign.Center, color = if (LocalIsDark.current) Color.White else Color.Black, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun Shell(width: Dp = W, height: Dp = H, content: @Composable () -> Unit) {
    Column(
        Modifier.size(width, height).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).padding(8.dp).clipToBounds(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun Avatars(list: List<Recipient>, selected: Recipient?) {
    val c = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        val on = selected == null
        Box(
            Modifier.height(30.dp).background(if (on) c.secondaryContainer else Color.Transparent, CircleShape).padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center,
        ) { Text("All", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) c.onSecondaryContainer else c.onSurfaceVariant) }
        list.forEach { r ->
            Box(Modifier.size(32.dp).border(2.dp, if (r == selected) c.primary else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) { RecipientAvatar(r, 26) }
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(28.dp).background(bg, CircleShape).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

@Composable
private fun GroupBlock(g: WGroup, showWho: Boolean) {
    val c = MaterialTheme.colorScheme
    val p = todayPalette()
    val s = LocalStatusColors.current
    Column(Modifier.fillMaxWidth().background(if (g.missed) p.missed else p.due, RoundedCornerShape(12.dp)).padding(start = 8.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(30.dp)) {
            if (showWho) { RecipientAvatar(g.who, 18); Spacer(Modifier.width(5.dp)) }
            Text(g.part, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            val open = g.doses.count { it.state != WState.DONE }
            if (open > 1) {
                if (g.confirm) Pill("Confirm $open?", c.primary, c.onPrimary)
                else Pill("Record $open", c.surface, c.primary)
            }
        }
        g.doses.forEach { d ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(40.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(d.name, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.onSurface)
                    Text(if (d.state == WState.DONE) "Recorded 08:12" else d.dose, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.onSurfaceVariant)
                }
                when (d.state) {
                    WState.READY -> Box(Modifier.size(32.dp).background(c.primary, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, null, tint = c.onPrimary, modifier = Modifier.size(18.dp)) }
                    WState.CONFIRM -> Pill("Confirm?", c.primary, c.onPrimary)
                    WState.DONE -> Pill("Undo", c.surface, c.primary)
                    WState.RULE -> Pill("Check rule", s.amberContainer, s.onAmberContainer)
                }
            }
        }
    }
}

@Composable
private fun RecordAllBar(n: Int, overdue: Boolean, modifier: Modifier = Modifier.fillMaxWidth()) {
    val c = MaterialTheme.colorScheme
    val s = LocalStatusColors.current
    Pill("Record all $n", if (overdue) s.amber else c.primary, if (overdue) c.surface else c.onPrimary, modifier)
}

@Composable
private fun DueWidget(groups: List<WGroup>, avatars: List<Recipient> = emptyList(), selected: Recipient? = null, width: Dp = W, height: Dp = H) = Shell(width, height) {
    if (avatars.isNotEmpty()) Avatars(avatars, selected)
    Column(Modifier.fillMaxSize().clipToBounds(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (groups.size > 1) RecordAllBar(groups.sumOf { it.doses.size }, groups.any { it.missed })
        groups.forEach { GroupBlock(it, avatars.isNotEmpty() && selected == null) }
    }
}

@Composable
private fun EmptyWidget(r: Recipient) = Shell {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        RecipientAvatar(r, 40)
        Text("Nothing due", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurface)
        Text("Next: Evening, 20:00", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val kMorning = WGroup(wKaizy, "Morning", false, listOf(WDose("Apoquel", "1 pill"), WDose("Kepra", "1 pill"), WDose("Denamarin", "1 pill")))
private val oMorning = WGroup(wOmri, "Once a day", false, listOf(WDose("Mounjaro", "5 ml · #2 right")))
private val jMissed = WGroup(wJuli, "Morning · missed", true, listOf(WDose("Vitamin D", "1 drop")))
private val all3 = listOf(wOmri, wJuli, wKaizy)

@Composable
internal fun WidgetPreview(page: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (page) {
            1 -> {
                WNote("Widgets at about real 2 by 2 size. The list scrolls inside the widget.")
                Pair2(
                    "One recipient ticked" to { DueWidget(listOf(kMorning)) },
                    "Several ticked: All" to { DueWidget(listOf(jMissed, kMorning, oMorning), all3) },
                )
                Pair2(
                    "Kaizy tapped" to { DueWidget(listOf(kMorning), all3, wKaizy) },
                    "Omri tapped" to { DueWidget(listOf(oMorning), all3, wOmri) },
                )
                WNote("\"Record 3\" records the group; it shows only for groups of 2 or more. \"Record all\" shows only with 2 or more groups, and is amber when a missed dose is included.")
            }
            2 -> {
                WNote("Recording: tap, then tap again to confirm. Confirm goes back by itself after a few seconds.")
                Pair2(
                    "1. First tap on a dose" to { DueWidget(listOf(kMorning.copy(doses = listOf(WDose("Apoquel", "1 pill", WState.CONFIRM), WDose("Kepra", "1 pill"), WDose("Denamarin", "1 pill"))))) },
                    "2. Second tap: recorded" to { DueWidget(listOf(kMorning.copy(doses = listOf(WDose("Apoquel", "1 pill", WState.DONE), WDose("Kepra", "1 pill"), WDose("Denamarin", "1 pill"))))) },
                )
                Pair2(
                    "First tap on a group" to { DueWidget(listOf(kMorning.copy(confirm = true))) },
                    "A set rule would be broken" to { DueWidget(listOf(WGroup(wKaizy, "Midday", false, listOf(WDose("Kepra", "1 pill", WState.RULE))))) },
                )
                WNote("\"Check rule\" opens MedTracker, which shows the rule and asks \"Record anyway?\".")
            }
            3 -> {
                Text("Widget recipients", style = MaterialTheme.typography.headlineSmall)
                Text("Whose due doses should this widget show?", style = MaterialTheme.typography.bodyMedium)
                listOf(wOmri to true, wJuli to true, wKaizy to true, wOlivia to false).forEach { (r, on) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(on, {})
                        RecipientAvatar(r, 32)
                        Text(r.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                Button({}, Modifier.fillMaxWidth()) { Text("Add widget") }
                WNote("Opens when you place the widget. Later: long-press the widget, then its settings button.")
                Pair2(
                    "Nothing due" to { EmptyWidget(wKaizy) },
                    "Kaizy only, 2 groups" to { DueWidget(listOf(WGroup(wKaizy, "Morning · missed", true, listOf(WDose("Apoquel", "1 pill"))), WGroup(wKaizy, "Midday", false, listOf(WDose("Kepra", "1 pill"))))) },
                )
            }
            else -> {
                WNote("Stretched to 4 by 2: the same widget with more room.")
                Wallpaper { DueWidget(listOf(jMissed, kMorning, oMorning), all3, width = 356.dp) }
                WNote("Stretched to 4 by 3.")
                Wallpaper { DueWidget(listOf(jMissed, kMorning, oMorning), all3, width = 356.dp, height = 300.dp) }
            }
        }
    }
}
