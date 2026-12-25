package tv.oboy.app.features.music

import kotlinx.serialization.Serializable

/** Where a song, album, artist or playlist comes from: the built-in catalogue or one music addon. */
internal const val CATALOGUE_SOURCE = "catalogue"
/** Marks the person's own playlists where they are shown next to albums. */
internal const val LOCAL_SOURCE = "local"
/** Marks a stream that is a file on this device. */
internal const val DOWNLOAD_SOURCE = "download"

@Serializable
data class MusicTrack(
    val source: String,
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val artwork: String? = null,
    val isrc: String? = null,
    val artistId: String? = null,
    /** A link the addon sent with the song itself. It can expire, so it is never saved. */
    val streamUrl: String? = null,
    /** The catalogue's 30-second sample. It can expire too. */
    val previewUrl: String? = null,
) {
    val key: String get() = "$source:$id"

    /** The song as it is kept in playlists and the history. */
    fun forStorage(): MusicTrack = copy(streamUrl = null, previewUrl = null)
}

enum class MusicItemKind { ALBUM, ARTIST, PLAYLIST, GENRE }

/** An album, artist, playlist or genre that can be opened. */
@Serializable
data class MusicItem(
    val kind: MusicItemKind,
    val source: String,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artwork: String? = null,
) {
    val key: String get() = "$source:$kind:$id"
}

/** What an album, artist, playlist or genre page shows. */
data class MusicPageContent(
    val item: MusicItem,
    val tracks: List<MusicTrack> = emptyList(),
    val sections: List<MusicSection> = emptyList(),
)

/** A titled row of songs or of albums, artists and playlists. */
data class MusicSection(
    val key: String,
    val title: String,
    val tracks: List<MusicTrack> = emptyList(),
    val items: List<MusicItem> = emptyList(),
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && items.isEmpty()
}

@Serializable
data class MusicPlaylist(
    val id: String,
    val name: String,
    val tracks: List<MusicTrack> = emptyList(),
)

/** A link that can be played, with what the addon said about it. */
data class MusicStream(
    val url: String,
    val mimeType: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val sourceName: String = "",
    val quality: String = "",
    val addonId: String? = null,
    val isPreview: Boolean = false,
    /** Null when the addon didn't say enough to tell. */
    val lossless: Boolean? = null,
)

enum class MusicQuality(val label: String) {
    BEST("Lossless first"),
    LOSSLESS_ONLY("Lossless only"),
    HIGH("High"),
    DATA_SAVER("Data saver"),
}

@Serializable
data class MusicSettings(
    val showCatalogue: Boolean = true,
    val playPreviews: Boolean = true,
    val autoplaySimilar: Boolean = true,
    val keepHistory: Boolean = true,
    val quality: MusicQuality = MusicQuality.BEST,
    /** Ask addons in the person's order even for a song that was found in one of them. */
    val strictAddonOrder: Boolean = true,
    /** Sources in the order their search results are shown; ones that aren't listed come last. */
    val searchOrder: List<String> = emptyList(),
    /** Sources that a search of everything leaves out. */
    val searchSkips: Set<String> = emptySet(),
    /** Lyrics light up word by word when the song has that timing; off keeps to whole lines. */
    val lyricsWordByWord: Boolean = true,
)

@Serializable
data class MusicQualityOption(val value: String, val label: String)

@Serializable
data class MusicAddonCatalog(val id: String, val type: String, val name: String)

/** One installed music addon, with what its manifest said when it was last read. */
@Serializable
data class MusicAddon(
    val url: String,
    val id: String,
    val name: String,
    val version: String = "",
    val description: String = "",
    val icon: String? = null,
    val enabled: Boolean = true,
    val resources: List<String> = emptyList(),
    val catalogs: List<MusicAddonCatalog> = emptyList(),
    /** The addon's own settings, sent with every request, as its manifest declares them. */
    val defaults: Map<String, String> = emptyMap(),
    val qualityOptions: List<MusicQualityOption> = emptyList(),
    /** The quality picked for this addon; null follows the music settings. */
    val pickedQuality: String? = null,
    /** An addon can allow listening only; its songs are then never saved to the device. */
    val allowsDownloads: Boolean = true,
) {
    /** The address, not the manifest id, tells addons apart: two copies of one addon can hold different logins. */
    val source: String get() = "addon:$url"

    fun has(resource: String): Boolean = resources.any { it.equals(resource, ignoreCase = true) }
}
