package tv.oboy.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tv.oboy.app.features.opensubtitles.OpenSubtitles
import tv.oboy.app.features.opensubtitles.SubtitleResult

/** Finds subtitles on OpenSubtitles for what is playing and loads the one picked. */
@Composable
internal fun OpenSubtitlesSearchPanel(
    visible: Boolean,
    title: String,
    season: Int?,
    episode: Int?,
    imdbId: String?,
    onPicked: (AddonSubtitle) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialQuery = remember(title, season, episode) {
        val clean = title
            .replace(Regex("""\[[^]]*]|\([^)]*\)|\|[^|]*\|"""), " ")
            .replace(Regex("""^\s*[A-Za-z0-9+\-]{1,8}\s*[|:]\s*"""), "") // IPTV prefixes like "MULTI | " or "EN: "
            .replace(Regex("""\s*[-–]\s*(19|20)\d{2}\s*$"""), "") // trailing " - 1998"
            .replace(Regex("\\s+"), " ").trim()
        if (season != null && episode != null) "$clean S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}" else clean
    }
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf<List<SubtitleResult>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var fetching by remember { mutableStateOf<String?>(null) }
    val ai by tv.oboy.app.features.ai.AiTranslate.settings.collectAsState()
    var translate by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()

    fun run(useImdb: Boolean) {
        loading = true
        message = null
        scope.launch {
            runCatching {
                OpenSubtitles.search(query, if (useImdb) season else null, if (useImdb) episode else null, if (useImdb) imdbId else null)
            }.onSuccess {
                results = it
                if (it.isEmpty()) message = "No subtitles found. Try a shorter title or another language in Settings > Integrations."
            }.onFailure { message = it.message ?: "Search failed." }
            loading = false
        }
    }

    LaunchedEffect(visible, initialQuery) { if (visible && results.isEmpty()) run(useImdb = true) }

    PlayerOverlayScaffold(
        visible = visible,
        onDismiss = onDismiss,
        overlayTint = Color.Black.copy(alpha = 0.72f),
        contentPadding = PaddingValues(start = 40.dp, end = 40.dp, top = 24.dp, bottom = 24.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Download subtitles", color = Color.White, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Film or show, e.g. Name S01E02") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { run(useImdb = false) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.7f), unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    ),
                )
                IconButton(onClick = { run(useImdb = false) }) { Icon(Icons.Default.Search, "Search", tint = Color.White) }
            }
            Text(
                "From OpenSubtitles · languages: ${OpenSubtitles.settings.value.languages.joinToString()}",
                color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            if (ai.ready) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { translate = !translate }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tv.oboy.app.core.ui.controls.Checkbox(checked = translate, onCheckedChange = { translate = it })
                    Text(
                        "Translate into ${ai.targetLanguage} with ${ai.service.label}",
                        color = Color.White, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                Text(
                    "Tip: set up AI translation in Settings > Integrations to get subtitles in any language.",
                    color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.bodySmall,
                )
            }
            progress?.let { p ->
                androidx.compose.material3.LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                Text("Translating… ${(p * 100).toInt()}%", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                    message != null && results.isEmpty() -> Text(message!!, color = Color.White, modifier = Modifier.align(Alignment.Center))
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        message?.let { m -> item { Text(m, color = Color(0xFFFFB4A9)) } }
                        items(results, key = { it.id }) { r ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable(enabled = fetching == null) {
                                        fetching = r.id
                                        scope.launch {
                                            val useAi = translate && ai.ready
                                            progress = if (useAi) 0f else null
                                            runCatching {
                                                if (useAi) OpenSubtitles.fetchTranslated(r) { progress = it } else OpenSubtitles.fetch(r)
                                            }
                                                .onSuccess { url ->
                                                    onPicked(
                                                        AddonSubtitle(
                                                            id = "opensubtitles:${r.id}" + if (useAi) ":ai" else "",
                                                            url = url,
                                                            language = if (useAi) ai.targetLanguage else r.language,
                                                            display = if (useAi) "${ai.targetLanguage} (AI) · ${r.name}" else r.name,
                                                            addonName = if (useAi) "AI translation" else "OpenSubtitles",
                                                            title = r.name,
                                                        ),
                                                    )
                                                    onDismiss()
                                                }
                                                .onFailure { message = it.message ?: "Download failed." }
                                            fetching = null
                                            progress = null
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    r.language.uppercase().take(3),
                                    color = Color.Black,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White).padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        buildString {
                                            append("${r.downloads} downloads · ${r.format}")
                                            if (r.hearingImpaired) append(" · hearing impaired")
                                        },
                                        color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (fetching == r.id) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                                else Icon(Icons.Default.Download, "Download", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
