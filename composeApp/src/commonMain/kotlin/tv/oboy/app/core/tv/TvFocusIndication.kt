package tv.oboy.app.core.tv

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.Indication
import androidx.compose.runtime.Composable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** The highlight colour for the remote. White on every theme: accents can be dark or match the button. */
internal val TvFocusColor = Color.White

/**
 * Remote-control highlight for cards, rows and other clickable things: a bright outline with a
 * dark line inside it, which also shows on white buttons. It is drawn inside the element, because most of them clip whatever is outside.
 */
object TvFocusIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = TvFocusNode(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 1
}

/** The same highlight for round things too big to be recognised by their size. */
private object TvRoundFocusIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = TvFocusNode(interactionSource, round = true)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 2
}

/** The press effect for big round buttons: the usual one, or a round highlight on a TV. */
@Composable
fun roundIndication(): Indication = if (DeviceMode.usesRemote) TvRoundFocusIndication else LocalIndication.current

private class TvFocusNode(private val source: InteractionSource, private val round: Boolean = false) : Modifier.Node(), DrawModifierNode {
    private var focusCount = 0
    private var pressed = false
    private var hovered = false

    override fun onAttach() {
        focusCount = 0
        pressed = false
        hovered = false
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> focusCount++
                    is FocusInteraction.Unfocus -> focusCount = (focusCount - 1).coerceAtLeast(0)
                    is PressInteraction.Press -> pressed = true
                    is HoverInteraction.Enter -> hovered = true
                    is HoverInteraction.Exit -> hovered = false
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (pressed) drawRect(Color.White.copy(alpha = 0.16f))
        else if (hovered && !RemoteHighlight.visible) drawRect(Color.White.copy(alpha = 0.07f))
        if (focusCount == 0 || !RemoteHighlight.visible) return
        val stroke = 3.dp.toPx()
        val line = 2.dp.toPx()
        // Small things are pills and circles; larger ones are cards and rows.
        val radius = if (round || size.minDimension <= 48.dp.toPx()) size.minDimension / 2 else 12.dp.toPx()
        fun ring(inset: Float, width: Float, color: Color) = drawRoundRect(
            color = color,
            topLeft = Offset(inset + width / 2, inset + width / 2),
            size = Size((size.width - 2 * inset - width).coerceAtLeast(0f), (size.height - 2 * inset - width).coerceAtLeast(0f)),
            cornerRadius = CornerRadius((radius - inset - width / 2).coerceAtLeast(0f)),
            style = Stroke(width),
        )
        drawRoundRect(TvFocusColor.copy(alpha = 0.12f), cornerRadius = CornerRadius(radius))
        ring(0f, stroke, TvFocusColor)
        ring(stroke, line, Color.Black.copy(alpha = 0.8f))
    }
}
