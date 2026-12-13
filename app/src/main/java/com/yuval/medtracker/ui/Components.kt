package com.yuval.medtracker.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.ui.theme.LocalStatusColors
import com.yuval.medtracker.ui.theme.RecipientColors
import kotlinx.coroutines.delay

/** Shared across screens so a snackbar (e.g. delete + Undo) survives navigation. */
class AppMessages(
    val snackbar: SnackbarHostState,
    val show: (message: String) -> Unit,
    val showUndo: (message: String, onUndo: () -> Unit) -> Unit,
)

val LocalAppMessages = compositionLocalOf<AppMessages> { error("AppMessages not provided") }
val LocalAppViewModel = compositionLocalOf<AppViewModel> { error("AppViewModel not provided") }

object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val MEDICATIONS = "medications"
    const val HOUSEHOLD = "household"
    const val RECORD = "record?recipientId={recipientId}&medicationId={medicationId}&slotKey={slotKey}&at={at}"
    const val SCHEDULES = "schedules"
    const val SCHEDULE = "schedule/{id}"
    const val SCHEDULE_EDIT = "scheduleEdit?id={id}&recipientId={recipientId}&medicationId={medicationId}&amount={amount}&unit={unit}"
    const val DAY_PARTS = "dayparts"
    const val NOTIFICATIONS = "notifications"
    const val ENTRY = "entry/{id}"
    const val MEDICATION = "medication/{id}"
    const val RECIPIENT = "recipient/{id}"

    fun record(recipientId: String? = null, medicationId: String? = null, slotKey: String? = null, at: Long? = null) =
        "record?recipientId=${recipientId ?: ""}&medicationId=${medicationId ?: ""}&slotKey=${slotKey ?: ""}&at=${at ?: ""}"
    fun schedule(id: String) = "schedule/$id"
    fun scheduleEdit(id: String? = null, recipientId: String? = null, medicationId: String? = null, amount: String? = null, unit: String? = null) =
        "scheduleEdit?id=${id ?: ""}&recipientId=${recipientId ?: ""}&medicationId=${medicationId ?: ""}" +
            "&amount=${android.net.Uri.encode(amount ?: "")}&unit=${android.net.Uri.encode(unit ?: "")}"
    fun entry(id: String) = "entry/$id"
    fun medication(id: String?) = "medication/${id ?: NEW}"
    fun recipient(id: String?) = "recipient/${id ?: NEW}"
    const val NEW = "new"
}

private data class Tab(val route: String, @StringRes val label: Int, val icon: @Composable () -> Unit)

/**
 * One Scaffold per screen: top bar, optional bottom navigation (on the four main tabs),
 * the offline banner and the shared snackbar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(
    title: String,
    nav: NavController,
    currentTab: String? = null,
    showBack: Boolean = currentTab == null,
    actions: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val tabs = listOf(
        Tab(Routes.HOME, R.string.nav_home) { Icon(Icons.Filled.Home, null) },
        Tab(Routes.SCHEDULES, R.string.nav_schedules) { Icon(Icons.Filled.DateRange, null) },
        Tab(Routes.HISTORY, R.string.nav_history) { Icon(Icons.AutoMirrored.Filled.List, null) },
        Tab(Routes.MEDICATIONS, R.string.nav_medications) { Icon(painterResource(R.drawable.ic_pill), null) },
        Tab(Routes.HOUSEHOLD, R.string.nav_household) { Icon(Icons.Filled.Settings, null) },
    )
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        if (showBack) {
                            IconButton(onClick = { nav.popBackStack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                            }
                        }
                    },
                    actions = { actions() },
                )
                OfflineBanner()
                SyncErrorBanner()
            }
        },
        bottomBar = {
            if (currentTab != null) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.route == currentTab,
                            onClick = {
                                if (tab.route != currentTab) {
                                    nav.navigate(tab.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = tab.icon,
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
        floatingActionButton = floatingActionButton,
        snackbarHost = { SnackbarHost(LocalAppMessages.current.snackbar) },
        content = content,
    )
}

@Composable
fun OfflineBanner() {
    val vm = LocalAppViewModel.current
    val online by vm.online.collectAsStateWithLifecycle()
    val lastSynced by vm.lastSynced.collectAsStateWithLifecycle()
    if (!online) {
        val ctx = LocalContext.current
        val text = lastSynced?.let { stringResource(R.string.offline_banner, ctx.fmtTime(it)) }
            ?: stringResource(R.string.offline_banner_never)
        Surface(color = LocalStatusColors.current.clearContainer, modifier = Modifier.fillMaxWidth()) {
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
    }
}

/** Shows Firebase's exact error when a read or write is refused, so problems are never silent. */
@Composable
fun SyncErrorBanner() {
    val vm = LocalAppViewModel.current
    val errors by vm.syncErrors.collectAsStateWithLifecycle()
    if (errors.isNotEmpty()) {
        val c = LocalStatusColors.current
        Surface(color = c.amberContainer, contentColor = c.onAmberContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                errors.forEach { (what, text) ->
                    Text(stringResource(R.string.sync_problem, what, text), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** A clock that ticks every 30 seconds, so relative times and statuses stay current. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        // Ticks just after each minute starts, so clocks shown in HH:mm change on time.
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
fun RecipientAvatar(recipient: Recipient, size: Int = 40) {
    val color = RecipientColors[recipient.colorIndex.mod(RecipientColors.size)]
    val onColor = if (color.luminance() > 0.45f) Color(0xDE000000) else Color.White
    Box(
        modifier = Modifier.size(size.dp).background(color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val initials = recipient.initials.ifBlank { recipient.name.take(1).uppercase() }
        val emoji = recipient.emoji
        if (!emoji.isNullOrBlank()) {
            // The emoji replaces only the initials in the circle; screens show the name beside it.
            Text(emoji, fontSize = (size * 0.5).sp)
        } else if (initials.isNotBlank()) {
            Text(initials, color = onColor, fontWeight = FontWeight.Bold, fontSize = (size * 0.38).sp)
        } else {
            KindIcon(recipient.kind, tint = onColor)
        }
    }
}

@Composable
fun KindIcon(kind: RecipientKind, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) {
    when (kind) {
        RecipientKind.PET -> Icon(painterResource(R.drawable.ic_pet), stringResource(R.string.kind_pet), tint = tint, modifier = modifier)
        RecipientKind.PERSON -> Icon(Icons.Filled.Person, stringResource(R.string.kind_person), tint = tint, modifier = modifier)
    }
}

/** Grey line for "no set rules would be violated", amber for "would violate a set rule". */
@Composable
fun StatusLine(text: String, violated: Boolean, modifier: Modifier = Modifier) {
    val c = LocalStatusColors.current
    Text(
        text,
        color = if (violated) c.amber else c.clear,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (violated) FontWeight.Medium else FontWeight.Normal,
        modifier = modifier,
    )
}

@Composable
fun AmberBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalStatusColors.current
    Surface(color = c.amberContainer, contentColor = c.onAmberContainer, shape = RoundedCornerShape(12.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun GreyBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalStatusColors.current
    Surface(color = c.clearContainer, shape = RoundedCornerShape(12.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
fun Badge(text: String, amber: Boolean = false) {
    val c = LocalStatusColors.current
    Surface(
        color = if (amber) c.amberContainer else c.clearContainer,
        contentColor = if (amber) c.onAmberContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** A schedule note shown next to a dose: "#2 right", "with food". */
@Composable
fun NoteTag(text: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = c.onSecondaryContainer,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier
            .background(c.secondaryContainer, androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
fun LabeledValue(label: String, value: String, leading: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
        Row(Modifier.weight(0.6f), verticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
