package com.yuval.medtracker.ui.screens

import android.util.Patterns
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.yuval.medtracker.R
import com.yuval.medtracker.ui.AppScreen
import com.yuval.medtracker.ui.KindIcon
import com.yuval.medtracker.ui.LocalAppViewModel
import com.yuval.medtracker.ui.RecipientAvatar
import com.yuval.medtracker.ui.Routes
import com.yuval.medtracker.ui.SectionTitle
import kotlinx.coroutines.launch

@Composable
fun HouseholdScreen(nav: NavController) {
    val vm = LocalAppViewModel.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val household by vm.household.collectAsStateWithLifecycle()
    val members by vm.members.collectAsStateWithLifecycle()
    val recipients by vm.recipients.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    val myEmail = user?.email?.lowercase() ?: ""

    var name by rememberSaveable { mutableStateOf(household?.name ?: "") }
    LaunchedEffect(household?.name) { if (household != null && name.isEmpty()) name = household!!.name }
    var newEmail by rememberSaveable { mutableStateOf("") }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }

    AppScreen(title = stringResource(R.string.household_title), nav = nav, currentTab = Routes.HOUSEHOLD) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.household_name)) },
                    singleLine = true, modifier = Modifier.weight(1f),
                )
                if (name.isNotBlank() && name.trim() != household?.name) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { vm.renameHousehold(name.trim()) }) { Text(stringResource(R.string.action_save)) }
                }
            }

            SectionTitle(stringResource(R.string.household_members))
            household?.memberEmails?.sorted()?.forEach { email ->
                val member = members.firstOrNull { it.email.equals(email, ignoreCase = true) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val display = member?.name?.takeIf { it.isNotBlank() } ?: email
                        Text(if (email == myEmail) stringResource(R.string.household_member_you, display) else display)
                        if (member?.name?.isNotBlank() == true) Text(email, style = MaterialTheme.typography.bodySmall)
                        if (member == null) {
                            Text(
                                stringResource(R.string.household_member_pending),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (email != myEmail) {
                        IconButton(onClick = { removing = email }) { Icon(Icons.Filled.Close, stringResource(R.string.action_remove)) }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newEmail, onValueChange = { newEmail = it; emailError = null },
                    label = { Text(stringResource(R.string.household_add_member_label)) },
                    isError = emailError != null,
                    supportingText = { emailError?.let { Text(stringResource(it)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    val e = newEmail.trim().lowercase()
                    emailError = when {
                        !Patterns.EMAIL_ADDRESS.matcher(e).matches() -> R.string.household_email_invalid
                        household?.memberEmails?.contains(e) == true -> R.string.household_email_exists
                        else -> null
                    }
                    if (emailError == null) {
                        vm.addMemberEmail(e)
                        newEmail = ""
                    }
                }) { Text(stringResource(R.string.action_add)) }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.household_recipients))
            recipients.sortedWith(compareBy({ it.archived }, { it.name.lowercase() })).forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.navigate(Routes.recipient(r.id)) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecipientAvatar(r, size = 36)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (r.archived) stringResource(R.string.household_archived_suffix, r.name) else r.name,
                        modifier = Modifier.weight(1f),
                    )
                    KindIcon(r.kind)
                }
            }
            OutlinedButton(onClick = { nav.navigate(Routes.recipient(null)) }) { Text(stringResource(R.string.household_add_recipient)) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.notif_settings_title))
            Row(
                Modifier.fillMaxWidth().clickable { nav.navigate(Routes.NOTIFICATIONS) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.household_notifications_summary), modifier = Modifier.weight(1f))
                Text(stringResource(R.string.action_edit), color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.household_day_parts))
            Row(
                Modifier.fillMaxWidth().clickable { nav.navigate(Routes.DAY_PARTS) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.household_day_parts_summary), modifier = Modifier.weight(1f))
                Text(stringResource(R.string.action_edit), color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.appearance_title))
            com.yuval.medtracker.ui.AppearanceSetting()

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.widget_setting_title))
            com.yuval.medtracker.widget.WidgetSetting()

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            SectionTitle(stringResource(R.string.about_title))
            Text(stringResource(R.string.about_text))
            com.yuval.medtracker.ui.VersionAndWhatsNew()

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.household_signed_in_as, user?.email ?: ""), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                scope.launch { clearGoogleCredential(context) }
                vm.signOutLocal()
            }) { Text(stringResource(R.string.action_sign_out)) }
            Spacer(Modifier.height(24.dp))
        }
    }

    removing?.let { email ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.household_remove_member_title, email)) },
            text = { Text(stringResource(R.string.household_remove_member_body)) },
            confirmButton = {
                TextButton(onClick = { vm.removeMemberEmail(email); removing = null }) { Text(stringResource(R.string.action_remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
