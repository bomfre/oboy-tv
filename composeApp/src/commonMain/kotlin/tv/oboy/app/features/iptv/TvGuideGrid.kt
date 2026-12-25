package tv.oboy.app.features.iptv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.oboy.app.core.tv.RemoteHighlight
import tv.oboy.app.core.tv.TvEdge
import tv.oboy.app.core.tv.returnFocus
import tv.oboy.app.core.tv.TvFocusColor
import tv.oboy.app.core.tv.TvPanel
import tv.oboy.app.core.tv.tvClock
import tv.oboy.app.core.tv.tvDate
import tv.oboy.app.core.tv.tvSkipFocus
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.controls.IconButton
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.servers.ServerRepository

private val LogoColumn = 116.dp
private val GuideRow = 44.dp
private const val SPAN = 7 * TvGuideLogic.HALF_HOUR
private const val AHEAD = 24 * 3600L
private const val HOLD_MS = 550L

/**
 * The guide as one thing for the remote: the arrows move a highlight kept here instead of from box to box,
 * so a film that starts hours ago or a channel without a guide can never trap or lose it.
 */
@Composable
internal fun TvGuideGrid(
    channels: List<LiveChannel>,
    programmes: SnapshotStateMap<String, List<LiveProgramme>>,
    favourites: Set<String>,
    now: Long,
    onHighlight: (TvLiveInfo) -> Unit,
    onPlay: (LiveChannel) -> Unit,
    onMenu: (LiveChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.oboy
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val requester = remember { FocusRequester() }
    // Back from a channel that was started here: on the guide again, not on the buttons above it.
    var started by rememberSaveable { mutableStateOf(false) }
    var returning by remember { mutableStateOf(started) }
    LaunchedEffect(returning) {
        if (returning) returnFocus(requester) { focused }
        returning = false
        started = false
    }
    val play: (LiveChannel) -> Unit = { ch -> started = true; onPlay(ch) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val reminders by ProgrammeReminders.list.collectAsState()
    val firstView = TvGuideLogic.halfHour(now)
    var row by rememberSaveable { mutableStateOf(0) }
    /** Null while on what is on now, which moves on by itself. */
    var pickedTime by remember { mutableStateOf<Long?>(null) }
    var pickedView by remember { mutableStateOf<Long?>(null) }
    var hover by remember { mutableStateOf<TvLiveInfo?>(null) }

    val at = row.coerceIn(0, channels.lastIndex)
    val viewStart = pickedView ?: firstView
    fun earliest(ch: LiveChannel) = if (canReplay(ch)) firstView - minOf(ch.catchupDays, 1) * AHEAD else firstView
    fun slotsOf(ch: LiveChannel) = TvGuideLogic.slots(programmes[ch.id].orEmpty(), earliest(ch), firstView + AHEAD)
    val slots = remember(channels[at].id, programmes[channels[at].id], firstView) { slotsOf(channels[at]) }
    val cursor = pickedTime ?: now
    val slot = TvGuideLogic.slotAt(slots, cursor)

    LaunchedEffect(channels.firstOrNull()?.id, channels.size) { if (row > channels.lastIndex) row = 0 }
    LaunchedEffect(channels[at], slot, hover) { onHighlight(hover ?: TvLiveInfo(channels[at], slot?.programme)) }
    // The highlighted channel stays third from the top, so what comes next is always in sight.
    LaunchedEffect(at) {
        val top = (at - 2).coerceAtLeast(0)
        if (kotlin.math.abs(listState.firstVisibleItemIndex - top) > 6) listState.scrollToItem(top) else listState.animateScrollToItem(top)
    }

    fun moveTime(delta: Int): Boolean {
        val next = TvGuideLogic.move(slots, cursor, delta, now) ?: return false
        pickedTime = next.takeIf { it != now }
        TvGuideLogic.slotAt(slots, next)?.let { target ->
            val view = TvGuideLogic.viewStart(target, next, viewStart, SPAN, earliest(channels[at]))
            pickedView = view.takeIf { it != firstView }
        }
        return true
    }
    fun moveRow(delta: Int): Boolean {
        val next = at + delta
        if (next !in channels.indices) return delta > 0
        row = next
        // A channel that can't replay has nothing before now.
        val first = earliest(channels[next])
        if (viewStart < first) pickedView = null
        if (cursor < first) pickedTime = null
        return true
    }
    fun use(ch: LiveChannel, p: LiveProgramme?) {
        when {
            p == null || p.isOn(now) -> play(ch)
            p.startSec > now -> {
                val set = ProgrammeReminders.toggle(ch, p)
                OboyToastController.show(if (set) "Reminder set: ${p.title} at ${tvClock(p.startSec)}" else "Reminder removed", 2500L)
            }
            canReplay(ch) && (p.hasArchive || now - p.startSec < ch.catchupDays * AHEAD) -> play(ch.copy(catchup = p, alternatives = emptyList()))
            else -> OboyToastController.show("This programme can't be replayed.", 2000L)
        }
    }

    var hold by remember { mutableStateOf<Job?>(null) }
    BoxWithConstraints(modifier) {
        val timeline = maxWidth - LogoColumn - TvEdge
        val perSecond = with(LocalDensity.current) { timeline.toPx() } / SPAN
        fun width(seconds: Long) = timeline * (seconds.toFloat() / SPAN)
        val shownStart by animateFloatAsState((viewStart - firstView).toFloat(), tween(180), label = "guideTime")
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.width(LogoColumn).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (tvDate(viewStart) == tvDate(now)) "Today" else tvDate(viewStart), Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = tokens.colors.textPrimary, maxLines = 1,
                    )
                    if (!RemoteHighlight.visible) {
                        // For the mouse: earlier and later.
                        IconButton({ pickedView = (viewStart - 2 * TvGuideLogic.HALF_HOUR).coerceAtLeast(firstView).takeIf { it != firstView } }, Modifier.size(24.dp).tvSkipFocus()) {
                            Icon(Icons.Rounded.ChevronLeft, "Earlier", tint = tokens.colors.textSecondary)
                        }
                        IconButton({ pickedView = (viewStart + 2 * TvGuideLogic.HALF_HOUR).coerceAtMost(firstView + AHEAD - SPAN) }, Modifier.size(24.dp).tvSkipFocus()) {
                            Icon(Icons.Rounded.ChevronRight, "Later", tint = tokens.colors.textSecondary)
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                    for (i in -1..(SPAN / TvGuideLogic.HALF_HOUR).toInt()) {
                        val t = viewStart + i * TvGuideLogic.HALF_HOUR
                        // The time now takes the place of a label it would cover.
                        if (kotlin.math.abs(t - now) < 9 * 60) continue
                        Text(
                            tvClock(t), style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted, maxLines = 1,
                            modifier = Modifier.align(Alignment.CenterStart).offset { IntOffset(((t - firstView - shownStart) * perSecond).toInt() + 8.dp.roundToPx(), 0) },
                        )
                    }
                    if (now >= viewStart && now < viewStart + SPAN) {
                        Text(
                            tvClock(now), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                            modifier = Modifier.align(Alignment.CenterStart)
                                .offset { IntOffset(((now - firstView - shownStart) * perSecond).toInt(), 0) }
                                .background(Color(0xFFE5484D), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 2.dp, bottom = GuideRow * 3),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .focusRequester(requester)
                    .onKeyEvent { event ->
                        val down = event.type == KeyEventType.KeyDown
                        if (down) returning = false
                        when (event.key) {
                            Key.DirectionUp -> if (down) moveRow(-1) else false
                            Key.DirectionDown -> if (down) moveRow(1) else false
                            Key.DirectionLeft -> if (down) moveTime(-1) else false
                            Key.DirectionRight -> { if (down) moveTime(1); true }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> {
                                if (down && hold == null) {
                                    hold = scope.launch { delay(HOLD_MS); onMenu(channels[at]) }
                                } else if (!down) {
                                    // Let go before the menu opened: a normal press.
                                    val press = hold?.isActive == true
                                    hold?.cancel()
                                    hold = null
                                    if (press) use(channels[at], slot?.programme)
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    .semantics { contentDescription = "TV guide: ${channels[at].name}, ${slot?.programme?.title ?: "no guide"}" }
                    .focusable(interactionSource = source),
            ) {
                itemsIndexed(channels, key = { i, c -> "$i|${c.id}" }) { index, ch ->
                    LoadGuide(ch, programmes)
                    val mine = index == at
                    val list = remember(ch.id, programmes[ch.id], firstView) { slotsOf(ch) }
                    val showRing = mine && focused && RemoteHighlight.visible
                    Row(Modifier.fillMaxWidth().height(GuideRow), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.width(LogoColumn - 8.dp).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                                .background(if (showRing) tokens.colors.accent.copy(alpha = 0.20f) else Color.Transparent)
                                .pointerInput(ch) { detectTapGestures(onTap = { onPlay(ch) }, onLongPress = { onMenu(ch) }) }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChannelLogo(ch, Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp))
                            Box(Modifier.width(18.dp), contentAlignment = Alignment.CenterEnd) {
                                if (LiveTvRepository.favouriteKey(ch) in favourites) Icon(Icons.Rounded.Star, null, tint = tokens.colors.accent, modifier = Modifier.size(13.dp))
                            }
                        }
                        Box(Modifier.padding(start = 8.dp).weight(1f).fillMaxHeight().clipToBounds()) {
                            // One screen more on each side, so boxes are there while the timeline slides.
                            list.filter { it.endSec > viewStart - SPAN / 2 && it.startSec < viewStart + SPAN * 3 / 2 }.forEach { s ->
                                GuideBox(
                                    s, now, selected = showRing && s == slot,
                                    reminded = s.programme != null && reminders.any { it.channelKey == ch.key && it.startSec == s.programme.startSec },
                                    replayable = s.programme != null && s.endSec <= now && canReplay(ch),
                                    hiddenStart = width((viewStart - s.startSec).coerceIn(0L, s.endSec - s.startSec)),
                                    onHover = { inside ->
                                        val here = TvLiveInfo(ch, s.programme)
                                        if (inside && !RemoteHighlight.visible) hover = here else if (hover == here) hover = null
                                    },
                                    modifier = Modifier
                                        .offset { IntOffset(((s.startSec - firstView - shownStart) * perSecond).toInt(), 0) }
                                        .width(width(s.endSec - s.startSec)).fillMaxHeight()
                                        .pointerInput(ch, s) {
                                            detectTapGestures(
                                                onTap = { row = index; pickedTime = s.startSec.takeIf { s.programme?.isOn(now) != true }; use(ch, s.programme) },
                                                onLongPress = { onMenu(ch) },
                                            )
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(RemoteHighlight.visible) { if (RemoteHighlight.visible) hover = null }
}

private fun canReplay(ch: LiveChannel): Boolean =
    ch.catchupDays > 0 && ServerRepository.connection(ch.connectionId)?.providerId == "xtream"

@Composable
private fun GuideBox(
    slot: GuideSlot,
    now: Long,
    selected: Boolean,
    reminded: Boolean,
    replayable: Boolean,
    /** How much of the box is off the left edge: its title starts after that. */
    hiddenStart: androidx.compose.ui.unit.Dp,
    onHover: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val tokens = MaterialTheme.oboy
    val p = slot.programme
    val live = p != null && p.isOn(now)
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    LaunchedEffect(hovered) { onHover(hovered) }
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier.padding(end = 5.dp).clip(shape).hoverable(source)
            .background(
                when {
                    selected -> Color.White.copy(alpha = 0.26f)
                    hovered -> Color.White.copy(alpha = 0.20f)
                    live -> tokens.colors.accent.copy(alpha = 0.20f)
                    p == null -> Color.White.copy(alpha = 0.035f)
                    else -> TvPanel
                },
            )
            .then(if (selected) Modifier.border(2.dp, TvFocusColor, shape) else Modifier),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = hiddenStart).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (reminded) Icon(Icons.Rounded.NotificationsActive, "Reminder set", tint = tokens.colors.accent, modifier = Modifier.size(13.dp))
            if (replayable) Icon(Icons.Rounded.Replay, "Can be replayed", tint = tokens.colors.textMuted, modifier = Modifier.size(13.dp))
            Text(
                p?.title ?: "No guide", style = MaterialTheme.typography.bodySmall, fontWeight = if (live || selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (p == null) tokens.colors.textMuted else tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (live) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(((now - slot.startSec).toFloat() / (slot.endSec - slot.startSec)).coerceIn(0f, 1f)).height(2.dp).background(tokens.colors.accent))
        }
    }
}
