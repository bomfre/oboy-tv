package tv.oboy.app.features.iptv

import tv.oboy.app.core.tv.holdHint
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.tv.TvType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material3.CircularProgressIndicator
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Church
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import kotlinx.datetime.toLocalDateTime
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.CalendarViewDay
import androidx.compose.material.icons.outlined.NotificationAdd
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import tv.oboy.app.features.servers.ServerRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** Channels the Live TV tab asks to play; the app shell opens the player for them. */
object LiveTvPlayback {
    private val _requests = MutableSharedFlow<LiveChannel>(extraBufferCapacity = 4)
    val requests: SharedFlow<LiveChannel> = _requests.asSharedFlow()
    /** Last channel started, so channel up/down in the player can move to its neighbours. */
    var current: LiveChannel? = null
        private set
    /** True while a channel up/down replaces the open player instead of stacking a new one. */
    var replacePlayer: Boolean = false

    /** True when the person picked this copy themselves (from the "won't play" question). */
    var userChose: Boolean = false
        private set

    fun play(channel: LiveChannel, userChose: Boolean = false) {
        current = channel
        this.userChose = userChose
        _requests.tryEmit(channel)
    }

    /** Channel up (+1) or down (-1) within the list the channel was picked from. */
    fun zap(delta: Int): Boolean {
        val now = current ?: return false
        val list = LiveTvRepository.state.value.channels.takeIf { l -> l.any { it.id == now.id } }
            ?: LiveTvRepository.allChannels(now.connectionId).takeIf { l -> l.any { it.id == now.id } }
            ?: return false
        if (list.size < 2) return false
        val index = list.indexOfFirst { it.id == now.id }
        val next = list[(index + delta).mod(list.size)]
        replacePlayer = true
        play(next)
        return true
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveTvScreen(
    modifier: Modifier = Modifier,
    onAddSourceClick: () -> Unit,
    onSportsClick: (() -> Unit)? = null,
) {
    val state by LiveTvRepository.state.collectAsState()
    val servers by ServerRepository.uiState.collectAsState()
    LaunchedEffect(servers.revision, servers.connections.size) { LiveTvRepository.refresh() }
    LaunchedEffect(state.view == LiveView.LiveSports) {
        if (state.view == LiveView.LiveSports) tv.oboy.app.features.sports.GameChannels.keepChecking()
    }
    // Without any playlist there is nothing to lay out: the page below asks for one.
    if (tv.oboy.app.core.tv.usesTvInterface() && (state.sources.isNotEmpty() || state.loading)) {
        TvType { TvLiveScreen(modifier) }
        return
    }
    var searching by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var importMessage by remember { mutableStateOf<String?>(null) }
    var guideFor by remember { mutableStateOf<LiveChannel?>(null) }
    var showGenres by remember { mutableStateOf(true) }
    val importer = rememberTextFileImporter { picked ->
        picked.onFailure { importMessage = it.message ?: "Couldn't read the file." }
        picked.onSuccess { text ->
            importMessage = "Importing…"
            scope.launch {
                importMessage = runCatching { FreboyBackupImport.import(text) }.fold(
                    onSuccess = { r ->
                        buildString {
                            append("Added ${r.added} source${if (r.added == 1) "" else "s"}.")
                            if (r.skipped > 0) append(" ${r.skipped} already here or not supported.")
                            if (r.failed.isNotEmpty()) append(" Couldn't sign in to: ${r.failed.joinToString()}.")
                        }
                    },
                    onFailure = { it.message ?: "Import failed." },
                )
            }
        }
    }
    tv.oboy.app.core.ui.PlatformBackHandler(enabled = state.view != LiveView.Home) {
        LiveTvRepository.open(LiveView.Home)
    }
    guideFor?.let { ch -> GuideSheet(ch, onDismiss = { guideFor = null }) }
    var categoryFor by remember { mutableStateOf<String?>(null) }
    categoryFor?.let { g -> CategorySheet(g, state, onDismiss = { categoryFor = null }) }

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.view != LiveView.Home && !DeviceMode.isTv) {
                IconButton(onClick = { LiveTvRepository.open(LiveView.Home) }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.view.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    state.view == LiveView.Home && state.categoryCount > 0 -> "${state.categoryCount} categories"
                    state.view != LiveView.Home -> "${state.channels.size} channels"
                    else -> null
                }
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            (state.view as? LiveView.Category)?.let { v ->
                IconButton(onClick = { categoryFor = v.group }) {
                    Icon(if (v.group in state.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, contentDescription = "Pin or add this category")
                }
            }
            if (onSportsClick != null && state.view !is LiveView.Category) {
                IconButton(onClick = onSportsClick) { Icon(Icons.Outlined.EmojiEvents, contentDescription = "Sports") }
            }
            IconButton(onClick = { tv.oboy.app.features.multiview.Multiview.open() }) {
                Icon(Icons.Filled.ViewQuilt, contentDescription = "Multiview")
            }
            IconButton(onClick = { searching = !searching; if (!searching) LiveTvRepository.search("") }) {
                Icon(Icons.Outlined.Search, contentDescription = "Search channels")
            }
            IconButton(onClick = {
                LiveTvRepository.setLayout(if (state.layout == LiveLayout.LIST) LiveLayout.GRID else LiveLayout.LIST)
            }) {
                Icon(
                    if (state.layout == LiveLayout.LIST) Icons.Outlined.GridView else Icons.AutoMirrored.Outlined.ViewList,
                    contentDescription = "Change layout",
                )
            }
            IconButton(onClick = { LiveTvRepository.refresh(force = true) }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Reload channels")
            }
        }

        if (searching) {
            OutlinedTextField(
                value = state.query,
                onValueChange = LiveTvRepository::search,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = true,
                placeholder = { Text(if (state.view == LiveView.Home) "Search all channels" else "Search ${state.view.title}") },
                shape = RoundedCornerShape(14.dp),
            )
        }

        if (state.sources.isEmpty() && !state.loading) {
            EmptyLiveTv(onAddSourceClick, onImport = importer, message = importMessage)
            return@Column
        }

        if (state.sources.size > 1) {
            tv.oboy.app.core.ui.OboyLazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.selectedSource == null,
                        onClick = { LiveTvRepository.selectSource(null) },
                        label = { Text("All sources") },
                    )
                }
                items(state.sources, key = { it.connectionId }) { s ->
                    FilterChip(
                        selected = state.selectedSource == s.connectionId,
                        onClick = { LiveTvRepository.selectSource(s.connectionId) },
                        label = { Text(s.name, maxLines = 1) },
                    )
                }
            }
        }

        state.errors.forEach { (name, message) ->
            Text(
                "$name: $message",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }

        if (state.loading && state.totalChannels == 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(state.loadingMessage ?: "Loading", style = MaterialTheme.typography.bodyMedium)
                }
            }
            return@Column
        }

        val bottom = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp)

        if (state.view == LiveView.Home && state.query.isBlank()) {
            LiveHomePage(
                state = state,
                showGenres = showGenres,
                onToggleGenres = { showGenres = !showGenres },
                contentPadding = bottom,
                onCategoryMenu = { categoryFor = it },
            )
            return@Column
        }

        if (state.groups.size > 1) {
            tv.oboy.app.core.ui.OboyLazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.selectedGroup == null,
                        onClick = { LiveTvRepository.selectGroup(null) },
                        label = { Text("All") },
                    )
                }
                items(state.groups, key = { it.first }) { (group, count) ->
                    FilterChip(
                        selected = state.selectedGroup == group,
                        onClick = { LiveTvRepository.selectGroup(group) },
                        label = { Text("$group  $count", maxLines = 1) },
                    )
                }
            }
        }

        if (state.channels.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        state.query.isNotBlank() -> "No channels match \"${state.query}\"."
                        state.view is LiveView.Folder -> "This folder is empty. $holdHint any channel to add it here."
                        state.view == LiveView.Favourites -> "No favourites yet. $holdHint a channel or choose its star."
                        state.view == LiveView.LiveSports -> "No channel of yours is showing live sport right now, as far as their names and guides tell."
                        else -> "No channels here."
                    },
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        if (state.layout == LiveLayout.LIST) {
            LazyColumn(contentPadding = bottom, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(state.channels, key = { i, c -> "$i|${c.id}" }) { _, ch ->
                    ChannelRow(
                        ch, LiveTvRepository.favouriteKey(ch) in state.favourites, onGuide = { guideFor = ch },
                        game = state.gamesOn[LiveTvRepository.favouriteKey(ch)].takeIf { state.view == LiveView.LiveSports },
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(state.channels, key = { i, c -> "$i|${c.id}" }) { _, ch ->
                    ChannelTile(ch, LiveTvRepository.favouriteKey(ch) in state.favourites, onGuide = { guideFor = ch })
                }
            }
        }
    }
}

