package tv.oboy.app.core.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.core.ui.oboy
import kotlin.time.Clock
import kotlin.time.Instant

/** Space between the edge of the screen and what is on it, on every page of the TV interface. */
internal val TvEdge = 24.dp

/** Quiet panels and buttons: the same light wash on every theme. */
internal val TvPanel = Color.White.copy(alpha = 0.08f)

@Composable
internal fun tvOnAccent(): Color =
    if (MaterialTheme.oboy.colors.accent.luminance() > 0.5f) Color(0xFF111111) else Color.White

internal fun tvClock(epochSec: Long): String {
    val t = Instant.fromEpochSeconds(epochSec).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

/** "Mon 21 Dec" for the day [epochSec] falls on. */
internal fun tvDate(epochSec: Long): String {
    val d = Instant.fromEpochSeconds(epochSec).toLocalDateTime(TimeZone.currentSystemDefault()).date
    fun short(name: String) = name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "${short(d.dayOfWeek.name)} ${d.day} ${short(d.month.name)}"
}

/** The time now, kept up to date while it is shown. */
@Composable
internal fun rememberNowSec(everyMs: Long = 15_000L): State<Long> = produceState(Clock.System.now().epochSeconds) {
    while (true) {
        value = Clock.System.now().epochSeconds
        delay(everyMs)
    }
}

/**
 * A card for a remote, a controller or a mouse: it grows and gets a bright outline while it is highlighted.
 * [onHighlight] runs when the highlight or the mouse arrives, so a panel beside it can follow.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.tvCard(
    radius: Dp = 12.dp,
    grow: Float = 1.05f,
    onLongClick: (() -> Unit)? = null,
    onHighlight: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val lit = focused && RemoteHighlight.visible
    val scale by animateFloatAsState(if (lit) grow else 1f, label = "tvCard")
    val accent = MaterialTheme.oboy.colors.accent
    val follow by rememberUpdatedState(onHighlight)
    // Cards that scroll under a resting mouse don't count while the arrow keys are in use.
    val pointed = hovered && !RemoteHighlight.visible
    LaunchedEffect(lit, pointed) { if (lit || pointed) follow?.invoke() }
    this
        .zIndex(if (lit) 1f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (lit) {
                val r = radius.toPx()
                // A soft glow in the app's colour around a white line.
                for (step in 3 downTo 1) {
                    val grown = step * 2.dp.toPx()
                    drawRoundRect(
                        accent.copy(alpha = 0.14f), Offset(-grown, -grown), Size(size.width + grown * 2, size.height + grown * 2),
                        CornerRadius(r + grown), style = Stroke(2.dp.toPx()),
                    )
                }
                drawRoundRect(TvFocusColor, cornerRadius = CornerRadius(r), style = Stroke(2.5.dp.toPx()))
            } else if (hovered && !RemoteHighlight.visible) {
                drawRoundRect(Color.White.copy(alpha = 0.6f), cornerRadius = CornerRadius(radius.toPx()), style = Stroke(1.5.dp.toPx()))
            }
        }
        .clip(RoundedCornerShape(radius))
        .hoverable(source)
        .combinedClickable(interactionSource = source, indication = null, onLongClick = onLongClick, onClick = onClick)
}

/**
 * A round button of the bar at the top. It shows its name while it is chosen or highlighted, and only its
 * icon otherwise, so many fit in one line. Without an icon it always shows the name.
 */
@Composable
internal fun TvPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    /** Keeps the name on screen too when it isn't chosen. */
    named: Boolean = icon == null,
    onLongClick: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.oboy
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val lit = focused && RemoteHighlight.visible
    val background = when {
        lit -> TvFocusColor
        selected -> tokens.colors.accent
        hovered -> Color.White.copy(alpha = 0.18f)
        else -> TvPanel
    }
    val content = when {
        lit -> Color(0xFF111111)
        selected -> tvOnAccent()
        else -> tokens.colors.textPrimary
    }
    val showName = named || selected || lit || hovered
    @OptIn(ExperimentalFoundationApi::class)
    Row(
        modifier
            .height(32.dp)
            // The accent can be white too, so the ring tells the highlight from the chosen one.
            .tvFocusRing(source, CircleShape)
            .clip(CircleShape)
            .background(background)
            .hoverable(source)
            .combinedClickable(interactionSource = source, indication = null, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = if (showName) 13.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(16.dp))
        if (showName) {
            if (icon != null) Spacer(Modifier.width(7.dp))
            Text(
                label, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The time at the end of the bar. */
@Composable
internal fun TvClockText(modifier: Modifier = Modifier) {
    val now by rememberNowSec()
    Text(
        tvClock(now), modifier, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.oboy.colors.textSecondary, maxLines = 1,
    )
}

@Composable
internal fun TvRowTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.oboy.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** What OK and holding OK do on this page, along the bottom. Hidden while a mouse is used. */
@Composable
internal fun TvKeyHint(text: String, modifier: Modifier = Modifier) {
    if (!RemoteHighlight.visible) return
    Text(
        text, modifier, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.oboy.colors.textMuted,
    )
}

/** The app's own font in every text size, also the ones the theme leaves to the device. */
@Composable
internal fun TvType(content: @Composable () -> Unit) {
    val now = MaterialTheme.typography
    val family = now.bodyLarge.fontFamily
    val all = remember(now, family) {
        now.copy(
            displayMedium = now.displayMedium.copy(fontFamily = family), displaySmall = now.displaySmall.copy(fontFamily = family),
            headlineMedium = now.headlineMedium.copy(fontFamily = family), headlineSmall = now.headlineSmall.copy(fontFamily = family),
            titleSmall = now.titleSmall.copy(fontFamily = family), bodySmall = now.bodySmall.copy(fontFamily = family),
            labelSmall = now.labelSmall.copy(fontFamily = family),
        )
    }
    // MaterialTheme brings its own press effect, which would replace the remote's highlight.
    val highlight = LocalIndication.current
    MaterialTheme(typography = all) { CompositionLocalProvider(LocalIndication provides highlight, content = content) }
}
