package tv.oboy.app.core.tv

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest

/**
 * A text box used with a remote. Moving onto it only highlights it: the keyboard opens on OK, and the
 * arrows always move on to the next thing instead of moving a cursor. While the keyboard is open it
 * has the arrows to itself, so an arrow that arrives here means the person is done typing.
 *
 * [field] must put the modifier it is given on the text field and use [source] as its interaction source.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TvTextEntry(source: InteractionSource, field: @Composable (Modifier) -> Unit) {
    if (!DeviceMode.usesRemote) {
        field(Modifier)
        return
    }
    val focusManager = LocalFocusManager.current
    val keyboard by rememberUpdatedState(LocalSoftwareKeyboardController.current)
    val focused by source.collectIsFocusedAsState()
    var typing by remember { mutableStateOf(false) }
    var okDown by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (!focused) {
            typing = false
            okDown = false
        } else if (DeviceMode.remoteOnDesktop && !RemoteHighlight.visible) {
            // Clicked with the mouse: type right away, as in any other app.
            typing = true
        }
    }
    LaunchedEffect(typing) {
        if (typing) keyboard?.show()
    }
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            // Holds back the keyboard Compose asks for as soon as the box is highlighted.
            snapshotFlow { typing }.collectLatest { if (it) next.startInputMethod(request) }
            awaitCancellation()
        },
    ) {
        field(
            Modifier.onPreviewKeyEvent { event ->
                // Buttons inside the box, such as "show password", handle their own keys.
                if (!focused) return@onPreviewKeyEvent false
                val down = event.type == KeyEventType.KeyDown
                val direction = when (event.key) {
                    Key.DirectionUp -> FocusDirection.Up
                    Key.DirectionDown -> FocusDirection.Down
                    Key.DirectionLeft -> FocusDirection.Left
                    Key.DirectionRight -> FocusDirection.Right
                    else -> null
                }
                when {
                    // A computer's keyboard has a cursor to move.
                    typing && DeviceMode.remoteOnDesktop && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight) -> false
                    direction != null -> {
                        if (down) {
                            typing = false
                            keyboard?.hide()
                            focusManager.moveFocus(direction)
                        }
                        true
                    }
                    event.key == Key.DirectionCenter || (event.key == Key.Enter && !typing) -> {
                        if (down) {
                            okDown = true
                        } else if (okDown) {
                            // On release, or the keyboard would take the release as its first key.
                            okDown = false
                            if (typing) keyboard?.show() else typing = true
                        }
                        true
                    }
                    else -> false
                }
            },
        )
    }
}
