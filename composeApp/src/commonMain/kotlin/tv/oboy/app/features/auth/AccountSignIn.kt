package tv.oboy.app.features.auth

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import tv.oboy.app.core.ui.controls.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.MutableStateFlow
import tv.oboy.app.core.auth.AuthRepository
import tv.oboy.app.core.auth.AuthState
import tv.oboy.app.core.auth.isAnonymous
import tv.oboy.app.core.network.ServerConfigurationRepository

/** The sign-in screen opened from inside the app by someone using it without an account. */
object AccountSignIn {
    val visible = MutableStateFlow(false)

    /** False while the app has no account server: there is nothing to sign in to. */
    val isAvailable: Boolean get() = ServerConfigurationRepository.active.value.capabilities.emailPasswordAuth

    fun open() {
        AuthRepository.clearError()
        visible.value = true
    }

    fun close() { visible.value = false }
}

@Composable
fun AccountSignInHost() {
    val visible by AccountSignIn.visible.collectAsState()
    val authState by AuthRepository.state.collectAsState()
    LaunchedEffect(authState) {
        if ((authState as? AuthState.Authenticated)?.isAnonymous == false) AccountSignIn.close()
    }
    if (!visible) return
    Dialog(
        onDismissRequest = AccountSignIn::close,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        AuthScreen(modifier = Modifier.fillMaxSize(), onKeepUsingAsGuest = AccountSignIn::close)
    }
}
