package com.yuval.medtracker.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.yuval.medtracker.MainActivity
import com.yuval.medtracker.R
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.WidgetGroup
import com.yuval.medtracker.data.WidgetPlanner
import com.yuval.medtracker.data.WidgetRecipient
import com.yuval.medtracker.data.WidgetRow
import com.yuval.medtracker.data.WidgetSnapshot
import com.yuval.medtracker.notify.NotificationCenter
import com.yuval.medtracker.ui.TodayPalette
import com.yuval.medtracker.ui.fmtClock
import com.yuval.medtracker.ui.partName
import com.yuval.medtracker.ui.theme.DarkColors
import com.yuval.medtracker.ui.theme.DarkStatus
import com.yuval.medtracker.ui.theme.LightColors
import com.yuval.medtracker.ui.theme.LightStatus
import com.yuval.medtracker.ui.theme.RecipientColors
import com.yuval.medtracker.ui.theme.StatusColors
import com.yuval.medtracker.ui.theme.ThemeMode
import com.yuval.medtracker.ui.todayPalette
import java.time.ZoneId
import java.time.format.TextStyle as DayStyle
import java.util.Locale

/** The Home screen widget: its recipients' due and missed doses, each with a Record button. */
class DueWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition
    /** The avatars need the real width. */
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { DueContent() }
}

/** In the phone's widget list: 2 by 2, asks for recipients when placed. Also asks for fresh data now and then. */
open class DueWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DueWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetWork.refresh(context.applicationContext)
    }
}

// The same widget as added from Settings, one per starting size.
class PinSmallReceiver : DueWidgetReceiver()
class PinWideReceiver : DueWidgetReceiver()
class PinLargeReceiver : DueWidgetReceiver()

// ---- Colours: the app's own, following its Appearance setting ----

private class WidgetColors(private val mode: ThemeMode) {
    private val lightPalette = todayPalette(LightColors, false, LightStatus)
    private val darkPalette = todayPalette(DarkColors, true, DarkStatus)

    private fun of(light: Color, dark: Color): ColorProvider = when (mode) {
        ThemeMode.LIGHT -> ColorProvider(light, light)
        ThemeMode.DARK -> ColorProvider(dark, dark)
        ThemeMode.SYSTEM -> ColorProvider(light, dark)
    }

    fun c(pick: ColorScheme.() -> Color) = of(LightColors.pick(), DarkColors.pick())
    fun s(pick: StatusColors.() -> Color) = of(LightStatus.pick(), DarkStatus.pick())
    fun p(pick: TodayPalette.() -> Color) = of(lightPalette.pick(), darkPalette.pick())
}

// ---- Content ----

