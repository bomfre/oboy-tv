package tv.oboy.app.features.streams

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.servers.ServerStorage

/**
 * Limits for streams picked automatically: lowest and highest quality, and the largest file.
 * The defaults apply until any limit is chosen; from then on all three are stored, null included.
 */
data class StreamAutoPlayLimitSettings(
    /** Lowest vertical resolution (720 for 720p); null for any. */
    val minQuality: Int? = null,
    /** Highest vertical resolution; null for unlimited. */
    val maxQuality: Int? = 1080,
    /** Largest file in gigabytes; null for unlimited. */
    val maxSizeGb: Int? = 3,
)

object StreamAutoPlayLimits {
    private const val KEY = "autoplay.limits"
    val qualityOptions = listOf(480, 720, 1080, 1440, 2160)
    val sizeOptions = listOf(1, 2, 3, 4, 5, 8, 10, 15, 20)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<StreamAutoPlayLimitSettings> = _settings.asStateFlow()

    private fun load(): StreamAutoPlayLimitSettings {
        val parts = ServerStorage.read(KEY)?.split('|') ?: return StreamAutoPlayLimitSettings()
        return StreamAutoPlayLimitSettings(
            minQuality = parts.getOrNull(0)?.toIntOrNull(),
            maxQuality = parts.getOrNull(1)?.toIntOrNull(),
            maxSizeGb = parts.getOrNull(2)?.toIntOrNull(),
        )
    }

    fun reload() { _settings.value = load() }

    fun update(transform: (StreamAutoPlayLimitSettings) -> StreamAutoPlayLimitSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        ServerStorage.write(KEY, listOf(next.minQuality, next.maxQuality, next.maxSizeGb).joinToString("|") { it?.toString().orEmpty() })
    }

    fun qualityLabel(p: Int?): String = when (p) {
        null -> "Any"
        2160 -> "4K (2160p)"
        else -> "${p}p"
    }

    private val qualityPatterns = listOf(
        2160 to Regex("""(?i)\b(2160p?|4k|uhd)\b"""),
        1440 to Regex("""(?i)\b(1440p?|2k|qhd)\b"""),
        1080 to Regex("""(?i)\b(1080[pi]?|fhd|full ?hd)\b"""),
        720 to Regex("""(?i)\b(720p?|hd ?ready)\b"""),
        576 to Regex("""(?i)\b576p?\b"""),
        480 to Regex("""(?i)\b(480p?|sd)\b"""),
        360 to Regex("""(?i)\b360p?\b"""),
    )
    private val sizePattern = Regex("""(?i)(\d+(?:[.,]\d+)?)\s*(tb|gb|gib|mb|mib)\b""")

    /** The stream's resolution read from its name and description, when it says. */
    fun qualityOf(stream: StreamItem): Int? {
        val text = listOfNotNull(stream.name, stream.title, stream.description, stream.behaviorHints.filename).joinToString(" ")
        return qualityPatterns.firstOrNull { it.second.containsMatchIn(text) }?.first
    }

    /** The file size in bytes, from the addon's hint or the size written in its description. */
    fun sizeOf(stream: StreamItem): Long? {
        stream.behaviorHints.videoSize?.takeIf { it > 0 }?.let { return it }
        val text = listOfNotNull(stream.title, stream.description, stream.name).joinToString(" ")
        val m = sizePattern.find(text) ?: return null
        val n = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val unit = when (m.groupValues[2].lowercase()) {
            "tb" -> 1_000_000_000_000.0
            "gb", "gib" -> 1_000_000_000.0
            else -> 1_000_000.0
        }
        return (n * unit).toLong()
    }

    /** True when [stream] fits the limits. A stream that doesn't say its quality or size isn't ruled out by it. */
    fun allows(stream: StreamItem, limits: StreamAutoPlayLimitSettings = settings.value): Boolean {
        if (stream.serverTarget != null) return true
        val q = qualityOf(stream)
        if (q != null) {
            if (limits.minQuality != null && q < limits.minQuality) return false
            if (limits.maxQuality != null && q > limits.maxQuality) return false
        }
        val size = sizeOf(stream)
        if (size != null && limits.maxSizeGb != null && size > limits.maxSizeGb * 1_000_000_000L) return false
        return true
    }
}
