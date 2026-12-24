package tv.oboy.app.core.ui

import tv.oboy.app.core.tv.tvRemembersFocus
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * On a computer, lets a sideways list move by dragging with the mouse or a touch screen, and with the
 * mouse wheel. Phones already scroll by touch, so there it changes nothing.
 */
expect fun Modifier.dragToScroll(state: ScrollableState): Modifier

/** [horizontalScroll] that can also be dragged on a computer. */
@Composable
fun Modifier.oboyHorizontalScroll(state: ScrollState = rememberScrollState()): Modifier =
    horizontalScroll(state).dragToScroll(state)

/** [LazyRow] that can also be dragged with a mouse or touch screen on a computer. */
@Composable
fun OboyLazyRow(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    horizontalArrangement: Arrangement.Horizontal = if (!reverseLayout) Arrangement.Start else Arrangement.End,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    LazyRow(
        modifier = (if (userScrollEnabled) modifier.dragToScroll(state) else modifier).tvRemembersFocus(),
        state = state,
        contentPadding = contentPadding,
        reverseLayout = reverseLayout,
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = verticalAlignment,
        flingBehavior = flingBehavior,
        userScrollEnabled = userScrollEnabled,
        content = content,
    )
}