@Composable
private fun DueContent() {
    val context = LocalContext.current
    val state = currentState<androidx.datastore.preferences.core.Preferences>()
    val colors = WidgetColors(runCatching { ThemeMode.valueOf(state[WidgetKeys.THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM))
    val snapshot = widgetSnapshot(state[WidgetKeys.SNAPSHOT])
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(colors.c { surface }).cornerRadius(22.dp).padding(8.dp)
            .clickable(actionStartActivity(openApp(context, null))),
    ) {
        if (snapshot == null) {
            Centered(colors, context.getString(R.string.widget_loading), null)
            return@Column
        }
        if (!snapshot.signedIn) {
            Centered(colors, context.getString(R.string.widget_signed_out), null)
            return@Column
        }
        val ticked = state[WidgetKeys.RECIPIENTS]
        val mine = snapshot.recipients.filter { ticked == null || it.id in ticked }
        val selected = mine.firstOrNull { it.id == state[WidgetKeys.SELECTED] }.takeIf { mine.size > 1 }
        if (mine.size > 1) Avatars(colors, mine, selected)
        val shown = selected?.let { listOf(it) } ?: mine
        val groups = WidgetPlanner.groups(snapshot, shown.map { it.id }.toSet(), recentIds(state[WidgetKeys.RECENT]))
        if (state[WidgetKeys.FAILED_AT] != null) {
            Text(
                context.getString(R.string.widget_failed),
                GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                TextStyle(colors.s { amber }, 12.sp, FontWeight.Medium),
            )
        }
        if (groups.isEmpty()) {
            Nothing(colors, snapshot, shown)
        } else {
            val ui = Buttons(colors, state[WidgetKeys.CONFIRM], state[WidgetKeys.BUSY])
            val openGroups = groups.filter { it.open.isNotEmpty() }
            LazyColumn(GlanceModifier.fillMaxSize()) {
                // Left out when a dose would violate a set rule: that dose says "Check rule" instead.
                if (openGroups.size > 1 && openGroups.none { it.recipientId in snapshot.ruleRecipients }) item {
                    Column(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) { RecordAll(ui, openGroups) }
                }
                items(groups, { it.id.hashCode().toLong() }) { g ->
                    Column(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
                        Group(ui, snapshot, g, snapshot.recipients.first { it.id == g.recipientId }.takeIf { mine.size > 1 && selected == null })
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(colors: WidgetColors, title: String, line: String?, who: WidgetRecipient? = null) {
    Column(GlanceModifier.fillMaxSize(), Alignment.CenterVertically, Alignment.CenterHorizontally) {
        if (who != null) {
            Avatar(who, 40)
            Spacer(GlanceModifier.height(8.dp))
        }
        Text(title, style = TextStyle(colors.c { onSurface }, 15.sp, FontWeight.Medium, textAlign = androidx.glance.text.TextAlign.Center))
        if (line != null) {
            Text(line, style = TextStyle(colors.c { onSurfaceVariant }, 12.sp, textAlign = androidx.glance.text.TextAlign.Center))
        }
    }
}

@Composable
private fun Nothing(colors: WidgetColors, snapshot: WidgetSnapshot, shown: List<WidgetRecipient>) {
    val context = LocalContext.current
    if (shown.isEmpty()) {
        Centered(colors, context.getString(R.string.widget_no_recipients), null)
        return
    }
    val next = shown.mapNotNull { snapshot.next[it.id] }.minByOrNull { it.at }
    val line = next?.let {
        val zone = ZoneId.systemDefault()
        val days = java.time.temporal.ChronoUnit.DAYS.between(
            ScheduleEngine.localDate(System.currentTimeMillis(), zone), ScheduleEngine.localDate(it.at, zone),
        )
        val part = context.partName(it.part)
        when (days) {
            0L -> context.getString(R.string.widget_next_today, part, fmtClock(it.at))
            1L -> context.getString(R.string.widget_next_tomorrow, part)
            else -> context.getString(
                R.string.widget_next_day, part,
                ScheduleEngine.localDate(it.at, zone).dayOfWeek.getDisplayName(DayStyle.SHORT, Locale.getDefault()),
            )
        }
    }
    Centered(colors, context.getString(R.string.widget_nothing_due), line, shown.singleOrNull())
}

@Composable
private fun Avatars(colors: WidgetColors, list: List<WidgetRecipient>, selected: WidgetRecipient?) {
    val context = LocalContext.current
    fun select(id: String) = actionRunCallback<SelectAction>(actionParametersOf(SelectAction.WHO to id))
    // They shrink a little to stay on one line at 2 by 2; past that they go on to another line.
    val room = LocalSize.current.width.value.toInt() - 16 - 36
    val slot = (room / list.size).coerceIn(24, 36)
    val perLine = (room / slot).coerceIn(1, 9)
    Column(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
        list.chunked(perLine).take(3).forEachIndexed { line, part ->
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (line > 0) Spacer(GlanceModifier.width(36.dp))
                else Box(
                    GlanceModifier.height(32.dp).width(36.dp).clickable(select("")).let {
                        if (selected == null) it.background(ImageProvider(R.drawable.widget_pill), colorFilter = ColorFilter.tint(colors.c { secondaryContainer })) else it
                    },
                    Alignment.Center,
                ) {
                    Text(
                        context.getString(R.string.widget_all),
                        style = TextStyle(if (selected == null) colors.c { onSecondaryContainer } else colors.c { onSurfaceVariant }, 12.sp, FontWeight.Medium),
                    )
                }
                part.forEach { r ->
                    val size = minOf(26, slot - 4)
                    Box(GlanceModifier.height(36.dp).width(slot.dp).clickable(select(r.id)), Alignment.Center) {
                        if (r.id == selected?.id) {
                            Image(
                                ImageProvider(R.drawable.widget_pill), null, GlanceModifier.size(minOf(size + 6, slot).dp),
                                colorFilter = ColorFilter.tint(colors.c { primary }),
                            )
                        }
                        Avatar(r, size)
                    }
                }
            }
        }
    }
}

@Composable
private fun Avatar(r: WidgetRecipient, dp: Int) {
    Image(ImageProvider(avatarBitmap(LocalContext.current, r, dp)), r.name, GlanceModifier.size(dp.dp))
}

private fun avatarBitmap(context: Context, r: WidgetRecipient, dp: Int): Bitmap {
    val px = (dp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    val color = RecipientColors[r.colorIndex.mod(RecipientColors.size)]
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
    canvas.drawCircle(px / 2f, px / 2f, px / 2f, paint)
    paint.textAlign = Paint.Align.CENTER
    paint.color = if (color.luminance() > 0.45f) 0xDE000000.toInt() else android.graphics.Color.WHITE
    paint.textSize = px * if (r.emoji.isNotBlank()) 0.55f else 0.4f
    if (r.emoji.isBlank()) paint.typeface = Typeface.DEFAULT_BOLD
    val m = paint.fontMetrics
    canvas.drawText(r.emoji.ifBlank { r.initials }, px / 2f, px / 2f - (m.ascent + m.descent) / 2, paint)
    return bitmap
}

/** Which button is waiting for its second tap, and which is saving. */
private class Buttons(val colors: WidgetColors, val confirm: String?, val busy: String?)

private fun recordTap(target: String, rows: List<WidgetRow>): Action = actionRunCallback<RecordTapAction>(
    actionParametersOf(RecordTapAction.TARGET to target, RecordTapAction.KEYS to rows.joinToString("\n") { it.key }),
)

@Composable
private fun Pill(text: String, bg: ColorProvider, fg: ColorProvider, onClick: Action?, modifier: GlanceModifier = GlanceModifier) {
    Box(
        modifier.height(30.dp).background(ImageProvider(R.drawable.widget_pill), colorFilter = ColorFilter.tint(bg)).padding(horizontal = 10.dp)
            .let { if (onClick != null) it.clickable(onClick) else it },
        Alignment.Center,
    ) { Text(text, style = TextStyle(fg, 12.sp, FontWeight.Medium), maxLines = 1) }
}

@Composable
private fun CheckRule(ui: Buttons, open: Intent, modifier: GlanceModifier = GlanceModifier) = Pill(
    LocalContext.current.getString(R.string.widget_check_rule),
    ui.colors.s { amberContainer }, ui.colors.s { onAmberContainer }, actionStartActivity(open), modifier,
)

@Composable
private fun RecordAll(ui: Buttons, groups: List<WidgetGroup>) {
    val context = LocalContext.current
    val rows = groups.flatMap { it.open }
    val amber = groups.any { it.missed }
    val target = "all"
    val wide = GlanceModifier.fillMaxWidth()
    val text = when (target) {
        ui.busy -> context.getString(R.string.widget_saving)
        ui.confirm -> context.getString(R.string.widget_confirm_n, rows.size)
        else -> context.getString(R.string.widget_record_all, rows.size)
    }
    Pill(
        text,
        if (amber) ui.colors.s { this.amber } else ui.colors.c { primary },
        if (amber) ui.colors.c { surface } else ui.colors.c { onPrimary },
        if (ui.busy == null) recordTap(target, rows) else null, wide,
    )
}

@Composable
private fun Group(ui: Buttons, snapshot: WidgetSnapshot, g: WidgetGroup, who: WidgetRecipient?) {
    val context = LocalContext.current
    val c = ui.colors
    Column(
        GlanceModifier.fillMaxWidth().background(if (g.missed) c.p { missed } else c.p { due }).cornerRadius(12.dp)
            .padding(start = 8.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Row(GlanceModifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
            if (who != null) {
                Avatar(who, 18)
                Spacer(GlanceModifier.width(5.dp))
            }
            val part = context.partName(g.part)
            Text(
                if (g.missed) context.getString(R.string.widget_missed, part) else part,
                GlanceModifier.defaultWeight(), TextStyle(c.c { onSurface }, 12.sp, FontWeight.Medium), maxLines = 1,
            )
            val open = g.open
            if (open.size > 1) {
                val target = "g:${g.id}"
                when {
                    g.id in snapshot.ruleGroups -> CheckRule(ui, openApp(context, g.recipientId))
                    ui.busy == target -> Pill(context.getString(R.string.widget_saving), c.c { surface }, c.c { onSurfaceVariant }, null)
                    ui.confirm == target ->
                        Pill(context.getString(R.string.widget_confirm_n, open.size), c.c { primary }, c.c { onPrimary }, recordTap(target, open))
                    else -> Pill(context.getString(R.string.widget_record_n, open.size), c.c { surface }, c.c { primary }, recordTap(target, open))
                }
            }
        }
        // A column holds ten things at most.
        g.rows.chunked(10).forEach { part -> Column(GlanceModifier.fillMaxWidth()) { part.forEach { Dose(ui, it) } } }
    }
}

@Composable
private fun Dose(ui: Buttons, r: WidgetRow) {
    val context = LocalContext.current
    val c = ui.colors
    Row(GlanceModifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight().clickable(actionStartActivity(openApp(context, r.recipientId)))) {
            Text(r.name, style = TextStyle(c.c { onSurface }, 13.sp), maxLines = 1)
            Text(
                if (r.open) r.dose else context.getString(R.string.widget_recorded_at, fmtClock(r.recordedAt ?: 0)),
                style = TextStyle(c.c { onSurfaceVariant }, 12.sp), maxLines = 1,
            )
        }
        Spacer(GlanceModifier.width(4.dp))
        val target = "d:${r.key}"
        when {
            ui.busy == target || (r.adminId != null && ui.busy == "u:${r.adminId}") ->
                Pill(context.getString(R.string.widget_saving), c.c { surface }, c.c { onSurfaceVariant }, null)
            r.adminId != null -> Pill(
                context.getString(R.string.action_undo), c.c { surface }, c.c { primary },
                actionRunCallback<UndoTapAction>(actionParametersOf(UndoTapAction.ADMIN to r.adminId)),
            )
            r.breaksRule -> CheckRule(ui, openApp(context, r.recipientId, r.medicationId))
            ui.confirm == target -> Pill(context.getString(R.string.widget_confirm), c.c { primary }, c.c { onPrimary }, recordTap(target, listOf(r)))
            else -> Box(
                GlanceModifier.size(40.dp).clickable(recordTap(target, listOf(r)))
                    .semantics { contentDescription = context.getString(R.string.widget_record_one, r.name) },
                Alignment.Center,
            ) {
                Image(ImageProvider(R.drawable.widget_pill), null, GlanceModifier.size(32.dp), colorFilter = ColorFilter.tint(c.c { primary }))
                Image(ImageProvider(R.drawable.widget_check), null, GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(c.c { onPrimary }))
            }
        }
    }
}

/** Opens MedTracker on a recipient's Today, or on Record for a medication, where a broken rule asks "Record anyway?". */
private fun openApp(context: Context, recipientId: String?, medicationId: String? = null): Intent =
    Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .apply {
            if (recipientId != null) {
                putExtra(NotificationCenter.EXTRA_KEY, "widget")
                putExtra(NotificationCenter.EXTRA_RECIPIENT, recipientId)
                if (medicationId != null) putExtra(NotificationCenter.EXTRA_MEDICATION, medicationId)
            }
        }
