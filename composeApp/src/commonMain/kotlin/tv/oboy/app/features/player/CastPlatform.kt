package tv.oboy.app.features.player

import androidx.compose.runtime.Composable

/** Opens the device's own cast and screen-mirroring picker; returns null where there is none. */
@Composable
internal expect fun rememberCastLauncher(): (() -> Unit)?
