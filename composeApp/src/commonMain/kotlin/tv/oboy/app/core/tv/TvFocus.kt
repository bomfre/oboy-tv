package tv.oboy.app.core.tv

import kotlinx.coroutines.launch
import tv.oboy.app.features.player.PlayerKeyBridge
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.ScrollableState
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.saveable.rememberSaveable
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
 * @param remembers whether coming back lands on the item used last. Not for a container of several
 *   pages, where that item can be on a page that is no longer shown.
 * @param first the item inside to start on, when it is not the first one on the page.
 * @param settles for a page that fills in from the top as it loads: the first time it opens, the
 * highlight stays on the topmost item until a key is pressed.
 * @param active false while something beside [content], like the side menu, has the highlight.
 */
@Composable
fun TvFocusKeeper(
    modifier: Modifier = Modifier,
    layer: Boolean = false,
    active: Boolean = true,
    requester: FocusRequester = remember { FocusRequester() },
    propagateMinConstraints: Boolean = false,
    remembers: Boolean = true,
    first: FocusRequester? = null,
    settles: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    // One place for the content whether or not a remote is used, so switching to the TV interface on a
    // computer keeps the page that is open.
    val on = DeviceMode.usesRemote
    val parentLayer = LocalTvLayer.current
    val myLayer = remember(layer, parentLayer) { if (layer) Any() else parentLayer }
    if (on && layer) {
        DisposableEffect(myLayer) {
            myLayer?.let(TvLayers.stack::add)
            onDispose { myLayer?.let(TvLayers.stack::remove) }
        }
    }
    val mayFocus = (layer || LocalTvActive.current) && active
    var focusInside by remember { mutableStateOf(false) }
    val onTop = TvLayers.stack.lastOrNull() == myLayer
    if (on) LaunchedEffect(mayFocus, onTop, focusInside) {
        if (!mayFocus || !onTop || focusInside) return@LaunchedEffect
        // Lists put their items in place a frame after the page itself.
        repeat(2) { withFrameNanos { } }
        var wait = 40L
        // Until something in here really has it: a request can succeed on an item that is just leaving.
        while (true) {
            withFrameNanos { }
            // Down picks the topmost item; plain focus would pick the leftmost one, even far down the page.
            if (first == null || !runCatching { first.requestFocus() }.getOrDefault(false)) runCatching { requester.requestFocus(FocusDirection.Down) }
            delay(wait)
            wait = (wait * 2).coerceAtMost(1000L)
        }
    }
    var settled by if (on) rememberSaveable { mutableStateOf(!settles) } else remember { mutableStateOf(true) }
    if (on) LaunchedEffect(mayFocus, onTop, settled) {
        if (settled || !mayFocus || !onTop) return@LaunchedEffect
        repeat(SETTLE_CHECKS) {
            delay(SETTLE_EVERY_MS)
            if (focusInside) runCatching { requester.requestFocus(FocusDirection.Down) }
        }
        settled = true
    }
    Box(
        if (!on) modifier else modifier
            .then(if (parentLayer == null || layer) Modifier.desktopArrows() else Modifier)
            .onPreviewKeyEvent { settled = true; false }
            .onFocusChanged { focusInside = it.hasFocus }
            .focusRequester(requester)
            .then(if (layer) Modifier.focusProperties { onExit = { cancelFocusChange() } } else Modifier)
            .then(if (remembers) Modifier.focusRestorer() else Modifier)
            .focusGroup(),
        propagateMinConstraints = propagateMinConstraints,
    ) {
        CompositionLocalProvider(LocalTvLayer provides myLayer, LocalTvActive provides mayFocus) { content() }
    }
}

/** Puts the highlight on [content] once when it appears, without keeping it there. */
@Composable
fun TvInitialFocus(content: @Composable () -> Unit) {
    if (!DeviceMode.usesRemote) {
        content()
        return
    }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(8) {
            withFrameNanos { }
            if (runCatching { requester.requestFocus(FocusDirection.Down) }.getOrDefault(false)) return@LaunchedEffect
            delay(60)
        }
    }
    Box(Modifier.desktopArrows().focusRequester(requester).focusGroup()) { content() }
}

/** Whether the highlight shows on a computer: from the first arrow key until the mouse moves. */
object RemoteHighlight {
    var onDesktop by mutableStateOf(false)
        private set
    val visible: Boolean get() = DeviceMode.isTv || onDesktop
    fun keyUsed() { if (DeviceMode.remoteOnDesktop) onDesktop = true }
    fun mouseUsed() { onDesktop = false }
}

/** Android moves the highlight with the arrows by itself; on a computer only Tab does, so it is done here. */
@Composable
private fun Modifier.desktopArrows(): Modifier {
    if (!PlayerKeyBridge.desktop) return this
    val focusManager = LocalFocusManager.current
    val input = LocalInputModeManager.current
    // After a click Compose hides what is highlighted until it is told that keys are used again.
    return onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && input.inputMode != InputMode.Keyboard) input.requestInputMode(InputMode.Keyboard)
        false
    }.onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
        val direction = when (event.key) {
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            else -> return@onKeyEvent false
        }
        focusManager.moveFocus(direction)
    }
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
        opening = true
        val moved = runCatching { requester.requestFocus(FocusDirection.Down) }.getOrDefault(false)
        opening = false
        if (!moved) isOpen = false
        return moved
    }

    fun close() {
        isOpen = false
    }

    internal companion object {
        /** True while [open] moves the highlight, so that a pane it comes from lets it go. */
        var opening = false
    }
}

