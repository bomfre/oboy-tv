package tv.oboy.app.features.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.compose_settings_page_continue_watching
import oboy.composeapp.generated.resources.upcoming_section_title
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.core.tv.RemoteHighlight
import tv.oboy.app.core.tv.TvBringIntoView
import tv.oboy.app.core.tv.TvClockText
import tv.oboy.app.core.tv.TvEdge
import tv.oboy.app.core.tv.returnFocus
import tv.oboy.app.core.tv.tvRowEnds
import tv.oboy.app.core.tv.TvPanel
import tv.oboy.app.core.tv.TvRailWidth
import tv.oboy.app.core.tv.TvRowTitle
import tv.oboy.app.core.tv.tvCard
import tv.oboy.app.core.tv.tvInterfaceOptions
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.collection.Collection
import tv.oboy.app.features.collection.CollectionFolder
import tv.oboy.app.features.home.components.CollectionCardRemoteImage
import tv.oboy.app.features.home.components.HomeHeroMetaRows
import tv.oboy.app.features.iptv.ChannelLogo
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveGuide
import tv.oboy.app.features.iptv.LiveProgramme
import tv.oboy.app.features.iptv.LiveTvPlayback
import tv.oboy.app.features.sports.EventSheet
import tv.oboy.app.features.sports.MatchArt
import tv.oboy.app.features.sports.MatchState
import tv.oboy.app.features.sports.SportEvent
import tv.oboy.app.features.sports.SportsRepository
import tv.oboy.app.features.sports.sideColor
import tv.oboy.app.features.sports.statusText
import tv.oboy.app.features.watchprogress.ContinueWatchingItem
import tv.oboy.app.features.watchprogress.continueWatchingItemKey

/** One row of Home in the TV interface. */
internal sealed interface TvHomeRow {
    val key: String

    data class Watching(override val key: String, val items: List<ContinueWatchingItem>, val upcoming: Boolean) : TvHomeRow
    data class Titles(override val key: String, val section: HomeCatalogSection, val items: List<MetaPreview>, val more: Boolean) : TvHomeRow
    data class Folders(override val key: String, val collection: Collection) : TvHomeRow
    data class Channels(override val key: String, val items: List<LiveChannel>) : TvHomeRow
    data class Games(override val key: String, val items: List<SportEvent>) : TvHomeRow
}

/** What the top half of Home tells about the highlighted card. */
private data class TvHero(
    val key: String,
    val title: String,
    /** A film or series: its details are looked up once the highlight rests on it. */
    val meta: MetaPreview? = null,
    val logo: String? = null,
    val picture: String? = null,
    val line: String? = null,
    val text: String? = null,
    /** The colours behind it where there is no picture: a game's two teams. */
    val colours: Pair<Color, Color>? = null,
)

