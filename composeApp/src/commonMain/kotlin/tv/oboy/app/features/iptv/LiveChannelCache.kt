package tv.oboy.app.features.iptv

import kotlinx.serialization.Serializable
import tv.oboy.app.core.platform.OboyFiles
import kotlin.time.Clock

/** Saves each source's channel list on the device, so Live TV opens without downloading it again. */
internal object LiveChannelCache {
    private const val FOLDER = "live_channels"

    @Serializable
    private data class Saved(
        val savedAt: Long,
        val address: String,
        val channels: List<Row>,
    )

    @Serializable
    private data class Row(
        val id: String,
        val name: String,
        val logo: String? = null,
        val group: String,
        val number: Int? = null,
        val key: String,
        val ref: String,
        val epgId: String? = null,
        val catchupDays: Int = 0,
        val userAgent: String? = null,
        val about: String? = null,
    )

    /** An addon's id is its web address, which can't be a file name. */
    private fun fileName(c: LiveFeed): String =
        if (c.addon == null) "${c.id}.json" else "addon-${fnv(c.id)}.json"

    private fun fnv(text: String): String {
        var h = 0xcbf29ce484222325uL
        for (b in text.encodeToByteArray()) h = (h xor b.toUByte().toULong()) * 0x100000001b3uL
        return h.toString(16)
    }

    fun write(c: LiveFeed, channels: List<LiveChannel>) {
        val saved = Saved(
            savedAt = Clock.System.now().epochSeconds,
            address = c.address,
            channels = channels.map {
                Row(it.id, it.name, it.logo, it.group, it.number, it.key, it.ref, it.epgId, it.catchupDays, it.userAgent, it.about)
            },
        )
        OboyFiles.writeAppFile(FOLDER, fileName(c), iptvJson.encodeToString(Saved.serializer(), saved).encodeToByteArray())
    }

    /** The saved list and its age in seconds; null when nothing is saved or the source's address changed. */
    fun read(c: LiveFeed): Pair<Long, List<LiveChannel>>? {
        val bytes = OboyFiles.readAppFile(FOLDER, fileName(c)) ?: return null
        val saved = runCatching { iptvJson.decodeFromString(Saved.serializer(), bytes.decodeToString()) }.getOrNull() ?: return null
        if (saved.address != c.address || saved.channels.isEmpty()) return null
        val age = Clock.System.now().epochSeconds - saved.savedAt
        return age to saved.channels.map {
            LiveChannel(
                id = it.id, connectionId = c.id, sourceName = c.name, name = it.name, logo = it.logo,
                group = it.group, number = it.number, key = it.key, ref = it.ref, epgId = it.epgId,
                catchupDays = it.catchupDays, userAgent = it.userAgent, about = it.about,
            )
        }
    }
}
