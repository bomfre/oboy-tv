package tv.oboy.app.core.tv

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import kotlin.math.min
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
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

/**
 * How far a list scrolls when the highlight moves: only as much as needed, with room for the title above
 * a row and the text under a poster. Android TV's own rule pulls every item to a fixed place, which
 * pushed things like a QR code beside the button off the screen.
 */
@OptIn(ExperimentalFoundationApi::class)
internal object TvBringIntoView : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val spare = containerSize - size
        if (spare <= 0f) return if (offset > 0f || offset + size < containerSize) offset else 0f
        // Something clicked with the mouse is in sight already: moving the page would only pull it away.
        val room = if (RemoteHighlight.visible) 1f else 0f
        val before = min(containerSize * 0.12f, spare / 2) * room
        val after = min(containerSize * 0.18f, spare / 2) * room
        return when {
            offset < before -> offset - before
            offset + size > containerSize - after -> offset + size - (containerSize - after)
            else -> 0f
        }
    }
}

/** The TV interface is laid out for a TV's 960 dp: on a computer everything grows with the window, as on a TV. */
@Composable
private fun bigScreenDensity(): Density {
    val density = LocalDensity.current
    if (!DeviceMode.remoteOnDesktop) return density
    val width = LocalWindowInfo.current.containerSize.width / density.density
    return Density(density.density * (width / DESKTOP_WIDTH_DP).coerceIn(1f, 3f), density.fontScale)
}

private const val DESKTOP_WIDTH_DP = 1120f

/** On TVs: one clear highlight for the remote on every card, row, chip and button. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TvInputHost(content: @Composable () -> Unit) {
    val on = DeviceMode.usesRemote
    CompositionLocalProvider(
        LocalIndication provides if (on) TvFocusIndication else LocalIndication.current,
        LocalBringIntoViewSpec provides if (on) TvBringIntoView else LocalBringIntoViewSpec.current,
        LocalRippleConfiguration provides if (on) TvRipple else LocalRippleConfiguration.current,
        // Nobody taps a TV: without the invisible touch area the outline sits right around the button.
        LocalMinimumInteractiveComponentSize provides if (on) 0.dp else LocalMinimumInteractiveComponentSize.current,
        LocalDensity provides bigScreenDensity(),
    ) {
        TvFocusKeeper(propagateMinConstraints = true) { content() }
    }
}
