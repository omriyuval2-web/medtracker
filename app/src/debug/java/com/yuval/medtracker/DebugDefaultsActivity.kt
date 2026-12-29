package com.yuval.medtracker

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.Administration
import com.yuval.medtracker.data.DayPart
import com.yuval.medtracker.data.DayPartSettings
import com.yuval.medtracker.data.Recipient
import com.yuval.medtracker.data.RecipientKind
import com.yuval.medtracker.data.Schedule
import com.yuval.medtracker.data.ScheduleDose
import com.yuval.medtracker.data.ScheduleEngine
import com.yuval.medtracker.data.ScheduleKind
import com.yuval.medtracker.data.ScheduleStatus
import com.yuval.medtracker.data.ScheduleVersion
import com.yuval.medtracker.data.SlotState
import com.yuval.medtracker.ui.ScheduleGrid
import com.yuval.medtracker.ui.SlotLegend
import com.yuval.medtracker.ui.courseDates
import com.yuval.medtracker.ui.courseDayLabel
import com.yuval.medtracker.ui.screens.DefaultDoseRows
import com.yuval.medtracker.ui.screens.ReorderableChips
import com.yuval.medtracker.ui.theme.MedTrackerTheme
import java.time.LocalDate
import java.time.ZoneId

/** Debug builds only: shows some screens' parts with fake data, for testing on an emulator without signing in. */
class DebugDefaultsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val recipients = listOf(
            Recipient("a", "Ada", RecipientKind.PERSON, 0, "", false, null, null, null),
            Recipient("b", "Ben", RecipientKind.PERSON, 1, "", false, null, null, null),
            Recipient("c", "Rex", RecipientKind.PET, 2, "", false, null, null, null, emoji = "🐶"),
        )
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val course = Schedule(
            "s1", "a", "m1", "Antibiotic X", ScheduleKind.COURSE, 5, today.minusDays(2), DayPart.MORNING,
            listOf(ScheduleVersion(today.minusDays(2), mapOf(DayPart.MORNING to ScheduleDose("5", "ml"), DayPart.EVENING to ScheduleDose("5", "ml")))),
            ScheduleStatus.ACTIVE, emptyList(), null, 0, 0, "Sam",
        )
        val slots = ScheduleEngine.courseSequence(course, DayPartSettings(), zone)
        fun admin(i: Int) = Administration(
            "x$i", "a", "m1", "Antibiotic X", null, "5", "ml", slots[i].windowStart + 3600_000, "u", "Sam", "u", "Sam", 0, "", null,
            emptyList(), false, false, emptyList(), slots[i].key,
        )
        val recorded = ScheduleEngine.recordedSlots(listOf(admin(0), admin(1), admin(2)))
        val states = mapOf(slots[4].key to SlotState(slots[4].key, "s1", "a", true, "Asleep", false, false, "Sam", 0))
        val now = System.currentTimeMillis()
        val views = slots.map { ScheduleEngine.view(it, course, now, recorded, states) }

        // adb shell am start -n com.yuval.medtracker/.DebugDefaultsActivity --ez notify true
        // Posts real notifications from fake data through the app's notification code.
        if (intent.getBooleanExtra("notify", false)) {
            val ongoing = Schedule(
                "s2", "c", "m2", "Fenobarbitol", ScheduleKind.ONGOING, null, today.minusDays(3), DayPart.MORNING,
                listOf(ScheduleVersion(today.minusDays(3), DayPart.entries.associateWith { ScheduleDose("1", "pill") })),
                ScheduleStatus.ACTIVE, emptyList(), null, 0, 0, "Sam",
            )
            val kepra = ongoing.copy(id = "s3", medicationId = "m3", medicationName = "Kepra")
            val meds = listOf(
                com.yuval.medtracker.data.Medication("m1", "Antibiotic X", null, "ml", emptyList(), "", null, null, null, false, true, emptyMap()),
                com.yuval.medtracker.data.Medication("m2", "Fenobarbitol", null, "pill", emptyList(), "", null, null, null, false, true, emptyMap()),
                com.yuval.medtracker.data.Medication("m3", "Kepra", null, "pill", emptyList(), "", null, null, null, false, true, emptyMap()),
                com.yuval.medtracker.data.Medication("m4", "Paracetamol", null, "ml", emptyList(), "", 6.0, null, null, false, true, emptyMap()),
            )
            val para = Administration(
                "p1", "a", "m4", "Paracetamol", null, "5", "ml", now - 6 * 3600_000L - 60_000, "me", "Sam", "me", "Sam", now, "", null,
                emptyList(), false, false, emptyList(), null, com.yuval.medtracker.data.NotifyClear.ME,
            )
            val input = com.yuval.medtracker.data.PlannerInput(
                now = now, zone = zone, myUid = "me",
                settings = com.yuval.medtracker.data.NotificationSettings(remindSchedules = listOf("s2", "s3"), lastCall = true, dayEndReview = true, reviewTime = 0),
                dayParts = DayPartSettings(onceStart = 0, onceEnd = 24 * 60 - 1, onceReminder = 0),
                recipients = recipients, medications = meds, types = emptyList(),
                schedules = listOf(course, ongoing, kepra), slotStates = states, admins = listOf(admin(0), admin(1), admin(2), para),
            )
            com.yuval.medtracker.notify.NotificationCenter.apply(this, input)
            Log.i("DebugNotify", com.yuval.medtracker.data.NotificationPlanner.plan(input).filter { it.active }.joinToString("\n") { "${it.key} ${it.kind} n=${it.count} rec=${it.recordable}" })
        }

        setContent {
            MedTrackerTheme {
                Surface(Modifier.fillMaxSize()) {
                    // adb shell am start -n com.yuval.medtracker/.DebugDefaultsActivity --ez icons true
                    // --es iconsetup capsule|oval|none : the Appearance section of the medication page
                    // --es batch about|aboutopen|reminders|med1|med2|rules|rulesnew|group1|group2|group3
                    intent.getStringExtra("batch")?.let { which ->
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                            when (which) {
                                "widget1" -> WidgetPreview(1)
                                "widget2" -> WidgetPreview(2)
                                "widget3" -> WidgetPreview(3)
                                "widget4" -> WidgetPreview(4)
                                "widgetset" -> com.yuval.medtracker.widget.WidgetSetting()
                                "updlive" -> UpdateLivePreview()
                                "upd1" -> UpdateCheckPreview(1)
                                "upd2" -> UpdateCheckPreview(2)
                                "upd3" -> UpdateCheckPreview(3)
                                "revall1" -> ReviewRecordAllPreview(1)
                                "revall2" -> ReviewRecordAllPreview(2)
                                "revall3" -> ReviewRecordAllPreview(3)
                                "note1" -> ScheduleNoteSetupPreview()
                                "note2" -> ScheduleNoteShownPreview()
                                "note3" -> ScheduleNoteRecordPreview()
                                "note4" -> ScheduleNoteSkipPreview()
                                "compact1" -> CompactRecordPreview(false)
                                "compact2" -> CompactRecordPreview(true)
                                "reca" -> RecordVersionAPreview()
                                "recb" -> RecordVersionBPreview()
                                "hold1" -> HoldFramesPreview(1)
                                "hold2" -> HoldFramesPreview(2)
                                "custom" -> CustomTimePreview()
                                "live" -> HoldLivePreview()
                                "alldue1" -> RecordAllDuePreview(1)
                                "alldue2" -> RecordAllDuePreview(2)
                                "sched1" -> SchedulesByRecipientPreview(false)
                                "sched2" -> SchedulesByRecipientPreview(true)
                                "grid" -> GridRemindPreview()
                                "settings" -> SettingsRenamePreview()
                                "newmed" -> ScheduleNewMedPreview()
                                "mksched" -> RecordMakeSchedulePreview()
                                "about" -> AboutPreview(false)
                                "aboutopen" -> AboutPreview(true)
                                "reminders" -> RemindersPreview()
                                "med1" -> MedPagePreview(1)
                                "med2" -> MedPagePreview(2)
                                "rules" -> MedRulesPreview(false)
                                "rulesnew" -> MedRulesPreview(true)
                                "order" -> RowOrderPreview()
                                "rows1" -> MixedRowsPreview(1)
                                "rows2" -> MixedRowsPreview(2)
                                "mixed1" -> MixedGroupsPreview(1)
                                "mixed2" -> MixedGroupsPreview(2)
                                "theme" -> ThemeSettingPreview()
                                "colors1" -> GroupColorsPreview(1)
                                "colors2" -> GroupColorsPreview(2)
                                "group1" -> GroupFramePreview(1)
                                "group2" -> GroupFramePreview(2)
                                else -> GroupFramePreview(3)
                            }
                        }
                        return@Surface
                    }
                    // --es reviewsub page|notif : day-end review per recipient
                    intent.getStringExtra("reviewsub")?.let { which ->
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                            when (which) { "page" -> ReviewSubPagePreview(); "home" -> ReviewSubHomePreview(); else -> ReviewSubNotifPreview() }
                        }
                        return@Surface
                    }
                    // --ez doselead true : the dose drawn in front of the name
                    if (intent.getBooleanExtra("doselead", false)) {
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) { DoseLeadPreview() }
                        return@Surface
                    }
                    // --es assign picker|pickerall|page|newmed : recipient-assigned medication mock-ups
                    intent.getStringExtra("assign")?.let { which ->
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                            when (which) {
                                "picker" -> AssignPickerPreview(false)
                                "pickerall" -> AssignPickerPreview(true)
                                "page" -> AssignPagePreview()
                                else -> AssignNewMedPreview()
                            }
                        }
                        return@Surface
                    }
                    intent.getStringExtra("iconsetup")?.let { which ->
                        val start = when (which) {
                            "capsule" -> com.yuval.medtracker.data.MedIcon(com.yuval.medtracker.data.IconShape.CAPSULE, com.yuval.medtracker.data.IconSize.MEDIUM, "blue", "white")
                            "oval" -> com.yuval.medtracker.data.MedIcon(com.yuval.medtracker.data.IconShape.OVAL, com.yuval.medtracker.data.IconSize.LARGE, "white")
                            else -> null
                        }
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconSetupPreview(start, if (which == "capsule") "Amoxicillin" else "Kepra", if (which == "capsule") "capsule" else "tablet")
                        }
                        return@Surface
                    }
                    if (intent.getBooleanExtra("icons", false)) {
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) { IconPreview() }
                        return@Surface
                    }
                    val amounts = remember { mutableStateMapOf<String, String>() }
                    val units = remember { mutableStateMapOf<String, String>() }
                    var order by remember { mutableStateOf(recipients) }
                    var selected by remember { mutableStateOf("a") }
                    Column(
                        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Same logic as the Record screen: Now and "x min ago" follow the live clock.
                        val liveNow = com.yuval.medtracker.ui.rememberNow()
                        var offset by remember { mutableStateOf(0) }
                        var custom by remember { mutableStateOf<Long?>(null) }
                        var pulse by remember { mutableStateOf(0) }
                        var showCustom by remember { mutableStateOf(false) }
                        val clockAt = custom ?: (liveNow - offset * 60_000L)
                        com.yuval.medtracker.ui.TimeClock(clockAt, pulse, if (custom != null) null else if (offset > 0) "$offset min ago" else "Now")
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 10, 30).forEach { m ->
                                androidx.compose.material3.FilterChip(custom == null && offset == m, {
                                    if (custom != null || offset != m) pulse++
                                    custom = null; offset = m
                                }, { Text(if (m == 0) "Now" else "$m min") })
                            }
                            androidx.compose.material3.FilterChip(custom != null, { showCustom = true }, { Text("Custom") })
                        }
                        if (showCustom) com.yuval.medtracker.ui.PickDateTimeDialog(clockAt, { custom = it; pulse++ }, { showCustom = false })
                        ReorderableChips(order, selected, setOf("c"), onSelect = { selected = it }) { ids ->
                            Log.i("DebugChips", "reordered: $ids")
                            order = ids.map { id -> recipients.first { it.id == id } }
                        }
                        Text("order=" + order.joinToString { it.name } + " selected=" + selected)
                        ScheduleGrid(
                            parts = listOf(DayPart.MORNING, DayPart.EVENING),
                            dates = courseDates(views),
                            views = views,
                            dayLabel = { courseDayLabel(this@DebugDefaultsActivity, course, it) },
                            today = today,
                            onCell = { Log.i("DebugGrid", "cell ${it.slot.key} ${it.status}") },
                        )
                        SlotLegend()
                        Text("statuses=" + views.map { it.status.name.take(3) })
                        DefaultDoseRows(recipients, amounts, units, "ml", listOf("ml", "mg", "tablet", "drops", "puffs", "sachet", "scoop"))
                        Text("units=" + units.toMap() + " amounts=" + amounts.toMap() + LocalContext.current.packageName.take(0))
                    }
                }
            }
        }
    }
}
