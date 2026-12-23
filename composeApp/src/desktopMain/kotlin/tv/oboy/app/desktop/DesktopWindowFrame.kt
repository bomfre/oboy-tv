package tv.oboy.app.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import kotlinx.coroutines.delay
import java.awt.Cursor
import java.awt.Frame

private val BarHeight = 36.dp
private val RevealZone = 10.dp

/**
 * The window has no system frame. A slim bar with the title, minimise, maximise and close slides in when
 * the mouse reaches the top edge, and hides again when it leaves. Edges can be dragged to resize.
 */
@Composable
fun FrameWindowScope.DesktopWindowFrame(
    state: WindowState,
    onClose: () -> Unit,
    showBar: Boolean,
    content: @Composable () -> Unit,
) {
    var nearTop by remember { mutableStateOf(false) }
    val barHover = remember { MutableInteractionSource() }
    val barHovered by barHover.collectIsHoveredAsState()
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(nearTop, barHovered) {
        if (nearTop || barHovered) visible = true else { delay(900); visible = false }
    }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            val zone = RevealZone.toPx()
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    when (event.type) {
                        PointerEventType.Move, PointerEventType.Enter ->
                            nearTop = (event.changes.firstOrNull()?.position?.y ?: Float.MAX_VALUE) <= zone
                        PointerEventType.Exit -> nearTop = false
                        else -> Unit
                    }
                }
            }
        },
    ) {
        content()
        if (showBar) {
            AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
                TitleBar(state, onClose, Modifier.hoverable(barHover))
            }
        }
        if (state.placement == WindowPlacement.Floating) ResizeHandles(state)
    }
}

@Composable
private fun FrameWindowScope.TitleBar(state: WindowState, onClose: () -> Unit, modifier: Modifier) {
    val maximized = state.placement == WindowPlacement.Maximized
    fun toggleMaximize() {
        state.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized
    }
    Row(
        modifier.fillMaxWidth().height(BarHeight)
            .background(Brush.verticalGradient(listOf(Color(0xE6000000), Color(0x99000000)))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WindowDraggableArea(Modifier.weight(1f).fillMaxHeight()) {
            Box(
                Modifier.fillMaxSize().pointerInput(maximized) { detectTapGestures(onDoubleTap = { toggleMaximize() }) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("Oboy TV", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.padding(start = 14.dp))
            }
        }
        BarButton(Icons.Rounded.Remove, "Minimise") { window.extendedState = window.extendedState or Frame.ICONIFIED }
        BarButton(if (maximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare, if (maximized) "Restore" else "Maximise") { toggleMaximize() }
        BarButton(Icons.Rounded.Close, "Close", danger = true, onClick = onClose)
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.width(46.dp).fillMaxHeight()
            .hoverable(hover)
            .background(if (hovered) (if (danger) Color(0xFFE81123) else Color(0x33FFFFFF)) else Color.Transparent)
            .pointerInput(onClick) { detectTapGestures(onTap = { onClick() }) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** Right, bottom and corner edges that resize the window. */
@Composable
private fun ResizeHandles(state: WindowState) {
    Box(Modifier.fillMaxSize()) {
        Edge(state, Modifier.align(Alignment.CenterEnd).width(6.dp).fillMaxHeight(), Cursor.E_RESIZE_CURSOR, dx = true, dy = false)
        Edge(state, Modifier.align(Alignment.BottomCenter).height(6.dp).fillMaxWidth(), Cursor.S_RESIZE_CURSOR, dx = false, dy = true)
        Edge(state, Modifier.align(Alignment.BottomEnd).size(14.dp), Cursor.SE_RESIZE_CURSOR, dx = true, dy = true)
    }
}

@Composable
private fun Edge(state: WindowState, modifier: Modifier, cursor: Int, dx: Boolean, dy: Boolean) {
    Spacer(
        modifier.pointerHoverIcon(PointerIcon(Cursor(cursor)))
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    val s = state.size
                    state.size = DpSize(
                        if (dx) (s.width + drag.x.toDp()).coerceAtLeast(360.dp) else s.width,
                        if (dy) (s.height + drag.y.toDp()).coerceAtLeast(220.dp) else s.height,
                    )
                }
            },
    )
}

/** Shrinks the window to a small player in the bottom-right corner, and puts it back afterwards. */
@Composable
fun PictureInPictureWindowEffect(state: WindowState, pip: Boolean) {
    var saved by remember { mutableStateOf<Triple<WindowPlacement, DpSize, WindowPosition>?>(null) }
    LaunchedEffect(pip) {
        if (pip) {
            if (saved == null) saved = Triple(state.placement, state.size, state.position)
            state.placement = WindowPlacement.Floating
            val screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            val size = DpSize(480.dp, 270.dp)
            state.size = size
            state.position = WindowPosition(
                ((screen.x + screen.width) / 1f).dp - size.width - 24.dp,
                ((screen.y + screen.height) / 1f).dp - size.height - 24.dp,
            )
        } else {
            saved?.let { (placement, size, position) ->
                state.placement = WindowPlacement.Floating
                state.size = size
                state.position = position
                state.placement = placement
            }
            saved = null
        }
    }
}
