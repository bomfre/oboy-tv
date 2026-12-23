package tv.oboy.app.core.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.Modifier

actual fun Modifier.dragToScroll(state: ScrollableState): Modifier = this
