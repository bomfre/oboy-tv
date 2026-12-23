package tv.oboy.app.core.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal actual val oboyPlatformExtraTopPadding: Dp = 0.dp
internal actual val oboyPlatformExtraBottomPadding: Dp = 0.dp
internal actual val oboyBottomNavigationExtraVerticalPadding: Dp = 0.dp

@Composable
internal actual fun oboyBottomNavigationBarInsets(): WindowInsets = WindowInsets(0, 0, 0, 0)

@Composable
internal actual fun platformPhysicalTopInset(): Dp = 0.dp

@Composable
internal actual fun ResizeForKeyboard() {}