/** The start page: All channels, Favourites, your folders, Live sports now, and genre cards. */
@Composable
private fun LiveHomePage(
    state: LiveTvUiState,
    showGenres: Boolean,
    onToggleGenres: () -> Unit,
    contentPadding: PaddingValues,
    onCategoryMenu: (String) -> Unit,
) {
    val sportsCount = state.genreCounts.firstOrNull { it.first == LiveGenre.SPORTS }?.second ?: 0
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { HomeEntry(Icons.Outlined.Apps, "All channels", "${state.totalChannels}") { LiveTvRepository.open(LiveView.All) } }
        item { HomeEntry(Icons.Filled.Favorite, "Favourites", state.favourites.size.takeIf { it > 0 }?.toString()) { LiveTvRepository.open(LiveView.Favourites) } }
        item { HomeEntry(Icons.Outlined.CalendarViewDay, "TV guide", null) { TvGuide.show() } }
        item {
            val custom by LiveTvRepository.custom.collectAsState()
            val hiddenCount = custom.hiddenGroups.size + custom.hiddenChannels.size
            if (hiddenCount > 0) {
                var showHidden by remember { mutableStateOf(false) }
                HomeEntry(Icons.Outlined.VisibilityOff, "Hidden", "$hiddenCount") { showHidden = true }
                if (showHidden) HiddenSheet(onDismiss = { showHidden = false })
            }
        }
        if (sportsCount > 0) {
            item { HomeEntry(Icons.Outlined.SportsSoccer, "Live sports now", null, highlight = true) { LiveTvRepository.open(LiveView.LiveSports) } }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("MY FOLDERS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f))
                NewFolderButton()
            }
        }
        if (state.folders.isEmpty()) {
            item {
                Text("Make folders for your own channel lists. $holdHint any channel to add it to one.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(state.folders.keys.toList(), key = { "folder:$it" }) { name ->
            HomeEntry(Icons.Outlined.Folder, name, "${state.folders[name].orEmpty().size}") {
                LiveTvRepository.open(LiveView.Folder(name))
            }
        }
        if (state.pinned.isNotEmpty()) {
            item {
                Text("PINNED", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp))
            }
            val counts = state.categories.toMap()
            items(state.pinned, key = { "pin:$it" }) { g ->
                CategoryEntry(Icons.Filled.PushPin, g, counts[g], onMenu = { onCategoryMenu(g) })
            }
        }
        if (state.genreCounts.size > 1) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("GENRES", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f))
                    tv.oboy.app.core.ui.controls.TextButton(onClick = onToggleGenres) { Text(if (showGenres) "Hide" else "Show") }
                }
            }
            if (showGenres) {
                items(state.genreCounts.chunked(2), key = { row -> "genres:${row.first().first}" }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (genre, count) ->
                            GenreCard(genre, count, Modifier.weight(1f)) { LiveTvRepository.open(LiveView.Genre(genre)) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (state.categories.isNotEmpty()) {
            item {
                Text("CATEGORIES", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp))
                Text("$holdHint a category to pin, rename, move or hide it, or add all its channels to Favourites or a folder.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.layout == LiveLayout.GRID) {
                items(state.categories.chunked(2), key = { "cats:" + it.first().first }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (g, n) ->
                            CategoryEntry(if (g in state.pinned) Icons.Filled.PushPin else Icons.Outlined.Layers, g, n,
                                Modifier.weight(1f), compact = true, onMenu = { onCategoryMenu(g) })
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(state.categories, key = { "cat:" + it.first }) { (g, n) ->
                    CategoryEntry(if (g in state.pinned) Icons.Filled.PushPin else Icons.Outlined.Layers, g, n, onMenu = { onCategoryMenu(g) })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryEntry(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    group: String,
    count: Int?,
    modifier: Modifier = Modifier.fillMaxWidth(),
    compact: Boolean = false,
    onMenu: () -> Unit,
) {
    Row(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .combinedClickable(onClick = { LiveTvRepository.open(LiveView.Category(group)) }, onLongClick = onMenu)
            .padding(horizontal = if (compact) 14.dp else 18.dp, vertical = if (compact) 14.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(if (compact) 10.dp else 16.dp))
        Text(LiveTvRepository.groupLabel(group), style = if (compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f), maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis)
        count?.let { Text("$it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (!compact) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A whole category at once: pin it to the Library, or put all its channels in Favourites or a folder. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CategorySheet(group: String, state: LiveTvUiState, onDismiss: () -> Unit) {
    val count = state.categories.firstOrNull { it.first == group }?.second ?: LiveTvRepository.channelsInCategory(group).size
    var done by remember { mutableStateOf<String?>(null) }
    tv.oboy.app.core.ui.controls.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tv.oboy.app.core.ui.oboySheetColor(),
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            Text(LiveTvRepository.groupLabel(group), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("$count channels", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            val pinned = group in state.pinned
            SheetAction(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                if (pinned) "Unpin from Library" else "Pin to Library",
                "Shows the whole category in Library > Live channels and at the top of Live TV.") {
                LiveTvRepository.togglePinned(group); done = if (pinned) "Unpinned." else "Pinned to your Library."
            }
            SheetAction(Icons.Filled.Favorite, "Add all to Favourites", "Every channel of this category goes into Favourites.") {
                LiveTvRepository.favouriteCategory(group); done = "Added $count channels to Favourites."
            }
            var renaming by remember { mutableStateOf(false) }
            SheetAction(Icons.Outlined.Edit, "Rename", "Give this category your own name. Leave it empty to go back to the original.") {
                renaming = true
            }
            if (renaming) {
                var name by remember { mutableStateOf(LiveTvRepository.groupLabel(group)) }
                tv.oboy.app.core.ui.controls.AlertDialog(
                    onDismissRequest = { renaming = false },
                    title = { Text("Rename category") },
                    text = {
                        tv.oboy.app.core.ui.controls.OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
                    },
                    confirmButton = {
                        tv.oboy.app.core.ui.controls.TextButton(onClick = {
                            LiveTvRepository.renameGroup(group, name); renaming = false; done = "Renamed."
                        }) { Text("Save") }
                    },
                    dismissButton = { tv.oboy.app.core.ui.controls.TextButton(onClick = { renaming = false }) { Text("Cancel") } },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                tv.oboy.app.core.ui.controls.OutlinedButton(onClick = { LiveTvRepository.moveGroup(group, -1); done = "Moved up." }) {
                    Icon(Icons.Filled.KeyboardArrowUp, null); Spacer(Modifier.width(4.dp)); Text("Move up")
                }
                tv.oboy.app.core.ui.controls.OutlinedButton(onClick = { LiveTvRepository.moveGroup(group, 1); done = "Moved down." }) {
                    Icon(Icons.Filled.KeyboardArrowDown, null); Spacer(Modifier.width(4.dp)); Text("Move down")
                }
            }
            SheetAction(Icons.Outlined.VisibilityOff, "Hide category", "It disappears from Live TV, Home and the guide. Show it again from Live TV > Hidden.") {
                LiveTvRepository.hideGroup(group); onDismiss()
            }
            Text("ADD ALL TO A FOLDER", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
            tv.oboy.app.core.ui.OboyLazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.folders.keys.toList()) { f ->
                    FilterChip(selected = false, onClick = { LiveTvRepository.addCategoryToFolder(group, f); done = "Added to $f." },
                        label = { Text(f) })
                }
                item {
                    NewFolderButton(label = "New folder") { name ->
                        LiveTvRepository.addCategoryToFolder(group, name); done = "Made $name with $count channels."
                    }
                }
            }
            done?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HomeEntry(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    trailing: String?,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (highlight) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (highlight) accent else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun genreIcon(genre: LiveGenre): androidx.compose.ui.graphics.vector.ImageVector = when (genre) {
    LiveGenre.GENERAL -> Icons.Outlined.Tv
    LiveGenre.SPORTS -> Icons.Outlined.EmojiEvents
    LiveGenre.MOVIES_SERIES -> Icons.Outlined.Movie
    LiveGenre.KIDS -> Icons.Outlined.ChildCare
    LiveGenre.DOCUMENTARY -> Icons.Outlined.Public
    LiveGenre.NEWS -> Icons.Outlined.Newspaper
    LiveGenre.MUSIC -> Icons.Outlined.MusicNote
    LiveGenre.REGIONAL -> Icons.Outlined.Place
    LiveGenre.LIFESTYLE -> Icons.Outlined.Spa
    LiveGenre.RELIGION -> Icons.Outlined.Church
    LiveGenre.OTHER -> Icons.Outlined.Apps
}

@Composable
private fun GenreCard(genre: LiveGenre, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) { Icon(genreIcon(genre), null, tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(genre.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$count channels", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Asks for a name and makes an empty folder (optionally with [first] in it). */
@Composable
internal fun NewFolderButton(first: LiveChannel? = null, label: String = "New folder", onCreate: ((String) -> Unit)? = null) {
    var asking by remember { mutableStateOf(false) }
    tv.oboy.app.core.ui.controls.TextButton(onClick = { asking = true }) {
        Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
    if (asking) {
        var name by remember { mutableStateOf("") }
        tv.oboy.app.core.ui.controls.AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("New folder") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true,
                    placeholder = { Text("e.g. Football, Kids, News") })
            },
            confirmButton = {
                tv.oboy.app.core.ui.controls.TextButton(
                    enabled = name.isNotBlank(),
                    onClick = { if (onCreate != null) onCreate(name.trim()) else LiveTvRepository.createFolder(name, first); asking = false },
                ) { Text("Create") }
            },
            dismissButton = { tv.oboy.app.core.ui.controls.TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelRow(ch: LiveChannel, favourite: Boolean, onGuide: () -> Unit, game: GameOnChannel? = null) {
    val guide by produceState(emptyList<LiveProgramme>(), ch.id) {
        if (LiveGuide.supports(ch)) value = LiveGuide.nowNext(ch)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .combinedClickable(onClick = { LiveTvPlayback.play(ch) }, onLongClick = onGuide)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelLogo(ch, Modifier.size(width = 64.dp, height = 40.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            val sub = buildList {
                ch.number?.let { add("$it") }
                add(ch.group)
                if (ch.alternatives.isNotEmpty()) add("${ch.alternatives.size + 1} sources") else add(ch.sourceName)
                if (ch.catchupDays > 0) add("Catch-up ${ch.catchupDays}d")
            }.joinToString(" · ")
            val nowSec = LiveGuide.nowSec()
            val current = guide.firstOrNull { it.isOn(nowSec) }
            // Without a competition the title is the guide's own, which the next line shows.
            game?.takeIf { it.competition != null || current == null }?.let {
                Text("Live: ${it.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (current == null && game == null) ch.about?.lineSequence()?.firstOrNull()?.let {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (current != null) {
                Text("Now: ${current.title}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { current.progress(nowSec) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).height(2.dp),
                )
                guide.firstOrNull { it.startSec >= current.endSec }?.let { next ->
                    Text("Next ${clock(next.startSec)}: ${next.title}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onGuide) {
            Icon(Icons.Outlined.Schedule, contentDescription = "TV guide", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { LiveTvRepository.toggleFavourite(ch) }) {
            Icon(
                if (favourite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
                tint = if (favourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelTile(ch: LiveChannel, favourite: Boolean, onGuide: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .combinedClickable(onClick = { LiveTvPlayback.play(ch) }, onLongClick = onGuide)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            ChannelLogo(ch, Modifier.fillMaxWidth().aspectRatio(16f / 10f))
            if (favourite) Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.TopEnd).size(16.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ChannelLogo(ch: LiveChannel, modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center,
    ) {
        // Many logos are see-through: the letters only stand in until the picture is there.
        var shown by remember(ch.logo) { mutableStateOf(false) }
        if (!shown) Text(
            ch.name.filter { it.isLetterOrDigit() }.take(3).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!ch.logo.isNullOrBlank()) {
            AsyncImage(
                model = ch.logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp),
                onSuccess = { shown = true },
            )
        }
    }
}

@Composable
private fun EmptyLiveTv(onAddSourceClick: () -> Unit, onImport: () -> Unit, message: String?) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (!DeviceMode.isTv) Box(
                Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Text("TV", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.height(16.dp))
            Text("No IPTV sources yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Add an Xtream Codes account, a Stalker portal or an M3U playlist, or install an addon with live channels.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            if (DeviceMode.isTv) {
                // Side by side, so the QR code below fits on the screen.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    tv.oboy.app.core.ui.controls.Button(onClick = onAddSourceClick) { Text("Add a source") }
                    tv.oboy.app.core.ui.controls.OutlinedButton(onClick = onImport) { Text("Restore a backup") }
                }
            } else {
                tv.oboy.app.core.ui.controls.Button(onClick = onAddSourceClick) { Text("Add a source") }
                Spacer(Modifier.height(8.dp))
                tv.oboy.app.core.ui.controls.OutlinedButton(onClick = onImport) { Text("Import from a Freboy TV backup") }
            }
            if (tv.oboy.app.core.tv.DeviceMode.isTv) {
                Spacer(Modifier.height(16.dp))
                tv.oboy.app.features.setup.PhoneSetupCard(Modifier.widthIn(max = 640.dp))
            }
            message?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}


/** The addon's streams for a channel, to try another when the first is down or in another language. */
@Composable
private fun AddonStreamChoice(ch: LiveChannel, onPlay: (LiveChannel) -> Unit) {
    val streams by produceState<List<tv.oboy.app.features.streams.StreamItem>?>(null, ch.id) {
        value = runCatching { AddonLiveTv.streams(ch).filter(AddonLiveTv::canPlay) }.getOrDefault(emptyList())
    }
    val list = streams?.takeIf { it.size > 1 } ?: return
    Spacer(Modifier.height(8.dp))
    Text("Streams", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    tv.oboy.app.core.ui.OboyLazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(list) { i, s ->
            val name = (s.name ?: s.title ?: s.description)?.lineSequence()?.firstOrNull()?.take(40)?.ifBlank { null } ?: "Stream"
            FilterChip(selected = false, onClick = { onPlay(ch.copy(streamIndex = i)) }, label = { Text("${i + 1}. $name", maxLines = 1) })
        }
    }
}

private fun clock(epochSec: Long): String {
    val t = kotlin.time.Instant.fromEpochSeconds(epochSec)
        .toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

/** A channel's guide for today: tap the live programme to watch, tap a past one to replay it (catch-up). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun GuideSheet(ch: LiveChannel, onDismiss: () -> Unit) {
    val favourites by LiveTvRepository.state.collectAsState()
    val favourite = LiveTvRepository.favouriteKey(ch) in favourites.favourites
    var loading by remember { mutableStateOf(true) }
    val programmes by produceState(emptyList<LiveProgramme>(), ch.id) {
        value = if (LiveGuide.supports(ch)) runCatching { LiveGuide.day(ch) }.getOrDefault(emptyList()) else emptyList()
        loading = false
    }
    val canReplay = ch.catchupDays > 0 &&
        ServerRepository.connection(ch.connectionId)?.providerId == "xtream"
    tv.oboy.app.core.ui.controls.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = tv.oboy.app.core.ui.oboySheetColor()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelLogo(ch, Modifier.size(width = 56.dp, height = 36.dp))
                Spacer(Modifier.width(12.dp))
                Text(ch.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { LiveTvRepository.toggleFavourite(ch) }) {
                    Icon(if (favourite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
                        tint = if (favourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tv.oboy.app.core.ui.controls.Button(onClick = { LiveTvPlayback.play(ch); onDismiss() }, modifier = Modifier.weight(1f)) {
                    Text("Watch live")
                }
                tv.oboy.app.core.ui.controls.OutlinedButton(onClick = { tv.oboy.app.features.multiview.Multiview.add(ch); onDismiss() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.GridView, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add to multiview")
                }
            }
            tv.oboy.app.core.ui.controls.TextButton(onClick = { LiveTvRepository.hideChannel(ch); onDismiss() }) {
                Icon(Icons.Outlined.VisibilityOff, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Hide this channel")
            }
            Spacer(Modifier.height(4.dp))
            Text("Add to folder", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val key = LiveTvRepository.favouriteKey(ch)
            tv.oboy.app.core.ui.OboyLazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                items(favourites.folders.keys.toList(), key = { it }) { name ->
                    val inside = key in favourites.folders[name].orEmpty()
                    FilterChip(
                        selected = inside,
                        onClick = { LiveTvRepository.toggleInFolder(name, ch) },
                        label = { Text(name, maxLines = 1) },
                        leadingIcon = if (inside) {
                            { Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                }
                item { NewFolderButton(first = ch) }
            }
            if (AddonLiveTv.isAddon(ch.connectionId)) AddonStreamChoice(ch, onPlay = { LiveTvPlayback.play(it); onDismiss() })
            Spacer(Modifier.height(8.dp))
            Text("TV guide", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val nowSec = LiveGuide.nowSec()
            when {
                loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                programmes.isEmpty() -> Text(
                    if (LiveGuide.supports(ch)) "This channel has no guide." else "This channel has no guide. Add a guide link in Settings to get one.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp),
                )
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(programmes, key = { "${it.startSec}" }) { p ->
                        val live = p.isOn(nowSec)
                        val past = p.endSec <= nowSec
                        val replayable = past && canReplay && (p.hasArchive || nowSec - p.startSec < ch.catchupDays * 86_400L)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(if (live) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
                                .combinedClickable(enabled = live || replayable, onClick = {
                                    LiveTvPlayback.play(if (live) ch else ch.copy(catchup = p, alternatives = emptyList()))
                                    onDismiss()
                                })
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${clock(p.startSec)}", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (past && !replayable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                p.description?.let {
                                    Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            when {
                                live -> Text("LIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                replayable -> Icon(Icons.Outlined.Replay, contentDescription = "Replay", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                !past -> {
                                    val reminders by ProgrammeReminders.list.collectAsState()
                                    val on = reminders.any { it.channelKey == ch.key && it.startSec == p.startSec }
                                    IconButton(onClick = {
                                        val set = ProgrammeReminders.toggle(ch, p)
                                        tv.oboy.app.core.ui.OboyToastController.show(
                                            if (set) "Reminder set for ${clock(p.startSec)}" else "Reminder removed", 2000L,
                                        )
                                    }) {
                                        Icon(
                                            if (on) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationAdd,
                                            contentDescription = if (on) "Remove reminder" else "Remind me",
                                            tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Hidden categories and channels, each with a Show button. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HiddenSheet(onDismiss: () -> Unit) {
    val custom by LiveTvRepository.custom.collectAsState()
    val channels = remember(custom) { LiveTvRepository.hiddenChannels() }
    tv.oboy.app.core.ui.controls.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = tv.oboy.app.core.ui.oboySheetColor()) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            item { Text("Hidden", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            if (custom.hiddenGroups.isNotEmpty()) {
                item { Text("CATEGORIES", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp)) }
                items(custom.hiddenGroups.toList()) { g ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(LiveTvRepository.groupLabel(g), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        tv.oboy.app.core.ui.controls.TextButton(onClick = { LiveTvRepository.unhideGroup(g) }) { Text("Show") }
                    }
                }
            }
            if (custom.hiddenChannels.isNotEmpty()) {
                item { Text("CHANNELS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp)) }
                items(custom.hiddenChannels.toList()) { key ->
                    val name = channels.firstOrNull { LiveTvRepository.favouriteKey(it) == key }?.name ?: key
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        tv.oboy.app.core.ui.controls.TextButton(onClick = { LiveTvRepository.unhideChannel(key) }) { Text("Show") }
                    }
                }
            }
        }
    }
}
