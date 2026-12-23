package tv.oboy.app.features.sports

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import tv.oboy.app.features.servers.ServerStorage
import kotlin.coroutines.coroutineContext

/** A card shown over the app: a followed game is about to start, or a followed team scored. */
data class SportsPopup(val id: String, val event: SportEvent, val title: String, val text: String, val goal: Boolean)

/**
 * Watches the games of the teams you follow while the app is open: a pop-up before kick-off and when
 * they score, plus phone notifications scheduled for kick-off so they arrive with the app closed too.
 */
object SportsAlerts {
    private val _popup = MutableStateFlow<SportsPopup?>(null)
    val popup: StateFlow<SportsPopup?> = _popup.asStateFlow()

    private const val PREFS_SHOWN = "sports.alerts.shown"
    private val shown: MutableSet<String> =
        ServerStorage.read(PREFS_SHOWN)?.split('\n')?.filter { it.isNotBlank() }?.toMutableSet() ?: mutableSetOf()

    fun dismiss() { _popup.value = null }

    private fun markShown(id: String) {
        shown += id
        // Keep the list short: only recent ids matter.
        val keep = shown.toList().takeLast(300)
        ServerStorage.write(PREFS_SHOWN, keep.joinToString("\n"))
    }

    /** Runs for as long as the app's main screen is open. */
    suspend fun run() {
        while (coroutineContext.isActive) {
            val s = SportsRepository.settings.value
            if (s.teams.isNotEmpty()) {
                SportsRepository.refreshFollowed(force = true)
                checkKickOffs()
                scheduleNotifications()
            }
            val anyLive = SportsRepository.followed.value.any { it.state == MatchState.LIVE }
            delay(if (anyLive) 45_000 else 120_000)
        }
    }

    private fun title(e: SportEvent) =
        if (e.headToHead) "${e.home!!.short} v ${e.away!!.short}" else e.name

    private fun checkKickOffs() {
        val s = SportsRepository.settings.value
        if (!s.alertBeforeGames) return
        val now = SportsRepository.nowSec()
        val window = s.alertMinutes.coerceIn(0, 180) * 60L
        val soon = SportsRepository.followed.value.firstOrNull {
            it.state == MatchState.PRE && it.startSec - now in 0..window && "ko:${it.key}" !in shown
        } ?: return
        markShown("ko:${soon.key}")
        val mins = ((soon.startSec - now) / 60).coerceAtLeast(0)
        _popup.value = SportsPopup(
            id = "ko:${soon.key}",
            event = soon,
            title = title(soon),
            text = if (mins <= 1) "Starting now · ${soon.leagueName}" else "Starts in $mins min · ${soon.leagueName}",
            goal = false,
        )
    }

    /** Called with the followed games before and after a refresh, to spot new goals. */
    internal fun onFollowedUpdated(before: List<SportEvent>, after: List<SportEvent>) {
        val s = SportsRepository.settings.value
        if (!s.scorePopups || s.hideScores) return
        val old = before.associateBy { it.key }
        for (e in after) {
            if (e.state != MatchState.LIVE || !e.headToHead) continue
            val prev = old[e.key] ?: continue
            if (prev.state != MatchState.LIVE && prev.state != MatchState.PRE) continue
            val scorer = listOf(e.home!! to prev.home, e.away!! to prev.away).firstOrNull { (now, was) ->
                val n = now.score?.toIntOrNull() ?: return@firstOrNull false
                val w = was?.score?.toIntOrNull() ?: 0
                n > w && s.teams.any { it.league == e.league.id && it.id == now.id }
            }?.first ?: continue
            val id = "goal:${e.key}:${e.home.score}-${e.away.score}"
            if (id in shown) continue
            markShown(id)
            val text = "${e.home.short} ${e.home.score ?: 0} – ${e.away.score ?: 0} ${e.away.short}" + (e.detail?.let { " · $it" } ?: "")
            _popup.value = SportsPopup(id, e, "${scorer.short} scored!", text, goal = true)
            SportsNotifier.showNow(id, "${scorer.short} scored!", text)
        }
    }

    private fun scheduleNotifications() {
        val s = SportsRepository.settings.value
        if (!s.alertBeforeGames) {
            SportsNotifier.schedule(emptyList())
            return
        }
        val now = SportsRepository.nowSec()
        val lead = s.alertMinutes.coerceIn(0, 180) * 60L
        val list = SportsRepository.followed.value
            .filter { it.state == MatchState.PRE && it.startSec - lead > now }
            .take(20)
            .map { e ->
                SportsNotification(
                    id = "ko:${e.key}",
                    title = title(e),
                    text = "Starts in ${s.alertMinutes} min · ${e.leagueName}",
                    atEpochMs = (e.startSec - lead) * 1000,
                )
            }
        SportsNotifier.schedule(list)
    }
}

data class SportsNotification(val id: String, val title: String, val text: String, val atEpochMs: Long)

/** Phone notifications for sports. */
internal expect object SportsNotifier {
    /** Replaces the scheduled kick-off notifications with [list]. */
    fun schedule(list: List<SportsNotification>)
    fun showNow(id: String, title: String, text: String)
}
