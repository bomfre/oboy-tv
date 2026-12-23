package tv.oboy.app.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

val LocalOboyReorderableListState = staticCompositionLocalOf<ReorderableLazyListState?> { null }

val LocalOboyListItemSpacing = staticCompositionLocalOf<Dp?> { null }

val LocalOboyReorderSession = staticCompositionLocalOf<OboyReorderSession?> { null }

private const val OboyReorderTailSpaceKey = "oboy_reorder_tail_space"

class OboyReorderSession internal constructor(private val listState: LazyListState) {
    var isCompact by mutableStateOf(false)
        private set
    internal var draggedKey: Any? = null
        private set
    internal var tailSpacePx by mutableIntStateOf(0)
        private set
    internal var pendingAnchor by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    internal fun start(key: Any) {
        draggedKey = key
        if (isCompact) return
        val draggedItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
        isCompact = true
        if (draggedItem != null) {
            tailSpacePx = (listState.layoutInfo.viewportEndOffset - draggedItem.offset).coerceAtLeast(0)
            pendingAnchor = draggedItem.index to draggedItem.offset
        }
    }

    internal fun applyPendingAnchor() {
        val (index, offset) = pendingAnchor ?: return
        pendingAnchor = null
        listState.requestScrollToItem(index, -offset)
    }

    internal fun finish() {
        draggedKey = null
        isCompact = false
        tailSpacePx = 0
        pendingAnchor = null
    }
}

@Composable
fun ProvideOboyReorderableList(
    listState: LazyListState,
    onMove: ((fromKey: Any, toKey: Any) -> Boolean)?,
    itemSpacing: Dp,
    scrollThresholdPadding: PaddingValues = PaddingValues(),
    content: @Composable () -> Unit,
) {
    if (onMove == null) {
        content()
        return
    }
    val hapticFeedback = LocalHapticFeedback.current
    val currentOnMove by rememberUpdatedState(onMove)
    val reorderableState = rememberReorderableLazyListState(
        lazyListState = listState,
        scrollThresholdPadding = scrollThresholdPadding,
    ) { from, to ->
        if (currentOnMove(from.key, to.key)) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val session = remember(listState) { OboyReorderSession(listState) }
    LaunchedEffect(reorderableState, session) {
        snapshotFlow { reorderableState.isAnyItemDragging }.collect { dragging ->
            if (dragging || !session.isCompact) return@collect
            val droppedItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == session.draggedKey }
            if (droppedItem != null) {
                listState.requestScrollToItem(droppedItem.index, -droppedItem.offset)
            }
            session.finish()
        }
    }
    if (session.pendingAnchor != null) {
        SideEffect { session.applyPendingAnchor() }
    }
    CompositionLocalProvider(
        LocalOboyReorderableListState provides reorderableState,
        LocalOboyListItemSpacing provides itemSpacing,
        LocalOboyReorderSession provides session,
        content = content,
    )
}

@Composable
fun ReorderableCollectionItemScope.OboyDragHandle(
    contentDescription: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val hapticFeedback = LocalHapticFeedback.current
    IconButton(
        modifier = modifier.draggableHandle(
            onDragStarted = {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            onDragStopped = {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
        ),
        onClick = {},
    ) {
        Icon(
            imageVector = Icons.Rounded.Menu,
            contentDescription = contentDescription,
            tint = tint,
        )
    }
}

@Composable
fun OboyReorderableLazyColumn(
    state: LazyListState,
    onReorder: ((fromKey: Any, toKey: Any) -> Boolean)?,
    itemSpacing: Dp,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    scrollThresholdPadding: PaddingValues = PaddingValues(),
    content: LazyListScope.() -> Unit,
) {
    ProvideOboyReorderableList(
        listState = state,
        onMove = onReorder,
        itemSpacing = itemSpacing,
        scrollThresholdPadding = scrollThresholdPadding,
    ) {
        val tailSpacePx = LocalOboyReorderSession.current?.tailSpacePx ?: 0
        val density = LocalDensity.current
        LazyColumn(
            state = state,
            modifier = modifier,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(itemSpacing),
        ) {
            content()
            if (tailSpacePx > 0) {
                item(key = OboyReorderTailSpaceKey) {
                    Spacer(modifier = Modifier.height(with(density) { tailSpacePx.toDp() }))
                }
            }
        }
    }
}


@Composable
fun LazyItemScope.OboyReorderableItem(
    key: Any,
    enabled: Boolean = true,
    compactOnDrag: Boolean = true,
    content: @Composable (dragHandleScope: ReorderableCollectionItemScope?, isDragging: Boolean) -> Unit,
) {
    val reorderableState = LocalOboyReorderableListState.current
    val session = LocalOboyReorderSession.current
    if (reorderableState == null) {
        content(null, false)
        return
    }
    ReorderableItem(reorderableState, key = key, enabled = enabled) { isDragging ->
        if (isDragging && compactOnDrag && session != null) {
            LaunchedEffect(Unit) {
                if (reorderableState.isAnyItemDragging) session.start(key)
            }
        }
        content(this, isDragging)
    }
}
