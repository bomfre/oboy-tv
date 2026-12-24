package tv.oboy.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.text.KeyboardOptions
import tv.oboy.app.core.ui.controls.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.core.auth.AuthRepository
import tv.oboy.app.core.auth.AuthState
import tv.oboy.app.core.auth.isAnonymous
import tv.oboy.app.features.auth.AccountSignIn
import tv.oboy.app.features.auth.MIN_PASSWORD_LENGTH
import tv.oboy.app.features.auth.accountFieldColors
import tv.oboy.app.core.build.AppFeaturePolicy
import tv.oboy.app.core.sync.SyncManager
import tv.oboy.app.core.ui.OboyPrimaryButton
import tv.oboy.app.core.ui.OboyStatusModal
import tv.oboy.app.core.ui.OboySurfaceCard
import tv.oboy.app.core.ui.OboyTokens
import tv.oboy.app.core.ui.oboy
import kotlinx.coroutines.launch
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.action_cancel
import oboy.composeapp.generated.resources.compose_settings_page_account
import oboy.composeapp.generated.resources.auth_account_deletion_failed
import oboy.composeapp.generated.resources.auth_new_password
import oboy.composeapp.generated.resources.settings_account_change_password
import oboy.composeapp.generated.resources.settings_account_guest_description
import oboy.composeapp.generated.resources.settings_account_password_changed
import oboy.composeapp.generated.resources.settings_account_sign_in_or_create
import oboy.composeapp.generated.resources.settings_account_sync_busy
import oboy.composeapp.generated.resources.settings_account_sync_description
import oboy.composeapp.generated.resources.settings_account_sync_done
import oboy.composeapp.generated.resources.settings_account_sync_failed
import oboy.composeapp.generated.resources.settings_account_sync_now
import oboy.composeapp.generated.resources.settings_account_unavailable
import oboy.composeapp.generated.resources.settings_account_delete_account
import oboy.composeapp.generated.resources.settings_account_delete_account_description
import oboy.composeapp.generated.resources.settings_account_delete_confirm_message
import oboy.composeapp.generated.resources.settings_account_delete_confirm_title
import oboy.composeapp.generated.resources.settings_account_email
import oboy.composeapp.generated.resources.settings_account_not_signed_in
import oboy.composeapp.generated.resources.settings_account_sign_out
import oboy.composeapp.generated.resources.settings_account_sign_out_confirm_message
import oboy.composeapp.generated.resources.settings_account_sign_out_confirm_title
import oboy.composeapp.generated.resources.settings_account_status
import oboy.composeapp.generated.resources.settings_account_status_anonymous
import oboy.composeapp.generated.resources.settings_account_status_signed_in
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.accountSettingsContent(
    isTablet: Boolean,
) {
    item {
        AccountSettingsBody(isTablet = isTablet)
    }
}

