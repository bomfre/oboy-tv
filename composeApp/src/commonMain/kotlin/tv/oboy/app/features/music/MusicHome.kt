package tv.oboy.app.features.music

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

data class MusicRows(
    val sections: List<MusicSection> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

/** A page opened inside the Music tab. */
sealed interface MusicPage {
    data class Item(val item: MusicItem) : MusicPage
    data class Playlist(val id: String) : MusicPage
    data object Liked : MusicPage
}

/** Loads what the Music tab shows and remembers which pages are open in it. */
object MusicHome {
    private const val ROW_TIMEOUT_MS = 25_000L
    private const val FRESH_FOR_MS = 60 * 60_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _rows = MutableStateFlow(MusicRows())
    val rows: StateFlow<MusicRows> = _rows.asStateFlow()
    private val _results = MutableStateFlow(MusicRows())
    val results: StateFlow<MusicRows> = _results.asStateFlow()
    private val _pages = MutableStateFlow<List<MusicPage>>(emptyList())
    val pages: StateFlow<List<MusicPage>> = _pages.asStateFlow()

    private var loadedFor: Any? = null
    private var loadedAt = 0L
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var searchedFor: Any? = null

    fun open(page: MusicPage) = _pages.update { if (it.lastOrNull() == page) it else it + page }
    fun back() = _pages.update { it.dropLast(1) }
    fun closePages() { _pages.value = emptyList() }

    /** Loads the rows when the addons or settings changed, when they are old, or when [force] is set. */
    fun refresh(force: Boolean = false) {
        val addons = MusicAddons.enabled()
        val showCatalogue = MusicPreferences.settings.value.showCatalogue
        val signature = addons.map { it.url to it.catalogs } to showCatalogue
        val now = Clock.System.now().toEpochMilliseconds()
        if (!force && loadedFor == signature && (loadJob?.isActive == true || now - loadedAt < FRESH_FOR_MS)) return
        loadedFor = signature
        loadJob?.cancel()
        loadJob = scope.launch {
            _rows.update { it.copy(loading = true, error = null) }
            val loads = buildList {
                if (showCatalogue) add(async { attempt { withTimeoutOrNull(ROW_TIMEOUT_MS) { MusicCatalogue.charts() } ?: throw slow() } })
                addons.forEach { addon ->
                    addon.catalogs.forEach { catalog ->
                        add(async { attempt { listOfNotNull(withTimeoutOrNull(ROW_TIMEOUT_MS) { MusicAddons.catalog(addon, catalog) }) } })
                    }
                }
                if (showCatalogue) add(async { attempt { listOfNotNull(withTimeoutOrNull(ROW_TIMEOUT_MS) { MusicCatalogue.genres() }).filterNot { it.isEmpty } } })
            }.awaitAll()
            val sections = loads.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.key }
            val error = loads.firstNotNullOfOrNull { it.exceptionOrNull() }
            loadedAt = if (error == null) Clock.System.now().toEpochMilliseconds() else 0L
            _rows.value = MusicRows(sections, error = if (sections.isEmpty() && error != null) readable(error) else null)
        }
    }

    fun search(query: String) {
        val signature = Triple(query, MusicAddons.enabled().map { it.url }, MusicPreferences.settings.value.showCatalogue)
        if (signature == searchedFor && searchJob?.isActive != true && _results.value.sections.isNotEmpty()) return
        searchedFor = signature
        searchJob?.cancel()
        if (query.isBlank()) {
            _results.value = MusicRows()
            return
        }
        searchJob = scope.launch {
            _results.update { it.copy(loading = true, error = null) }
            delay(350)
            val loads = coroutineScope {
                buildList {
                    if (MusicPreferences.settings.value.showCatalogue) {
                        add(async { attempt { withTimeoutOrNull(ROW_TIMEOUT_MS) { MusicCatalogue.search(query) } ?: throw slow() } })
                    }
                    MusicAddons.enabled().forEach { addon ->
                        add(async { attempt { withTimeoutOrNull(ROW_TIMEOUT_MS) { MusicAddons.search(addon, query) } ?: throw slow() } })
                    }
                }.awaitAll()
            }
            val sections = loads.flatMap { it.getOrDefault(emptyList()) }
            val error = loads.firstNotNullOfOrNull { it.exceptionOrNull() }
            _results.value = MusicRows(sections, error = if (sections.isEmpty() && error != null) readable(error) else null)
        }
    }

    internal suspend fun load(item: MusicItem): Result<MusicPageContent> = attempt {
        withTimeoutOrNull(ROW_TIMEOUT_MS) {
            if (item.source == CATALOGUE_SOURCE) MusicCatalogue.page(item) else MusicAddons.page(item)
        } ?: throw slow()
    }.recoverCatching { throw MusicAddonException(readable(it)) }

    private fun slow() = MusicAddonException("This took too long to answer. Try again.")

    private fun readable(error: Throwable): String =
        (error as? MusicAddonException)?.message ?: "Music couldn't be loaded. Check your connection and try again."
}