/**
 * Home of the TV interface: the highlighted title fills the screen, with what it is about at the top left
 * and one row of posters at a time under it. The row with the highlight always moves to the same place.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvHome(
    rows: List<TvHomeRow>,
    loading: Boolean,
    filter: HomeFilter,
    sportsFirst: Boolean,
    listState: LazyListState,
    animateGifs: Boolean,
    isWatched: (MetaPreview) -> Boolean,
    onTitle: (MetaPreview) -> Unit,
    onTitleHold: (MetaPreview) -> Unit,
    onWatching: (ContinueWatchingItem) -> Unit,
    onWatchingHold: (ContinueWatchingItem) -> Unit,
    onViewAll: (HomeCatalogSection) -> Unit,
    onFolder: (collectionId: String, folderId: String) -> Unit,
) {
    val options = tvInterfaceOptions()
    val channels = rememberLiveNowChannels((filter as? HomeFilter.Source)?.connectionId)
    val games = rememberHomeGames()
    val all = remember(rows, channels, games, filter, sportsFirst) {
        buildList {
            val watching = rows.filterIsInstance<TvHomeRow.Watching>()
            val sports = TvHomeRow.Games("home_games", games).takeIf { games.isNotEmpty() && filter == HomeFilter.All }
            addAll(watching)
            if (sportsFirst) sports?.let(::add)
            if (channels.isNotEmpty() && (filter == HomeFilter.All || filter is HomeFilter.Source)) add(TvHomeRow.Channels("home_channels", channels))
            addAll(rows.filter { it !is TvHomeRow.Watching })
            if (!sportsFirst) sports?.let(::add)
        }
    }
    var looking by remember { mutableStateOf<TvHero?>(null) }
    var opened by remember { mutableStateOf<SportEvent?>(null) }
    val hero = looking ?: all.firstOrNull()?.let { firstHero(it) }
    val focusManager = LocalFocusManager.current
    // The buttons at the top are reached with Up from the first row only, so Home never starts on them.
    val top = remember { FocusRequester() }
    var topOpen by remember { mutableStateOf(false) }

    // Where the highlight was, to land there again after a title's page: the rows load again by then, and
    // until the right one is back the list has nothing to return to.
    var lastRow by rememberSaveable { mutableStateOf<String?>(null) }
    var lastCard by rememberSaveable { mutableStateOf<String?>(null) }
    var goingBack by remember { mutableStateOf(lastRow != null) }
    var keyUsed by remember { mutableStateOf(false) }
    val backTo = remember { FocusRequester() }
    var backThere by remember { mutableStateOf(false) }
    // After OK the page is on its way out, and Android may still move the highlight on it.
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(GO_BACK_MS)
        goingBack = false
    }
    LaunchedEffect(goingBack, all) {
        val index = all.indexOfFirst { it.key == lastRow }
        if (!goingBack || index < 0) return@LaunchedEffect
        listState.scrollToItem(index)
        returnFocus(backTo) { backThere }
        goingBack = false
    }
    // Rows that load later can come in above the first one; until a key is used Home shows its top.
    LaunchedEffect(all.firstOrNull()?.key) {
        if (!keyUsed && !goingBack && listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
    }

    @Composable
    fun Spot(row: TvHomeRow, card: String, content: @Composable () -> Unit) {
        val here = goingBack && row.key == lastRow && card == lastCard
        Box(
            (if (here) Modifier.focusRequester(backTo) else Modifier).onFocusChanged {
                if (here) backThere = it.hasFocus
                if (it.hasFocus && !goingBack && !leaving) {
                    lastRow = row.key
                    lastCard = card
                }
            },
        ) { content() }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                keyUsed = true
                goingBack = false
                leaving = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.ButtonA
            }
            false
        },
    ) {
        if (options.movingBackgrounds) Backdrop(hero, Modifier.fillMaxSize())
        val rowsHeight = (maxHeight * 0.52f).coerceAtLeast(ROW_HEIGHT + 24.dp)
        HeroText(hero, Modifier.fillMaxWidth(0.52f).height(maxHeight - rowsHeight).padding(start = EDGE + 6.dp, top = 26.dp, bottom = 10.dp))
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = TvEdge), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HomeFilterPicker(
                Modifier.onFocusChanged { if (!it.hasFocus) topOpen = false }.focusRequester(top).focusProperties { if (!topOpen) canFocus = false },
            )
            TvClockText()
        }
        if (all.isEmpty()) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(rowsHeight), contentAlignment = Alignment.Center) {
                if (loading) CircularProgressIndicator() else Text("Nothing here with this choice.", color = MaterialTheme.oboy.colors.textSecondary)
            }
            return@BoxWithConstraints
        }
        val headerPx = with(LocalDensity.current) { (HEADER + FADE).toPx() }
        val spec = remember(headerPx) { RowToTop(headerPx) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyColumn(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(rowsHeight).fadeTop()
                    .onKeyEvent { event ->
                        if (event.key != Key.DirectionUp || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        if (!focusManager.moveFocus(FocusDirection.Up)) {
                            topOpen = true
                            runCatching { top.requestFocus() }
                        }
                        true
                    },
                state = listState,
                // Room for the last row to come up to the same place as the others.
                contentPadding = PaddingValues(top = FADE, bottom = (rowsHeight - ROW_HEIGHT - FADE).coerceAtLeast(16.dp)),
            ) {
                items(all, key = { it.key }) { row ->
                    CompositionLocalProvider(LocalBringIntoViewSpec provides TvBringIntoView) {
                        when (row) {
                            is TvHomeRow.Watching -> HomeRow(
                                stringResource(if (row.upcoming) Res.string.upcoming_section_title else Res.string.compose_settings_page_continue_watching),
                            ) {
                                itemsIndexed(row.items, key = { i, it -> "$i|${continueWatchingItemKey(it)}" }) { _, item ->
                                    Spot(row, continueWatchingItemKey(item)) { WatchingCard(item, { looking = item.hero() }, { onWatching(item) }, { onWatchingHold(item) }) }
                                }
                            }
                            is TvHomeRow.Titles -> HomeRow(row.section.title, row.section.subtitle, onAll = if (row.more) ({ onViewAll(row.section) }) else null) {
                                itemsIndexed(row.items, key = { i, it -> "$i|${it.stableKey()}" }) { _, item ->
                                    Spot(row, item.stableKey()) { PosterCard(item, isWatched(item), { looking = item.hero() }, { onTitle(item) }, { onTitleHold(item) }) }
                                }
                                if (row.more) item(key = "all") { Spot(row, "all") { MoreCard { onViewAll(row.section) } } }
                            }
                            is TvHomeRow.Folders -> HomeRow(row.collection.title) {
                                items(row.collection.folders, key = { it.id }) { folder ->
                                    Spot(row, folder.id) { FolderCard(folder, animateGifs, { looking = folder.hero(row.collection) }) { onFolder(row.collection.id, folder.id) } }
                                }
                            }
                            is TvHomeRow.Channels -> HomeRow("Live now") {
                                items(row.items, key = { it.connectionId + "/" + it.id }) { ch -> Spot(row, ch.id) { ChannelCard(ch) { looking = it } } }
                            }
                            is TvHomeRow.Games -> HomeRow("Sports") {
                                items(row.items, key = { it.key }) { e -> Spot(row, e.key) { GameCard(e, { looking = e.hero() }) { opened = e } } }
                            }
                        }
                    }
                }
            }
        }
        RowTicks(listState, all.size, Modifier.align(Alignment.BottomEnd).padding(end = 9.dp).height(rowsHeight))
    }
    opened?.let { e -> EventSheet(e, SportsRepository.settings.collectAsState().value.hideScores, onDismiss = { opened = null }) }
}

/** Scrolls the row with the highlight to the top of the list, title included. */
@OptIn(ExperimentalFoundationApi::class)
private class RowToTop(private val header: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - header
}

