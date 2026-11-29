package com.yuval.medtracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuval.medtracker.ui.screens.FirstRunPrompts
import com.yuval.medtracker.ui.screens.NotificationSettingsScreen
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yuval.medtracker.ui.screens.EntryDetailScreen
import com.yuval.medtracker.ui.screens.HistoryScreen
import com.yuval.medtracker.ui.screens.HomeScreen
import com.yuval.medtracker.ui.screens.HouseholdScreen
import com.yuval.medtracker.ui.screens.MedicationEditScreen
import com.yuval.medtracker.ui.screens.MedicationsScreen
import com.yuval.medtracker.ui.screens.RecipientEditScreen
import com.yuval.medtracker.ui.screens.RecordScreen
import com.yuval.medtracker.ui.screens.DayPartsScreen
import com.yuval.medtracker.ui.screens.ScheduleDetailScreen
import com.yuval.medtracker.ui.screens.ScheduleEditScreen
import com.yuval.medtracker.ui.screens.SchedulesScreen

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    val vm = LocalAppViewModel.current
    val pending by vm.pendingOpen.collectAsStateWithLifecycle()
    // Open what a tapped notification points at: the recipient's Home, or the record screen.
    LaunchedEffect(pending) {
        val (recipientId, medicationId) = pending ?: return@LaunchedEffect
        vm.pendingOpen.value = null
        if (recipientId.isNotEmpty()) vm.selectRecipient(recipientId)
        nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } }
        if (medicationId != null) nav.navigate(Routes.record(recipientId.ifEmpty { null }, medicationId))
    }
    FirstRunPrompts()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(nav) }
        composable(Routes.HISTORY) { HistoryScreen(nav) }
        composable(Routes.MEDICATIONS) { MedicationsScreen(nav) }
        composable(Routes.HOUSEHOLD) { HouseholdScreen(nav) }
        composable(
            Routes.RECORD,
            arguments = listOf(
                navArgument("recipientId") { type = NavType.StringType; defaultValue = "" },
                navArgument("medicationId") { type = NavType.StringType; defaultValue = "" },
                navArgument("slotKey") { type = NavType.StringType; defaultValue = "" },
                navArgument("at") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            RecordScreen(
                nav,
                initialRecipientId = entry.arguments?.getString("recipientId")?.ifEmpty { null },
                initialMedicationId = entry.arguments?.getString("medicationId")?.ifEmpty { null },
                initialSlotKey = entry.arguments?.getString("slotKey")?.ifEmpty { null },
                initialAt = entry.arguments?.getString("at")?.toLongOrNull(),
            )
        }
        composable(Routes.SCHEDULES) { SchedulesScreen(nav) }
        composable(Routes.SCHEDULE) { entry -> ScheduleDetailScreen(nav, entry.arguments?.getString("id") ?: "") }
        composable(
            Routes.SCHEDULE_EDIT,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType; defaultValue = "" },
                navArgument("recipientId") { type = NavType.StringType; defaultValue = "" },
                navArgument("medicationId") { type = NavType.StringType; defaultValue = "" },
                navArgument("amount") { type = NavType.StringType; defaultValue = "" },
                navArgument("unit") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            ScheduleEditScreen(
                nav,
                scheduleId = entry.arguments?.getString("id")?.ifEmpty { null },
                initialRecipientId = entry.arguments?.getString("recipientId")?.ifEmpty { null },
                initialMedicationId = entry.arguments?.getString("medicationId")?.ifEmpty { null },
                initialAmount = entry.arguments?.getString("amount")?.ifEmpty { null },
                initialUnit = entry.arguments?.getString("unit")?.ifEmpty { null },
            )
        }
        composable(Routes.DAY_PARTS) { DayPartsScreen(nav) }
        composable(Routes.NOTIFICATIONS) { NotificationSettingsScreen(nav) }
        composable(Routes.ENTRY) { entry -> EntryDetailScreen(nav, entry.arguments?.getString("id") ?: "") }
        composable(Routes.MEDICATION) { entry ->
            MedicationEditScreen(nav, entry.arguments?.getString("id")?.takeIf { it != Routes.NEW })
        }
        composable(Routes.RECIPIENT) { entry ->
            RecipientEditScreen(nav, entry.arguments?.getString("id")?.takeIf { it != Routes.NEW })
        }
    }
}
