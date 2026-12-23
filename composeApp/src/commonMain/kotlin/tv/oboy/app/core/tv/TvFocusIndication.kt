package tv.oboy.app.core.tv

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Remote-control focus highlight: whatever the D-pad is on grows a little and gets a bright
 * outline, so it is clear from the sofa which card, channel or button is selected.
 */
class TvFocusIndication(private val accent: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        TvFocusNode(interactionSource, accent)

    override fun equals(other: Any?): Boolean = other is TvFocusIndication && other.accent == accent
    override fun hashCode(): Int = accent.hashCode()
}

private class TvFocusNode(
    private val source: InteractionSource,
    private val accent: Color,
) : Modifier.Node(), DrawModifierNode {
    private var focusCount = 0
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> focusCount++
                    is FocusInteraction.Unfocus -> focusCount = (focusCount - 1).coerceAtLeast(0)
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val focused = focusCount > 0
        if (!focused) {
            drawContent()
            if (pressed) drawRect(Color.White.copy(alpha = 0.12f))
            return
        }
        val grow = if (pressed) 1.0f else 1.045f
        scale(grow) {
            this@draw.drawContent()
            val radius = CornerRadius(12.dp.toPx())
            drawRoundRect(Color.White.copy(alpha = 0.10f), cornerRadius = radius)
            drawRoundRect(
                color = accent,
                cornerRadius = radius,
                style = Stroke(width = 3.dp.toPx()),
            )
        }
    }
}
