package tv.oboy.app.features.iptv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import tv.oboy.app.core.ui.controls.AlertDialog
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import tv.oboy.app.features.servers.ServerStorage

/** What to do when a channel won't start. */
enum class FailoverChoice(val label: String) { SWITCH("Switch to another source"), ASK("Ask me"), STAY("Stay and show an error") }

@Serializable
data class LiveBehaviour(
    /** Hours between automatic playlist refreshes; 0 = only when you refresh yourself. */
    val refreshHours: Int = 12,
    val failover: String = FailoverChoice.SWITCH.name,
) {
    val failoverChoice: FailoverChoice get() = runCatching { FailoverChoice.valueOf(failover) }.getOrDefault(FailoverChoice.SWITCH)
}

object LiveTvBehaviour {
    private const val KEY = "iptv.live.behaviour"
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<LiveBehaviour> = _settings.asStateFlow()

    private fun load(): LiveBehaviour = ServerStorage.read(KEY)?.let {
        runCatching { iptvJson.decodeFromString(LiveBehaviour.serializer(), it) }.getOrNull()
    } ?: LiveBehaviour()

    fun reload() { _settings.value = load() }

    fun update(transform: (LiveBehaviour) -> LiveBehaviour) {
        val next = transform(_settings.value)
        _settings.value = next
        ServerStorage.write(KEY, iptvJson.encodeToString(LiveBehaviour.serializer(), next))
    }

    /** Lists older than this are refreshed quietly; null = never on their own. */
    fun maxAgeSec(): Long? = _settings.value.refreshHours.takeIf { it > 0 }?.let { it * 3600L }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    /** Refreshes the playlists in the background while the app stays open. */
    fun startAutoRefresh() {
        if (started) return
        started = true
        scope.launch {
            while (true) {
                delay(15 * 60_000L)
                LiveTvRepository.refreshStale()
            }
        }
    }

    /** A channel that failed while "Ask me" is chosen, with the copies still to try. */
    data class Pending(val channel: LiveChannel, val rest: List<LiveChannel>, val error: String?)
    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending.asStateFlow()
    fun ask(p: Pending) { _pending.value = p }
    fun dismiss() { _pending.value = null }
}

@Composable
fun LiveFailoverHost() {
    val p by LiveTvBehaviour.pending.collectAsState()
    val pending = p ?: return
    AlertDialog(
        onDismissRequest = LiveTvBehaviour::dismiss,
        title = { Text("${pending.channel.name} won't play") },
        text = {
            Text(
                (pending.error?.let { "$it\n\n" } ?: "") +
                    "This channel is also in ${pending.rest.size} other source" + (if (pending.rest.size == 1) "" else "s") +
                    " (" + pending.rest.joinToString { it.sourceName } + "). Try it from there?",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                LiveTvBehaviour.dismiss()
                val first = pending.rest.first()
                LiveTvPlayback.play(first.copy(alternatives = pending.rest.drop(1)), userChose = true)
            }) { Text("Try ${pending.rest.first().sourceName}") }
        },
        dismissButton = { TextButton(onClick = LiveTvBehaviour::dismiss) { Text("Stay") } },
    )
}

/** Settings > Media servers: refresh interval and the "won't play" choice. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveBehaviourSettings(modifier: Modifier = Modifier) {
    val s by LiveTvBehaviour.settings.collectAsState()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Refresh playlists automatically", style = MaterialTheme.typography.titleSmall)
        Text(
            "Channel lists are downloaded again in the background when they are older than this. Addon lists change with the day's games, so they refresh every 30 minutes.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Off", 6 to "Every 6 h", 12 to "Every 12 h", 24 to "Daily", 72 to "Every 3 days").forEach { (h, label) ->
                FilterChip(selected = s.refreshHours == h, onClick = { LiveTvBehaviour.update { it.copy(refreshHours = h) } }, label = { Text(label) })
            }
        }
        Text("When a channel won't play", style = MaterialTheme.typography.titleSmall)
        Text(
            "If the same channel is in more than one of your playlists, Oboy TV can try the other copy.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FailoverChoice.entries.forEach { c ->
                FilterChip(selected = s.failoverChoice == c, onClick = { LiveTvBehaviour.update { it.copy(failover = c.name) } }, label = { Text(c.label) })
            }
        }
    }
}
