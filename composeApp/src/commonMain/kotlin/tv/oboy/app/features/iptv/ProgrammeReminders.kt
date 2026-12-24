package tv.oboy.app.features.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import tv.oboy.app.core.ui.controls.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import tv.oboy.app.features.servers.ServerStorage

@Serializable
data class ProgrammeReminder(
    val channelKey: String,
    val channelName: String,
    val connectionId: String,
    val title: String,
    val startSec: Long,
) {
    val id: String get() = "$channelKey@$startSec"
}

/** Programme reminders, as in Freboy TV: a pop-up with a Watch button when a programme you picked starts. */
object ProgrammeReminders {
    private const val KEY = "iptv.reminders"
    private val _list = MutableStateFlow<List<ProgrammeReminder>>(emptyList())
    val list: StateFlow<List<ProgrammeReminder>> = _list.asStateFlow()
    private val _due = MutableStateFlow<ProgrammeReminder?>(null)
    val due: StateFlow<ProgrammeReminder?> = _due.asStateFlow()
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _list.value = ServerStorage.read(KEY)?.let {
            runCatching { iptvJson.decodeFromString(ListSerializer(ProgrammeReminder.serializer()), it) }.getOrNull()
        }.orEmpty()
    }

    private fun save(list: List<ProgrammeReminder>) {
        _list.value = list
        ServerStorage.write(KEY, iptvJson.encodeToString(ListSerializer(ProgrammeReminder.serializer()), list))
    }

    fun has(channel: LiveChannel, p: LiveProgramme): Boolean {
        ensureLoaded()
        return _list.value.any { it.channelKey == channel.key && it.startSec == p.startSec }
    }

    fun toggle(channel: LiveChannel, p: LiveProgramme): Boolean {
        ensureLoaded()
        val on = has(channel, p)
        save(
            if (on) _list.value.filterNot { it.channelKey == channel.key && it.startSec == p.startSec }
            else _list.value + ProgrammeReminder(channel.key, channel.name, channel.connectionId, p.title, p.startSec),
        )
        return !on
    }

    fun dismiss() {
        _due.value = null
    }

    /** Checks every 20 seconds; a reminder fires a minute before its programme starts. */
    suspend fun run() {
        ensureLoaded()
        while (true) {
            val now = LiveGuide.nowSec()
            val (fire, keep) = _list.value.partition { it.startSec - now <= 60 }
            if (fire.isNotEmpty()) {
                save(keep)
                // Show the latest one that hasn't long passed.
                fire.filter { now - it.startSec < 30 * 60 }.maxByOrNull { it.startSec }?.let { _due.value = it }
            }
            delay(20_000)
        }
    }

    fun watch(r: ProgrammeReminder) {
        dismiss()
        val channel = LiveTvRepository.allChannels(r.connectionId).firstOrNull { it.key == r.channelKey }
            ?: LiveTvRepository.allChannels().firstOrNull { it.key == r.channelKey }
            ?: return
        LiveTvPlayback.play(channel)
    }
}

/** The reminder pop-up, shown over whatever is on screen. */
@Composable
fun ProgrammeReminderHost() {
    LaunchedEffect(Unit) { ProgrammeReminders.run() }
    val due by ProgrammeReminders.due.collectAsState()
    val r = due ?: return
    LaunchedEffect(r.id) {
        delay(60_000)
        if (ProgrammeReminders.due.value?.id == r.id) ProgrammeReminders.dismiss()
    }
    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, 24), properties = PopupProperties(focusable = false)) {
        Column(
            Modifier.statusBarsPadding().padding(horizontal = 12.dp).widthIn(max = 520.dp).fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)).background(Color(0xF2141A2A))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp)).padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.NotificationsActive, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(8.dp))
                Text(
                    r.title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
            }
            Text("Starting now on ${r.channelName}", color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = ProgrammeReminders::dismiss) { Text("Dismiss") }
                Spacer(Modifier.size(6.dp))
                FilledTonalButton(onClick = { ProgrammeReminders.watch(r) }) { Text("Watch") }
            }
        }
    }
}
