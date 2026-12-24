package tv.oboy.app.core.tv

import androidx.compose.foundation.LocalIndication
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// The outline shows what is highlighted; a strong tint on top would wash out the button's text.
@OptIn(ExperimentalMaterial3Api::class)
private val TvRipple = RippleConfiguration(
    color = Color.White,
    rippleAlpha = RippleAlpha(draggedAlpha = 0.12f, focusedAlpha = 0.06f, hoveredAlpha = 0.08f, pressedAlpha = 0.2f),
)

/** On TVs: one clear highlight for the remote on every card, row, chip and button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvInputHost(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIndication provides TvFocusIndication,
        LocalRippleConfiguration provides TvRipple,
        // Nobody taps a TV: without the invisible touch area the outline sits right around the button.
        LocalMinimumInteractiveComponentSize provides 0.dp,
    ) {
        TvFocusKeeper(propagateMinConstraints = true) { content() }
    }
}
