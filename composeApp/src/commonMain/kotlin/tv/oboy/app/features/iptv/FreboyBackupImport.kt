package tv.oboy.app.features.iptv

import androidx.compose.runtime.Composable
import tv.oboy.app.features.servers.ServerProviders
import tv.oboy.app.features.servers.ServerRepository
import kotlinx.serialization.json.JsonObject

/** Lets the person pick a text file (a backup or a JSON file); [onResult] gets its contents. */
@Composable
internal expect fun rememberTextFileImporter(onResult: (Result<String>) -> Unit): () -> Unit

data class BackupImportResult(val added: Int, val failed: List<String>, val skipped: Int)

/** Brings the playlists of a Freboy TV backup (Settings > Backup in the old app) into Oboy TV. */
object FreboyBackupImport {
    suspend fun import(text: String): BackupImportResult {
        val root = runCatching { iptvJson.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: throw IllegalArgumentException("This isn't a Freboy TV backup file.")
        if (root["format"].str() != "freboy-tv-backup") throw IllegalArgumentException("This isn't a Freboy TV backup file.")
        var added = 0
        var skipped = 0
        val failed = mutableListOf<String>()
        val existing = ServerRepository.uiState.value.connections.map { it.providerId to it.address }.toSet()
        for (p in root["playlists"].objects()) {
            val name = p["name"].str() ?: "Playlist"
            val url = p["url"].str() ?: continue
            val providerId = when (p["kind"].str()) {
                "xtream" -> "xtream"
                "stalker" -> "stalker"
                "m3u" -> "m3u"
                else -> null
            }
            val provider = providerId?.let(ServerProviders::forId)
            if (provider == null) { skipped++; continue }
            if (existing.any { it.first == providerId && it.second.trimEnd('/') == url.trimEnd('/') }) { skipped++; continue }
            val (user, pass) = when (providerId) {
                "xtream" -> (p["username"].str() ?: "") to (p["password"].str() ?: "")
                "stalker" -> (p["username"].str() ?: "") to (p["userAgent"].str() ?: "")
                else -> name to (p["userAgent"].str() ?: "")
            }
            runCatching { ServerRepository.connect(provider, url, user, pass) }
                .onSuccess { added++ }
                .onFailure { failed += name }
        }
        LiveTvRepository.refresh(force = true)
        return BackupImportResult(added, failed, skipped)
    }
}
