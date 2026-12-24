package tv.oboy.app.core.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

actual fun Modifier.dragToScroll(state: ScrollableState): Modifier = this
    .pointerInput(state) {
        detectHorizontalDragGestures { change, dragAmount ->
            change.consume()
            state.dispatchRawDelta(-dragAmount)
        }
    }
    .pointerInput(state) {
        // Sideways wheel or touchpad swipes (and Shift + wheel) move the row. The plain up/down
        // wheel is left alone so it always scrolls the page.
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.type != PointerEventType.Scroll) continue
                val change = event.changes.firstOrNull() ?: continue
                if (change.isConsumed) continue
                val delta = change.scrollDelta
                if (kotlin.math.abs(delta.x) <= kotlin.math.abs(delta.y)) continue
                val amount = delta.x
                if (amount == 0f) continue
                val forward = amount > 0
                if ((forward && !state.canScrollForward) || (!forward && !state.canScrollBackward)) continue
                state.dispatchRawDelta(amount * 64f)
                change.consume()
            }
        }
    }
