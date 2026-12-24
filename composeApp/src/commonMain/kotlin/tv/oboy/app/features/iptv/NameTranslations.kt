package tv.oboy.app.features.iptv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.Switch
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import tv.oboy.app.core.platform.OboyFiles
import tv.oboy.app.features.ai.AiTranslate

/**
 * Category and channel names translated with the person's own AI service (Settings > Integrations).
 * Only names written in another script are sent, and each one only once.
 */
object NameTranslations {
    private const val FOLDER = "live_channels"
    private const val FILE = "translated-names.json"

    @Serializable
    data class Saved(
        val showGroups: Boolean = false,
        val showChannels: Boolean = false,
        val names: Map<String, String> = emptyMap(),
    )

    private val _state = MutableStateFlow(load())
    val state: StateFlow<Saved> = _state.asStateFlow()

    private fun load(): Saved = OboyFiles.readAppFile(FOLDER, FILE)?.let {
        runCatching { iptvJson.decodeFromString(Saved.serializer(), it.decodeToString()) }.getOrNull()
    } ?: Saved()

    private fun save(s: Saved) {
        _state.value = s
        runCatching { OboyFiles.writeAppFile(FOLDER, FILE, iptvJson.encodeToString(Saved.serializer(), s).encodeToByteArray()) }
        LiveTvRepository.parentalChanged()
    }

    fun setShowGroups(on: Boolean) = save(_state.value.copy(showGroups = on))
    fun setShowChannels(on: Boolean) = save(_state.value.copy(showChannels = on))
    fun clear() = save(_state.value.copy(names = emptyMap()))

    fun group(name: String): String? = _state.value.takeIf { it.showGroups }?.names?.get(name)
    fun channel(name: String): String? = _state.value.takeIf { it.showChannels }?.names?.get(name)
    val channelsOn: Boolean get() = _state.value.showChannels && _state.value.names.isNotEmpty()

    /** True when a name uses letters outside the Latin alphabet, e.g. Arabic, Amharic, Cyrillic. */
    fun needsTranslation(name: String): Boolean = name.any { it.isLetter() && it.code > 0x24F }

    /** Translates the names not done yet. Returns how many were done. */
    suspend fun translateNow(onProgress: (String) -> Unit): Int {
        val s = _state.value
        val channels = LiveTvRepository.allChannelsUnfiltered()
        val wanted = buildList {
            if (s.showGroups) addAll(channels.map { it.group }.distinct())
            if (s.showChannels) addAll(channels.map { it.name })
        }.distinct().filter { needsTranslation(it) && it !in s.names }
        if (wanted.isEmpty()) return 0
        var names = s.names
        var done = 0
        wanted.chunked(60).forEach { batch ->
            onProgress("Translating ${done + 1}–${done + batch.size} of ${wanted.size}…")
            val out = AiTranslate.translateLines(batch, kind = "TV channel or category name")
            names = names + batch.zip(out).filter { it.second.isNotBlank() }
            done += batch.size
            save(_state.value.copy(names = names))
        }
        return done
    }
}

@Composable
fun NameTranslationSettings(modifier: Modifier = Modifier) {
    val s by NameTranslations.state.collectAsState()
    val ai by AiTranslate.settings.collectAsState()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Translated names", style = MaterialTheme.typography.titleSmall)
        Text(
            if (ai.ready) "Names in another script are translated into ${ai.targetLanguage} with ${ai.service.label}, using your own key."
            else "Needs a translation service with your own key: set one up in Settings > Integrations > AI translation.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Category names", Modifier.weight(1f))
            Switch(checked = s.showGroups, onCheckedChange = NameTranslations::setShowGroups)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Channel names", Modifier.weight(1f))
            Switch(checked = s.showChannels, onCheckedChange = NameTranslations::setShowChannels)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                enabled = ai.ready && !busy && (s.showGroups || s.showChannels),
                onClick = {
                    busy = true
                    scope.launch {
                        status = runCatching { NameTranslations.translateNow { status = it } }.fold(
                            { if (it == 0) "Everything is already translated." else "Translated $it names." },
                            { "Couldn't translate: ${it.message}" },
                        )
                        busy = false
                    }
                },
            ) { Text("Translate now") }
            if (s.names.isNotEmpty()) TextButton(onClick = { NameTranslations.clear(); status = "Translations removed." }) { Text("Remove translations") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
