package tv.oboy.app.features.player

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberCastLauncher(): (() -> Unit)? = null

@Composable
internal actual fun rememberPictureInPictureLauncher(): (() -> Unit)? = PlayerKeyBridge.togglePictureInPicture
