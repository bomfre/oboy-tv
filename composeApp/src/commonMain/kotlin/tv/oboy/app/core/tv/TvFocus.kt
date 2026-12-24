package tv.oboy.app.core.tv

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.Indication
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Screens, overlays and dialogs stacked on top of each other. Only the top one may take the remote's
 * highlight, so a page underneath never pulls it back.
 */
private object TvLayers {
    val stack = mutableStateListOf<Any>()
}

private val LocalTvLayer = staticCompositionLocalOf<Any?> { null }

/** False while a menu beside the page has the highlight, also for keepers further down the page. */
private val LocalTvActive = compositionLocalOf { true }

/**
 * Keeps the remote's highlight inside [content]. Something is always highlighted: when a page opens,
 * or the highlighted item disappears, the highlight goes to the last used item or the first one.
 * Without this Android hands it to the first thing in the window, which used to open the side menu.
 *
 * @param layer true for anything drawn over the rest of the app: the arrows can't leave it.
 * @param active false while something beside [content], like the side menu, has the highlight.
 */
@Composable
fun TvFocusKeeper(
    modifier: Modifier = Modifier,
    layer: Boolean = false,
    active: Boolean = true,
    requester: FocusRequester = remember { FocusRequester() },
    propagateMinConstraints: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!DeviceMode.isTv) {
        Box(modifier, propagateMinConstraints = propagateMinConstraints, content = content)
        return
    }
    val parentLayer = LocalTvLayer.current
    val myLayer = remember(layer, parentLayer) { if (layer) Any() else parentLayer }
    if (layer) {
        DisposableEffect(myLayer) {
            myLayer?.let(TvLayers.stack::add)
            onDispose { myLayer?.let(TvLayers.stack::remove) }
        }
    }
    val mayFocus = (layer || LocalTvActive.current) && active
    var focusInside by remember { mutableStateOf(false) }
    val onTop = TvLayers.stack.lastOrNull() == myLayer
    LaunchedEffect(mayFocus, onTop, focusInside) {
        if (!mayFocus || !onTop || focusInside) return@LaunchedEffect
        withFrameNanos { }
        var wait = 40L
        while (!runCatching { requester.requestFocus() }.getOrDefault(false)) {
            delay(wait)
            wait = (wait * 2).coerceAtMost(1000L)
        }
    }
    Box(
        modifier
            .onFocusChanged { focusInside = it.hasFocus }
            .focusRequester(requester)
            .then(if (layer) Modifier.focusProperties { onExit = { cancelFocusChange() } } else Modifier)
            .focusRestorer()
            .focusGroup(),
        propagateMinConstraints = propagateMinConstraints,
    ) {
        CompositionLocalProvider(LocalTvLayer provides myLayer, LocalTvActive provides mayFocus) { content() }
    }
}

/** Puts the highlight on [content] once when it appears, without keeping it there. */
@Composable
fun TvInitialFocus(content: @Composable () -> Unit) {
    if (!DeviceMode.isTv) {
        content()
        return
    }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(8) {
            withFrameNanos { }
            if (runCatching { requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(60)
        }
    }
    Box(Modifier.focusRequester(requester).focusGroup()) { content() }
}

/**
 * A menu beside a page (the side menu, the Settings list). It can only be highlighted after [open]:
 * moving left from the page's edge opens it, and leaving it closes it again.
 */
class TvSidePane {
    var isOpen by mutableStateOf(false)
        internal set
    internal val requester = FocusRequester()

    /** Moves the highlight to the pane's selected entry. */
    fun open(): Boolean {
        isOpen = true
        val moved = runCatching { requester.requestFocus() }.getOrDefault(false)
        if (!moved) isOpen = false
        return moved
    }

    fun close() {
        isOpen = false
    }
}

/** For the container of a [TvSidePane]. Its entries must be direct clickable descendants. */
fun Modifier.tvSidePane(pane: TvSidePane, onRight: () -> Unit): Modifier =
    if (!DeviceMode.isTv) this
    else this
        .onFocusChanged { if (!it.hasFocus) pane.close() }
        .onKeyEvent { event ->
            // By hand: an open side menu lies over the page, so the nearest item is not the right one.
            if (event.key != Key.DirectionRight || event.type != KeyEventType.KeyDown) return@onKeyEvent false
            onRight()
            true
        }
        .focusProperties {
            onExit = {
                if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) cancelFocusChange()
            }
        }
        .focusGroup()
        .focusProperties { canFocus = pane.isOpen }

/** For the entry of a [TvSidePane] that gets the highlight when the pane opens. */
fun Modifier.tvSidePaneEntry(pane: TvSidePane, selected: Boolean): Modifier =
    if (DeviceMode.isTv && selected) focusRequester(pane.requester) else this

/** For the page beside a pane: Left moves within the page first, then calls [openPane]. */
fun Modifier.tvLeftOpens(focusManager: FocusManager, openPane: () -> Boolean): Modifier =
    if (!DeviceMode.isTv) this
    else onKeyEvent { event ->
        if (event.key != Key.DirectionLeft || event.type != KeyEventType.KeyDown) return@onKeyEvent false
        focusManager.moveFocus(FocusDirection.Left) || openPane()
    }

/** Bright outline around a button, chip or switch while the remote is on it. */
@Composable
fun Modifier.tvFocusRing(source: InteractionSource, shape: Shape): Modifier {
    if (!DeviceMode.isTv) return this
    val focused by source.collectIsFocusedAsState()
    if (!focused) return this
    return drawWithContent {
        drawContent()
        // A small gap keeps the outline visible around a button that is white itself.
        val gap = 3.5.dp.toPx()
        val grown = Size(size.width + gap * 2, size.height + gap * 2)
        translate(-gap, -gap) {
            drawOutline(shape.createOutline(grown, layoutDirection, this), TvFocusColor, style = Stroke(3.dp.toPx()))
        }
    }
}

/** Lifts a poster a little while the remote is on it. */
@Composable
fun Modifier.tvFocusGrow(source: InteractionSource): Modifier {
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "tvFocusGrow")
    return zIndex(if (focused) 1f else 0f).graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Back buttons on screen: the remote has its own Back key, so the highlight skips them. */
fun Modifier.tvSkipFocus(): Modifier = if (DeviceMode.isTv) focusProperties { canFocus = false } else this

/** Brings back the last highlighted item when the remote returns to a list. */
fun Modifier.tvRemembersFocus(): Modifier = if (DeviceMode.isTv) focusRestorer() else this

/** For things that draw no press effect of their own: none elsewhere, the highlight on a TV. */
@Composable
fun tvOnlyIndication(): Indication? = if (DeviceMode.isTv) LocalIndication.current else null
