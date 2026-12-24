package tv.oboy.app.features.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import tv.oboy.app.core.ui.controls.AlertDialog
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.action_cancel
import oboy.composeapp.generated.resources.auth_code_confirm_message
import oboy.composeapp.generated.resources.auth_code_confirm_title
import oboy.composeapp.generated.resources.auth_code_continue
import oboy.composeapp.generated.resources.auth_code_label
import oboy.composeapp.generated.resources.auth_code_resend
import oboy.composeapp.generated.resources.auth_code_resent
import oboy.composeapp.generated.resources.auth_code_reset_message
import oboy.composeapp.generated.resources.auth_code_reset_title
import oboy.composeapp.generated.resources.auth_new_password
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.core.auth.AuthRepository
import tv.oboy.app.core.auth.PendingEmailCode

internal const val MIN_PASSWORD_LENGTH = 6
private const val MIN_CODE_LENGTH = 6
private const val MAX_CODE_LENGTH = 10

/** The theme's own outline is nearly invisible on a card or dialog. */
@Composable
internal fun accountFieldColors() =
    OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))

/** Asks for the code from the email and, when resetting, for the new password. */
@Composable
internal fun EmailCodeDialog(pending: PendingEmailCode, error: String?) {
    val scope = rememberCoroutineScope()
    val resetting = pending.purpose == PendingEmailCode.Purpose.ResetPassword
    var code by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resent by remember { mutableStateOf(false) }

    val codeField = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { codeField.requestFocus() } }

    AlertDialog(
        onDismissRequest = {},
        title = {
            Text(stringResource(if (resetting) Res.string.auth_code_reset_title else Res.string.auth_code_confirm_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        if (resetting) Res.string.auth_code_reset_message else Res.string.auth_code_confirm_message,
                        pending.email,
                    ),
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { text -> code = text.filter(Char::isDigit).take(MAX_CODE_LENGTH); AuthRepository.clearError() },
                    label = { Text(stringResource(Res.string.auth_code_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    colors = accountFieldColors(),
                    modifier = Modifier.fillMaxWidth().focusRequester(codeField),
                )
                if (resetting) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; AuthRepository.clearError() },
                        label = { Text(stringResource(Res.string.auth_new_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        colors = accountFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            resent = AuthRepository.resendEmailCode().isSuccess
                            busy = false
                        }
                    },
                ) { Text(stringResource(if (resent) Res.string.auth_code_resent else Res.string.auth_code_resend)) }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && code.length >= MIN_CODE_LENGTH && (!resetting || password.length >= MIN_PASSWORD_LENGTH),
                onClick = {
                    busy = true
                    scope.launch {
                        AuthRepository.submitEmailCode(code, password.takeIf { resetting })
                        busy = false
                    }
                },
            ) { Text(stringResource(Res.string.auth_code_continue)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { scope.launch { AuthRepository.cancelEmailCode() } }) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
    )
}
