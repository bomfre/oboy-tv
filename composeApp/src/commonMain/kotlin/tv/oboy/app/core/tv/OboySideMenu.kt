package tv.oboy.app.core.tv

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import tv.oboy.app.core.ui.oboy

val SideMenuCollapsedWidth: Dp = 76.dp
private val SideMenuExpandedWidth: Dp = 224.dp

class SideMenuItem(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val drawable: DrawableResource? = null,
    /** Shown instead of an icon: the first letter of a profile. */
    val letter: String? = null,
)

/**
 * Oboy TV's side menu for wide screens and TVs. It stays slim with icons only and opens to show
 * names while the mouse is over it or the remote's focus is inside it.
 */
@Composable
fun OboySideMenu(
    items: List<SideMenuItem>,
    footer: List<SideMenuItem> = emptyList(),
    modifier: Modifier = Modifier,
    /** Freboy TV style: a fixed rail of icons with the app badge on top; it never opens over the page. */
    pinned: Boolean = false,
    /** On a TV: opens only when the remote moves left out of the page. */
    pane: TvSidePane = remember { TvSidePane() },
    onRight: () -> Unit = {},
) {
    val tokens = MaterialTheme.oboy
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    var focusInside by remember { mutableStateOf(false) }
    val expanded = !pinned && (hovered || focusInside)
    val hasSelection = (items + footer).any { it.selected }
    val width by animateDpAsState(if (expanded) SideMenuExpandedWidth else SideMenuCollapsedWidth, label = "sideMenu")
    val background = tokens.colors.background.let { if (it.alpha < 0.5f) Color(0xFF0B0E18) else it }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(width)
            .background(
                Brush.horizontalGradient(
                    if (pinned && tv.oboy.app.core.ui.LocalThemeStyle.current != tv.oboy.app.core.ui.ThemeStyle.STANDARD) {
                        // Glass themes: a frosted pane rather than a solid strip.
                        listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.06f))
                    } else if (pinned) {
                        listOf(background, background)
                    } else if (expanded) {
                        // Solid, or the page's own list shows through the names.
                        listOf(background.copy(alpha = 1f), background.copy(alpha = 1f))
                    } else {
                        listOf(background.copy(alpha = 0.92f), background.copy(alpha = 0.6f))
                    },
                ),
            )
            .hoverable(hoverSource)
            .onFocusChanged { focusInside = it.hasFocus }
            .then(if (DeviceMode.isTv) Modifier.tvSidePane(pane, onRight) else Modifier.focusGroup())
            .padding(vertical = 24.dp, horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (pinned) {
            Box(
                Modifier.fillMaxWidth().height(52.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tokens.colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("O", color = if (tokens.colors.accent.luminance() > 0.5f) Color.Black else Color.White, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
        } else {
            Spacer(Modifier.height(if (DeviceMode.isTv) 8.dp else 40.dp))
        }
        // Scrolls on short screens, such as a phone held sideways; the profile stays in reach below.
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.forEachIndexed { index, item ->
                SideMenuEntry(item, expanded, Modifier.tvSidePaneEntry(pane, item.selected || (!hasSelection && index == 0)))
            }
        }
        footer.forEach { SideMenuEntry(it, expanded, Modifier.tvSidePaneEntry(pane, it.selected)) }
    }
}

@Composable
private fun SideMenuEntry(item: SideMenuItem, expanded: Boolean, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.oboy
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val accent = tokens.colors.accent
    val bg = when {
        focused -> TvFocusColor
        item.selected -> accent.copy(alpha = 0.22f)
        hovered -> Color.White.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    val fg = when {
        // Dark on the white highlight; white on a white accent could not be read.
        focused -> Color(0xFF111111)
        item.selected -> accent
        else -> tokens.colors.textSecondary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (DeviceMode.isTv) 46.dp else 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = item.onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when {
                item.icon != null -> Icon(item.icon, contentDescription = item.label, tint = fg, modifier = Modifier.size(24.dp))
                item.drawable != null -> Icon(painterResource(item.drawable), contentDescription = item.label, tint = fg, modifier = Modifier.size(24.dp))
            }
        }
        AnimatedVisibility(visible = expanded, enter = fadeIn(), exit = fadeOut()) {
            Text(
                text = item.label,
                color = fg,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (item.selected || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}