/** Your teams' games first, then today's live and coming ones. */
@Composable
private fun rememberHomeGames(): List<SportEvent> {
    val followed by SportsRepository.followed.collectAsState()
    val day by SportsRepository.day.collectAsState()
    LaunchedEffect(Unit) {
        SportsRepository.loadDay(0)
        SportsRepository.refreshFollowed()
    }
    return remember(followed, day) {
        val today = if (day.offset == 0) day.events.filter { it.state != MatchState.POST } else emptyList()
        (SportsRepository.liveAndUpcoming(8) + today.sortedBy { if (it.state == MatchState.LIVE) 0L else it.startSec }).distinctBy { it.key }.take(24)
    }
}

private fun firstHero(row: TvHomeRow): TvHero? = when (row) {
    is TvHomeRow.Watching -> row.items.firstOrNull()?.hero()
    is TvHomeRow.Titles -> row.items.firstOrNull()?.hero()
    is TvHomeRow.Folders -> row.collection.folders.firstOrNull()?.hero(row.collection)
    is TvHomeRow.Channels -> row.items.firstOrNull()?.hero(null)
    is TvHomeRow.Games -> row.items.firstOrNull()?.hero()
}

private fun MetaPreview.hero() = TvHero(stableKey(), name, meta = this, logo = logo, picture = banner ?: landscapePoster, text = description)

