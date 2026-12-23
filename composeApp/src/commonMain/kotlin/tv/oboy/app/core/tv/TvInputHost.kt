package tv.oboy.app.core.tv

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import tv.oboy.app.core.ui.oboy

/** On TVs: strong focus highlight everywhere (cards, rows, chips, buttons) for the remote. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvInputHost(content: @Composable () -> Unit) {
    val accent = MaterialTheme.oboy.colors.accent
    val indication = remember(accent) { TvFocusIndication(accent) }
    val ripple = remember(accent) {
        RippleConfiguration(
            color = Color.White,
            rippleAlpha = RippleAlpha(
                draggedAlpha = 0.16f,
                focusedAlpha = 0.32f,
                hoveredAlpha = 0.12f,
                pressedAlpha = 0.24f,
            ),
        )
    }
    CompositionLocalProvider(
        LocalIndication provides indication,
        LocalRippleConfiguration provides ripple,
        content = content,
    )
}
