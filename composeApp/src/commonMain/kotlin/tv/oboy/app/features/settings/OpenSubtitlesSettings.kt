package tv.oboy.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import tv.oboy.app.core.ui.controls.Button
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tv.oboy.app.features.opensubtitles.OpenSubtitles

/** OpenSubtitles: an optional account and key. The app works without either and ships with no key. */
@Composable
internal fun OpenSubtitlesSettingsCard() {
    val saved by OpenSubtitles.settings.collectAsState()
    var key by remember(saved) { mutableStateOf(saved.apiKey) }
    var user by remember(saved) { mutableStateOf(saved.username) }
    var pass by remember(saved) { mutableStateOf(saved.password) }
    var langs by remember(saved) { mutableStateOf(saved.languages.joinToString(", ")) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("OpenSubtitles", style = MaterialTheme.typography.titleMedium)
        Text(
            "Find and download subtitles from the player. It works with nothing filled in. Sign in with your " +
                "OpenSubtitles account if you like; it is optional.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("User name (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        SettingsSecretTextField(value = pass, onValueChange = { pass = it }, label = "Password (optional)", modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = langs, onValueChange = { langs = it }, label = { Text("Languages, e.g. en, am, ar") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        var advanced by remember { mutableStateOf(saved.apiKey.isNotBlank()) }
        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide advanced" else "Advanced: API key") }
        if (advanced) {
            Text(
                "Optional. With your own free opensubtitles.com key the app uses the newer service first and can check your sign-in.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SettingsSecretTextField(value = key, onValueChange = { key = it }, label = "API key", modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { uri.openUri("https://www.opensubtitles.com/en/consumers") }) { Text("Get a free key") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = {
                OpenSubtitles.save(
                    saved.copy(
                        apiKey = key, username = user, password = pass,
                        languages = langs.split(',', ' ').map { it.trim().lowercase() }.filter { it.length in 2..3 }.ifEmpty { listOf("en") },
                    ),
                )
                busy = true
                status = "Testing…"
                scope.launch {
                    status = OpenSubtitles.test().fold({ it }, { it.message ?: "Test failed." })
                    busy = false
                }
            }) { Text("Save and test") }
        }
        if (user.isBlank()) {
            TextButton(onClick = { uri.openUri("https://www.opensubtitles.org/en/newuser") }) { Text("Create a free account") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(2.dp))
    }
}