@Composable
private fun AccountSettingsBody(
    isTablet: Boolean,
) {
    val authState by AuthRepository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteErrorMessage by remember { mutableStateOf<String?>(null) }
    val deleteAccountFallbackMessage = stringResource(Res.string.auth_account_deletion_failed)
    val canDeleteAccount = AppFeaturePolicy.accountDeletionEnabled && !authState.isAnonymous && authState is AuthState.Authenticated
    val isGuest = authState.isAnonymous

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OboySurfaceCard {
            Text(
                text = stringResource(Res.string.compose_settings_page_account),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(14.dp))

            when (val state = authState) {
                is AuthState.Authenticated -> {
                    AccountInfoRow(
                        label = stringResource(Res.string.settings_account_status),
                        value = if (state.isAnonymous) {
                            stringResource(Res.string.settings_account_status_anonymous)
                        } else {
                            stringResource(Res.string.settings_account_status_signed_in)
                        },
                        valueColor = MaterialTheme.colorScheme.primary,
                    )
                    if (state.isAnonymous) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                if (AccountSignIn.isAvailable) Res.string.settings_account_guest_description
                                else Res.string.settings_account_unavailable,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.email?.takeUnless { state.isAnonymous }?.let { email ->
                        Spacer(modifier = Modifier.height(8.dp))
                        AccountInfoRow(
                            label = stringResource(Res.string.settings_account_email),
                            value = email,
                        )
                    }
                }
                else -> {
                    Text(
                        text = stringResource(Res.string.settings_account_not_signed_in),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (isGuest) {
            if (AccountSignIn.isAvailable) {
                OboyPrimaryButton(
                    text = stringResource(Res.string.settings_account_sign_in_or_create),
                    onClick = AccountSignIn::open,
                )
            }
        } else {
            SyncNowCard()
            ChangePasswordCard()
            OboyPrimaryButton(
                text = stringResource(Res.string.settings_account_sign_out),
                onClick = { showSignOutConfirm = true },
            )
        }

        if (canDeleteAccount) {
            DeleteAccountCard(
                errorMessage = deleteErrorMessage,
                onDeleteClick = {
                    deleteErrorMessage = null
                    showDeleteConfirm = true
                },
            )
        }
    }

    OboyStatusModal(
        title = stringResource(Res.string.settings_account_sign_out_confirm_title),
        message = stringResource(Res.string.settings_account_sign_out_confirm_message),
        isVisible = showSignOutConfirm,
        confirmText = stringResource(Res.string.settings_account_sign_out),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            showSignOutConfirm = false
            scope.launch { AuthRepository.signOut() }
        },
        onDismiss = { showSignOutConfirm = false },
    )

    OboyStatusModal(
        title = stringResource(Res.string.settings_account_delete_confirm_title),
        message = stringResource(Res.string.settings_account_delete_confirm_message),
        isVisible = showDeleteConfirm,
        isBusy = isDeletingAccount,
        destructive = true,
        confirmText = stringResource(Res.string.settings_account_delete_account),
        dismissText = stringResource(Res.string.action_cancel),
        onConfirm = {
            if (isDeletingAccount) return@OboyStatusModal
            isDeletingAccount = true
            scope.launch {
                val result = AuthRepository.deleteAccount()
                isDeletingAccount = false
                showDeleteConfirm = false
                deleteErrorMessage = if (result.isSuccess) {
                    null
                } else {
                    AuthRepository.error.value
                        ?: result.exceptionOrNull()?.message
                        ?: deleteAccountFallbackMessage
                }
            }
        },
        onDismiss = {
            if (!isDeletingAccount) {
                showDeleteConfirm = false
            }
        },
    )
}

@Composable
private fun SyncNowCard() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var synced by remember { mutableStateOf<Boolean?>(null) }
    OboySurfaceCard {
        Text(
            text = stringResource(
                when {
                    busy -> Res.string.settings_account_sync_busy
                    synced == true -> Res.string.settings_account_sync_done
                    synced == false -> Res.string.settings_account_sync_failed
                    else -> Res.string.settings_account_sync_description
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = if (synced == false && !busy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FilledTonalButton(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    synced = SyncManager.syncNow()
                    busy = false
                }
            },
        ) { Text(stringResource(Res.string.settings_account_sync_now)) }
    }
}

@Composable
private fun ChangePasswordCard() {
    val scope = rememberCoroutineScope()
    val error by AuthRepository.error.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(false) }
    OboySurfaceCard {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; changed = false; AuthRepository.clearError() },
            label = { Text(stringResource(Res.string.auth_new_password)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = accountFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        FilledTonalButton(
            enabled = !busy && password.length >= MIN_PASSWORD_LENGTH,
            onClick = {
                busy = true
                scope.launch {
                    changed = AuthRepository.changePassword(password).isSuccess
                    if (changed) password = ""
                    busy = false
                }
            },
        ) { Text(stringResource(Res.string.settings_account_change_password)) }
        val message = if (changed) stringResource(Res.string.settings_account_password_changed) else error
        message?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(it, color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun DeleteAccountCard(
    errorMessage: String?,
    onDeleteClick: () -> Unit,
) {
    val tokens = MaterialTheme.oboy

    OboySurfaceCard {
        Text(
            text = stringResource(Res.string.settings_account_delete_account),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.settings_account_delete_account_description),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textMuted,
        )
        errorMessage?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.danger,
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onDeleteClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(OboyTokens.Space.s48 + OboyTokens.Space.s4),
            shape = tokens.shapes.button,
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.colors.danger,
                contentColor = tokens.colors.textInverse,
            ),
        ) {
            Text(
                text = stringResource(Res.string.settings_account_delete_account),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AccountInfoRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = valueColor,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