/** For the container of a [TvSidePane]. Its entries must be direct clickable descendants. */
fun Modifier.tvSidePane(pane: TvSidePane, onRight: () -> Unit): Modifier =
    if (!DeviceMode.usesRemote) this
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
                // Up and Down stay in the pane. Opening another pane also asks for its topmost entry with Down.
                val upOrDown = requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down
                if (upOrDown && !TvSidePane.opening) cancelFocusChange()
            }
        }
        .focusGroup()
        .focusProperties { if (!pane.isOpen) canFocus = false }

/** For every entry of a [TvSidePane]; the [selected] one gets the highlight when the pane opens. */
fun Modifier.tvSidePaneEntry(pane: TvSidePane, selected: Boolean): Modifier =
    if (!DeviceMode.usesRemote) this
    else this
        .then(if (selected) Modifier.focusRequester(pane.requester) else Modifier)
        // Set here too: a scrolling column in between hides the pane's own setting from its entries.
        .focusProperties { if (!pane.isOpen) canFocus = false }

/** For the page beside a pane: Left moves within the page first, then calls [openPane]. */
fun Modifier.tvLeftOpens(focusManager: FocusManager, openPane: () -> Boolean): Modifier =
    if (!DeviceMode.usesRemote) this
    else onKeyEvent { event ->
        if (event.key != Key.DirectionLeft || event.type != KeyEventType.KeyDown) return@onKeyEvent false
        focusManager.moveFocus(FocusDirection.Left) || openPane()
    }

/**
 * Puts the highlight back on what it was on before another page covered this one. Android moves it once
 * more as that page goes away, so this only ends when the highlight has stayed there for a while.
 */
suspend fun returnFocus(to: FocusRequester, isThere: () -> Boolean) {
    var steady = 0
    repeat(RETURN_CHECKS) {
        withFrameNanos { }
        if (isThere()) {
            if (++steady >= RETURN_STEADY) return
        } else {
            steady = 0
            runCatching { to.requestFocus() }
        }
        delay(RETURN_EVERY_MS)
    }
}

private const val RETURN_CHECKS = 50
private const val RETURN_STEADY = 10
private const val RETURN_EVERY_MS = 80L

/** For a row of cards: Right on the last one stays there instead of jumping to something above or below. */
fun Modifier.tvRowEnds(): Modifier =
    if (!DeviceMode.usesRemote) this
    else focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }

/** Bright outline around a button, chip or switch while the remote is on it. */
@Composable
fun Modifier.tvFocusRing(source: InteractionSource, shape: Shape): Modifier {
    if (!DeviceMode.usesRemote) return this
    val focused by source.collectIsFocusedAsState()
    if (!focused || !RemoteHighlight.visible) return this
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
    val scale by animateFloatAsState(if (focused && RemoteHighlight.visible) 1.07f else 1f, label = "tvFocusGrow")
    return zIndex(if (focused) 1f else 0f).graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Back buttons on screen: the remote has its own Back key, so the highlight skips them. */
fun Modifier.tvSkipFocus(): Modifier = if (DeviceMode.usesRemote) focusProperties { canFocus = false } else this

/** Brings back the last highlighted item when the remote returns to a list. */
fun Modifier.tvRemembersFocus(): Modifier = if (DeviceMode.usesRemote) focusRestorer() else this

/** How to open the extra options of something: "Hold OK on" with a remote, "Long-press" elsewhere. */
val holdHint: String get() = if (DeviceMode.usesRemote) "Hold OK on" else "Long-press"

/**
 * For a sheet or page of plain text: Up and Down scroll it once there is nothing more to highlight
 * that way. [alone] is true when nothing in it can be highlighted at all; then scrolling comes first.
 */
@Composable
fun Modifier.tvScrollKeys(state: ScrollableState, alone: Boolean): Modifier {
    if (!DeviceMode.usesRemote) return this
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    return onKeyEvent { event ->
        val direction = when (event.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            else -> return@onKeyEvent false
        }
        // Text is read to its end before the highlight leaves for the buttons.
        val more = alone && if (direction == FocusDirection.Down) state.canScrollForward else state.canScrollBackward
        if (event.type == KeyEventType.KeyDown && (more || !focusManager.moveFocus(direction))) {
            scope.launch { state.animateScrollBy(if (direction == FocusDirection.Down) 320f else -320f) }
        }
        true
    }.focusable(alone)
}

/** For a dialog with one long text and a button: Up and Down scroll the text, the highlight stays put. */
@Composable
fun Modifier.tvArrowsScroll(state: ScrollableState): Modifier {
    if (!DeviceMode.usesRemote) return this
    val scope = rememberCoroutineScope()
    return onPreviewKeyEvent { event ->
        val by = when (event.key) {
            Key.DirectionUp -> -240f
            Key.DirectionDown -> 240f
            else -> return@onPreviewKeyEvent false
        }
        if (event.type == KeyEventType.KeyDown) scope.launch { state.animateScrollBy(by) }
        true
    }
}

/** For things that draw no press effect of their own: none elsewhere, the highlight on a TV. */
@Composable
fun tvOnlyIndication(): Indication? = if (DeviceMode.usesRemote) LocalIndication.current else null

private const val SETTLE_EVERY_MS = 300L
private const val SETTLE_CHECKS = 50