private fun ContinueWatchingItem.hero() = TvHero(
    "cw:$parentMetaId", title, meta = MetaPreview(parentMetaId, parentMetaType, title, poster = poster, banner = background, logo = logo),
    logo = logo, picture = background ?: imageUrl, line = subtitle.takeIf { it.isNotBlank() }, text = pauseDescription,
)

private fun CollectionFolder.hero(collection: Collection) = TvHero(
    "folder:${collection.id}/$id", title.ifBlank { collection.title }, logo = titleLogoUrl, picture = heroBackdropUrl ?: collection.backdropImageUrl, line = collection.title,
)

private fun LiveChannel.hero(now: LiveProgramme?) = TvHero("live:$id", now?.title ?: name, line = "$name · Live now", text = now?.description)

private fun SportEvent.hero() = TvHero(
    "game:$key", if (headToHead) "${home!!.name} vs ${away!!.name}" else name,
    line = "$leagueName · ${statusText(this)}", text = listOfNotNull(venue, broadcasts.takeIf { it.isNotEmpty() }?.joinToString(prefix = "On TV: ")).joinToString("\n"),
    colours = if (headToHead) sideColor(home, Color.DarkGray) to sideColor(away, Color.DarkGray) else null,
)

/** The big picture, changed only once the highlight rests, and dimmed where text and rows are. */
@Composable
private fun Backdrop(hero: TvHero?, modifier: Modifier) {
    val wanted = hero?.picture to hero?.colours
    var shown by remember { mutableStateOf(wanted) }
    LaunchedEffect(wanted) {
        delay(BACKDROP_WAIT_MS)
        shown = wanted
    }
    val page = MaterialTheme.colorScheme.background
    Box(modifier) {
        // Also behind the menu at the left.
        Box(
            Modifier.layout { measurable, room ->
                val menu = TvRailWidth.roundToPx()
                val placed = measurable.measure(Constraints.fixed(room.maxWidth + menu, room.maxHeight))
                layout(room.maxWidth, room.maxHeight) { placed.place(-menu, 0) }
            },
        ) {
            Crossfade(shown, animationSpec = tween(500), label = "tvHomeBackdrop") { (url, colours) ->
                if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                else if (colours != null) Box(
                    Modifier.fillMaxSize().background(Brush.horizontalGradient(0.3f to colours.first.copy(alpha = 0.55f), 0.66f to colours.first.copy(alpha = 0.55f), 0.8f to colours.second.copy(alpha = 0.55f))),
                )
                else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(MaterialTheme.oboy.colors.accent.copy(alpha = 0.16f), Color.Transparent))))
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to page.copy(alpha = 0.88f), 0.45f to page.copy(alpha = 0.45f), 0.8f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.62f to page.copy(alpha = 0.82f), 1f to page)))
        }
    }
}

