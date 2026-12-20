package com.yuval.medtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import androidx.activity.viewModels
import com.yuval.medtracker.notify.NotificationCenter
import com.yuval.medtracker.data.HouseholdLookup
import com.yuval.medtracker.ui.AppMessages
import com.yuval.medtracker.ui.AppNavHost
import com.yuval.medtracker.ui.AppViewModel
import com.yuval.medtracker.ui.LocalAppMessages
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.screens.HouseholdSetupScreen
import com.yuval.medtracker.ui.screens.LoadingScreen
import com.yuval.medtracker.ui.screens.SignInScreen
import com.yuval.medtracker.ui.theme.MedTrackerTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    /** A tapped notification says which recipient (and, for a rule-clear alert, which medication) to open. */
    private fun handleNotificationIntent(intent: Intent?) {
        val recipient = intent?.getStringExtra(NotificationCenter.EXTRA_RECIPIENT)
        if (intent?.hasExtra(NotificationCenter.EXTRA_KEY) == true) {
            vm.pendingOpen.value = (recipient ?: "") to intent.getStringExtra(NotificationCenter.EXTRA_MEDICATION)
            intent.removeExtra(NotificationCenter.EXTRA_KEY)
        }
    }

    override fun onResume() {
        super.onResume()
        // Looks for a newer version on GitHub Releases, at most every 6 hours.
        com.yuval.medtracker.update.Updater.checkIfDue(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleNotificationIntent(intent)
        setContent {
            MedTrackerTheme {
                val vm = vm
                val snackbar = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val undoLabel = stringResource(R.string.action_undo)
                val messages = remember(snackbar) {
                    AppMessages(
                        snackbar,
                        show = { message ->
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                snackbar.showSnackbar(message)
                            }
                        },
                    ) { message, onUndo ->
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            // Undo stays available for 10 seconds, as the spec asks.
                            val result = withTimeoutOrNull(10_000) {
                                snackbar.showSnackbar(message, undoLabel, withDismissAction = true, duration = SnackbarDuration.Indefinite)
                            }
                            if (result == null) snackbar.currentSnackbarData?.dismiss()
                            if (result == SnackbarResult.ActionPerformed) onUndo()
                        }
                    }
                }
                CompositionLocalProvider(LocalAppViewModel provides vm, LocalAppMessages provides messages) {
                    val user by vm.user.collectAsStateWithLifecycle()
                    val lookup by vm.householdLookup.collectAsStateWithLifecycle()
                    when {
                        user == null -> SignInScreen()
                        lookup is HouseholdLookup.Loading -> LoadingScreen()
                        lookup is HouseholdLookup.None -> HouseholdSetupScreen()
                        else -> AppNavHost()
                    }
                }
            }
        }
    }
}
