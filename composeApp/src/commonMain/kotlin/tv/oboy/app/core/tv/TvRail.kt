package tv.oboy.app.core.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tv.oboy.app.core.ui.oboy

/**
 * The slim menu of the TV interface: a rounded bar of icons that floats at the left edge. The name of an
 * icon shows beside it while it is highlighted, so the bar never has to open over the page.
 */
@Composable
fun TvRail(
    top: SideMenuItem,
    items: List<SideMenuItem>,
    bottom: SideMenuItem?,
    pane: TvSidePane,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val all = listOfNotNull(top) + items + listOfNotNull(bottom)
    val start = all.firstOrNull { it.selected } ?: items.first()
    Column(
        modifier
            .fillMaxHeight()
            .padding(start = 10.dp, top = 12.dp, bottom = 12.dp)
            .width(48.dp)
            .background(Color(0xE617181C), RoundedCornerShape(20.dp))
            .tvSidePane(pane, onRight)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        RailEntry(top, Modifier.tvSidePaneEntry(pane, top === start))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            items.forEach { RailEntry(it, Modifier.tvSidePaneEntry(pane, it === start)) }
        }
        if (bottom != null) RailEntry(bottom, Modifier.tvSidePaneEntry(pane, false)) else Box(Modifier.size(36.dp))
    }
}

@Composable
private fun RailEntry(item: SideMenuItem, modifier: Modifier) {
    val tokens = MaterialTheme.oboy
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val lit = focused && RemoteHighlight.visible
    val background = when {
        lit -> TvFocusColor
        item.selected -> tokens.colors.accent
        hovered -> Color.White.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val tint = when {
        lit -> Color(0xFF111111)
        item.selected -> tvOnAccent()
        else -> Color(0xFFD6D8DE)
    }
    Box(contentAlignment = Alignment.CenterStart) {
        Box(
            modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(background)
                .hoverable(source)
                .clickable(interactionSource = source, indication = null, onClick = item.onClick),
            contentAlignment = Alignment.Center,
        ) {
            when {
                item.letter != null -> Text(item.letter, color = tint, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                item.icon != null -> Icon(item.icon, item.label, tint = tint, modifier = Modifier.size(20.dp))
                item.drawable != null -> Icon(painterResource(item.drawable), item.label, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        if (lit || hovered) {
            Text(
                item.label,
                color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                modifier = Modifier
                    // Drawn beside the icon without making the bar any wider.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = 240.dp.roundToPx()))
                        layout(0, 0) { placeable.place(48.dp.roundToPx(), -placeable.height / 2) }
                    }
                    .wrapContentWidth()
                    .background(Color(0xF22A2C33), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** How much of the left side the bar takes. */
internal val TvRailWidth = 62.dp