@Composable
private fun HeroText(hero: TvHero?, modifier: Modifier) {
    if (hero == null) return
    val tokens = MaterialTheme.oboy
    val one = remember(hero.meta) { listOfNotNull(hero.meta) }
    if (one.isNotEmpty()) HomeHeroMetaLoadEffect(one)
    val state = rememberHomeHeroState(one)
    val metas by HomeHeroMetaRepository.metas.collectAsState()
    val details = hero.meta?.let { metas[it.stableKey()]?.details }
    val logo = hero.logo ?: details?.logo
    Column(modifier, verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.Bottom)) {
        var logoFailed by remember(logo) { mutableStateOf(false) }
        if (!logo.isNullOrBlank() && !logoFailed) AsyncImage(
            logo, hero.title, Modifier.heightIn(max = 76.dp).fillMaxWidth(0.72f), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
            onError = { logoFailed = true },
        ) else Text(
            hero.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = tokens.colors.textPrimary,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        hero.line?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        state.items.firstOrNull()?.let {
            HomeHeroMetaRows(it, isTablet = true, showImdbRating = state.showImdbRating, showMdbListRatings = state.showMdbListRatings, ratingOrder = state.ratingOrder)
        }
        (hero.text ?: details?.description)?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A row's title, and for a mouse the ways to move through it, above its cards. */
@Composable
private fun HomeRow(title: String, from: String? = null, onAll: (() -> Unit)? = null, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(Modifier.height(ROW_HEIGHT)) {
        Row(Modifier.fillMaxWidth().height(HEADER).padding(start = EDGE + 6.dp, end = 34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvRowTitle(title)
            if (!from.isNullOrBlank()) Text(from, Modifier.widthIn(max = 260.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.oboy.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!RemoteHighlight.visible) {
                Spacer(Modifier.weight(1f))
                fun page(by: Int) = scope.launch { state.animateScrollBy(by * state.layoutInfo.viewportSize.width * 0.8f) }
                if (state.canScrollBackward || state.canScrollForward) {
                    MouseButton(onClick = { page(-1) }) { Icon(Icons.Rounded.ChevronLeft, "Back in this row", Modifier.size(16.dp)) }
                    MouseButton(onClick = { page(1) }) { Icon(Icons.Rounded.ChevronRight, "Further in this row", Modifier.size(16.dp)) }
                }
                onAll?.let { MouseButton(onClick = it) { Text("View all", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelMedium) } }
            }
        }
        OboyLazyRow(
            Modifier.tvRowEnds(), state = state, contentPadding = PaddingValues(start = EDGE + 6.dp, end = 60.dp, top = 6.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

/** Not for the arrow keys: with those the row moves along by itself, and "View all" is its last card. */
@Composable
private fun MouseButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.height(26.dp).clip(CircleShape).background(TvPanel).focusProperties { canFocus = false }.clickable(onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun PosterCard(item: MetaPreview, watched: Boolean, onLook: () -> Unit, onClick: () -> Unit, onHold: () -> Unit) {
    val ratio = when (item.posterShape) {
        PosterShape.Poster -> 2f / 3f
        PosterShape.Square -> 1f
        PosterShape.Landscape -> 16f / 9f
    }
    Box(Modifier.height(CARD).aspectRatio(ratio, matchHeightConstraintsFirst = true).tvCard(12.dp, grow = 1.07f, onLongClick = onHold, onHighlight = onLook, onClick = onClick).background(TvPanel)) {
        // The name stands in for a poster that is missing or still on its way.
        var shown by remember(item.poster) { mutableStateOf(false) }
        if (!item.poster.isNullOrBlank()) AsyncImage(item.poster, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onSuccess = { shown = true })
        if (!shown) Text(item.name, Modifier.align(Alignment.Center).padding(8.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
        val year = item.releaseInfo?.let { YEAR.find(it)?.value }
        val rating = item.imdbRating?.takeIf { (it.toDoubleOrNull() ?: 0.0) > 0.0 }
        val genre = item.genres.firstOrNull()?.takeIf { it.isNotBlank() }
        if (year != null || rating != null || genre != null) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(listOfNotNull(year, genre).joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            rating?.let { Text(it, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1) }
        }
        if (watched) Icon(Icons.Rounded.CheckCircle, "Watched", Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp), tint = Color.White)
    }
}

/** The wide card of a film, episode, folder or channel: a picture with one or two lines on it. */
@Composable
private fun WideCard(
    title: String,
    line: String?,
    onLook: () -> Unit,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
    progress: Float? = null,
    picture: @Composable () -> Unit,
) {
    Box(Modifier.height(CARD).width(CARD * 1.5f).tvCard(12.dp, grow = 1.06f, onLongClick = onHold, onHighlight = onLook, onClick = onClick).background(TvPanel)) {
        picture()
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
                .padding(start = 11.dp, end = 11.dp, top = 24.dp, bottom = if (progress == null) 9.dp else 12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!line.isNullOrBlank()) Text(line, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (progress != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.oboy.colors.accent))
        }
    }
}

@Composable
private fun WatchingCard(item: ContinueWatchingItem, onLook: () -> Unit, onClick: () -> Unit, onHold: () -> Unit) = WideCard(
    item.title, item.subtitle, onLook, onClick, onHold, progress = item.progressFraction.takeIf { it > 0f && !item.isNextUp },
) {
    val picture = item.episodeThumbnail ?: item.background ?: item.imageUrl ?: item.poster
    if (picture != null) AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

@Composable
private fun FolderCard(folder: CollectionFolder, animateGifs: Boolean, onLook: () -> Unit, onClick: () -> Unit) {
    val ratio = when (folder.posterShape) {
        PosterShape.Poster -> 2f / 3f
        PosterShape.Square -> 1f
        PosterShape.Landscape -> 16f / 9f
    }
    Box(
        Modifier.height(CARD).aspectRatio(ratio, matchHeightConstraintsFirst = true).tvCard(12.dp, grow = 1.07f, onHighlight = onLook, onClick = onClick).background(TvPanel),
        contentAlignment = Alignment.Center,
    ) {
        val cover = folder.coverImageUrl
        if (!cover.isNullOrBlank()) CollectionCardRemoteImage(cover, folder.title, Modifier.fillMaxSize(), ContentScale.Crop, animateGifs)
        else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            folder.coverEmoji?.let { Text(it, style = MaterialTheme.typography.headlineLarge) }
            Text(folder.title, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChannelCard(ch: LiveChannel, onLook: (TvHero) -> Unit) {
    val now by produceState<LiveProgramme?>(null, ch.id) {
        value = if (LiveGuide.supports(ch)) runCatching { LiveGuide.nowNext(ch).firstOrNull() }.getOrNull() else null
    }
    val progress = now?.takeIf { it.endSec > it.startSec }?.let { (LiveGuide.nowSec() - it.startSec).toFloat() / (it.endSec - it.startSec) }
    WideCard(now?.title ?: ch.name, if (now != null) ch.name else "Live now", { onLook(ch.hero(now)) }, { LiveTvPlayback.play(ch) }, progress = progress) {
        Box(Modifier.fillMaxSize().padding(bottom = 40.dp), contentAlignment = Alignment.Center) { ChannelLogo(ch, Modifier.fillMaxWidth(0.62f).fillMaxHeight(0.72f)) }
    }
}

@Composable
private fun GameCard(e: SportEvent, onLook: () -> Unit, onClick: () -> Unit) {
    val settings by SportsRepository.settings.collectAsState()
    Box(Modifier.height(CARD).width(CARD * 1.5f).tvCard(12.dp, grow = 1.06f, onHighlight = onLook, onClick = onClick)) {
        MatchArt(e, settings.hideScores, big = false, modifier = Modifier.fillMaxSize())
        Text(
            e.leagueName, Modifier.align(Alignment.TopStart).padding(10.dp), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MoreCard(onClick: () -> Unit) {
    Column(
        Modifier.height(CARD).width(CARD * 2 / 3).tvCard(12.dp, grow = 1.07f, onClick = onClick).background(TvPanel),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(24.dp), tint = MaterialTheme.oboy.colors.textPrimary)
        Text("View all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.oboy.colors.textPrimary)
    }
}

/** One short line per row at the right edge, the longer one for the row you are on. */
@Composable
private fun RowTicks(state: LazyListState, count: Int, modifier: Modifier) {
    if (count < 2) return
    val at by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > (state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0) / 2) 1 else 0 }
    }
    val shown = count.coerceAtMost(MAX_TICKS)
    val lit = if (count <= MAX_TICKS) at else at * (MAX_TICKS - 1) / (count - 1)
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        repeat(shown) { i ->
            Box(Modifier.size(if (i == lit) 14.dp else 7.dp, 2.dp).background(Color.White.copy(alpha = if (i == lit) 0.95f else 0.35f), CircleShape))
        }
    }
}

/** The row above slips away under the text instead of being cut off. */
private fun Modifier.fadeTop(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val h = FADE.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = h), size = size.copy(height = h), blendMode = BlendMode.DstIn)
}

private val YEAR = Regex("(19|20)\\d\\d")
private val EDGE = 10.dp
private val HEADER = 34.dp
private val CARD = 158.dp
private val ROW_HEIGHT = HEADER + CARD + 18.dp
private val FADE = 12.dp
private const val MAX_TICKS = 14
private const val BACKDROP_WAIT_MS = 260L
private const val GO_BACK_MS = 10_000L
