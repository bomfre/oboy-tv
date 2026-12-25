package tv.oboy.app.features.music

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the app shell and the music pages meet: the full player and requests to change page. */
object MusicUi {
    private val _playerOpen = MutableStateFlow(false)
    val playerOpen: StateFlow<Boolean> = _playerOpen.asStateFlow()
    private val _tabRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Someone asked for the Music tab from outside it. */
    val tabRequests: SharedFlow<Unit> = _tabRequests.asSharedFlow()
    private val _libraryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Going back from a page that was opened from Library. */
    val libraryRequests: SharedFlow<Unit> = _libraryRequests.asSharedFlow()
    private val _addonRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Someone asked for the Addons settings page, to add a music addon. */
    val addonRequests: SharedFlow<Unit> = _addonRequests.asSharedFlow()

    /** Whether the full player opens with the lyrics, because that is how it was left. */
    internal var lyricsShown = false

    fun openPlayer() { _playerOpen.value = true }
    fun closePlayer() { _playerOpen.value = false }
    fun showTab() { _tabRequests.tryEmit(Unit) }
    fun showLibrary() { _libraryRequests.tryEmit(Unit) }
    fun openAddons() { closePlayer(); _addonRequests.tryEmit(Unit) }
}
