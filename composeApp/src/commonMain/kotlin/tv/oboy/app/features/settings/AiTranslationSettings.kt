package tv.oboy.app.features.settings

import tv.oboy.app.core.ui.oboyHorizontalScroll

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import tv.oboy.app.core.ui.controls.Button
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tv.oboy.app.features.ai.AiService
import tv.oboy.app.features.ai.AiSettings
import tv.oboy.app.features.ai.AiTranslate

/** Integrations card: the person's own AI service for translating subtitles. */
@Composable
internal fun AiTranslationSettingsCard() {
    val saved by AiTranslate.settings.collectAsState()
    var draft by remember(saved) { mutableStateOf(saved) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("AI translation", style = MaterialTheme.typography.titleMedium)
        Text(
            "Translate subtitles into your language with your own AI service and key. In the player, open " +
                "Subtitles > Download subtitles and tick Translate. Your key stays on this device.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.oboyHorizontalScroll(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiService.entries.forEach { svc ->
                FilterChip(selected = draft.service == svc, onClick = { draft = draft.copy(service = svc) }, label = { Text(svc.label) })
            }
        }
        if (draft.service != AiService.NONE) {
            if (draft.service == AiService.CUSTOM || draft.service == AiService.LIBRE) {
                OutlinedTextField(
                    draft.serverUrl, { draft = draft.copy(serverUrl = it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (draft.service == AiService.LIBRE) "Server address" else "Base address, e.g. http://192.168.1.5:11434/v1") },
                )
            }
            OutlinedTextField(
                draft.apiKey, { draft = draft.copy(apiKey = it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(if (draft.service == AiService.LIBRE || draft.service == AiService.CUSTOM) "API key (if it needs one)" else "API key") },
                visualTransformation = PasswordVisualTransformation(),
            )
            if (draft.service != AiService.LIBRE) {
                OutlinedTextField(
                    draft.model, { draft = draft.copy(model = it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Model") },
                    placeholder = { Text(draft.service.defaultModel.ifEmpty { "Model name" }) },
                )
            }
            OutlinedTextField(
                draft.targetLanguage, { draft = draft.copy(targetLanguage = it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text("Translate into") },
                placeholder = { Text("e.g. Amharic, English, French") },
            )
            draft.service.keyUrl?.let { url -> TextButton(onClick = { runCatching { uri.openUri(url) } }) { Text("Get a key for ${draft.service.label}") } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !testing,
                onClick = {
                    val s = draft.copy(targetLanguage = draft.targetLanguage.trim().ifEmpty { "English" })
                    AiTranslate.save(s)
                    if (!s.ready) {
                        status = if (s.service == AiService.NONE) "AI translation is off." else "Saved. Fill in the missing details to use it."
                        return@Button
                    }
                    testing = true
                    status = "Testing…"
                    scope.launch {
                        status = runCatching { AiTranslate.test(s) }.fold(
                            { "Works. Sample: \"$it\"" },
                            { "Saved, but the test failed: ${it.message}" },
                        )
                        testing = false
                    }
                },
            ) { Text("Save and test") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Suppress("unused")
private fun AiSettings.summary(): String = if (ready) "${service.label} → $targetLanguage" else "Off"
