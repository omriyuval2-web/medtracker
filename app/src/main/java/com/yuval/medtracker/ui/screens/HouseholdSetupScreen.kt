package com.yuval.medtracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuval.medtracker.R
import com.yuval.medtracker.ui.LocalAppViewModel
import kotlinx.coroutines.launch

@Composable
fun HouseholdSetupScreen() {
    val vm = LocalAppViewModel.current
    val user by vm.user.collectAsStateWithLifecycle()
    val email = user?.email ?: ""
    val defaultName = stringResource(R.string.setup_name_default)
    var name by rememberSaveable { mutableStateOfString(defaultName) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.setup_signed_in_as, email), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.setup_no_household, email))
            Text(stringResource(R.string.setup_join_hint))
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.setup_create_hint))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.setup_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.createHousehold(name.trim().ifEmpty { defaultName }) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.setup_create_button)) }
            Spacer(Modifier.height(24.dp))
            TextButton(onClick = {
                scope.launch { clearGoogleCredential(context) }
                vm.signOutLocal()
            }) { Text(stringResource(R.string.action_sign_out)) }
        }
    }
}

private fun mutableStateOfString(v: String) = androidx.compose.runtime.mutableStateOf(v)
