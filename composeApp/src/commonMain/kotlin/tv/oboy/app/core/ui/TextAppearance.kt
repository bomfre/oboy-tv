package tv.oboy.app.core.ui

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tv.oboy.app.features.servers.ServerStorage

enum class TextSizeChoice(val label: String, val scale: Float) {
    SMALL("Small", 0.9f), DEFAULT("Default", 1f), LARGE("Large", 1.12f), LARGER("Larger", 1.25f), LARGEST("Largest", 1.4f),
}

/** How bright text is: primary, secondary and muted text colours. */
enum class TextContrast(val label: String, val primary: Long, val secondary: Long, val muted: Long) {
    NORMAL("Normal", 0xFFF5F7F8, 0xFFB8BEC5, 0xFF969CA3),
    HIGH("High", 0xFFFFFFFF, 0xFFDDE1E6, 0xFFC2C8CE),
    MAX("Maximum", 0xFFFFFFFF, 0xFFF2F4F6, 0xFFE4E7EA),
}

/** A colour for main text; secondary text follows it, dimmer. */
enum class TextTint(val label: String, val color: Long?) {
    WHITE("White", null), WARM("Warm", 0xFFFFEFD2), YELLOW("Yellow", 0xFFFFE680),
    CYAN("Cyan", 0xFFCFF4FF), GREEN("Green", 0xFFD6FFDF), PINK("Pink", 0xFFFFD9EC),
}

enum class TextFont(val label: String) { APP("Oboy (default)"), SYSTEM("Phone font"), SERIF("Serif"), MONO("Monospace") }

@Serializable
data class TextAppearance(
    val size: TextSizeChoice = TextSizeChoice.DEFAULT,
    val contrast: TextContrast = TextContrast.HIGH,
    val tint: TextTint = TextTint.WHITE,
    val font: TextFont = TextFont.APP,
) {
    private fun mix(base: Long): Color {
        val c = Color(base)
        val t = tint.color?.let(::Color) ?: return c
        return Color(t.red * c.red, t.green * c.green, t.blue * c.blue, 1f)
    }
    val primary: Color get() = mix(contrast.primary)
    val secondary: Color get() = mix(contrast.secondary)
    val muted: Color get() = mix(contrast.muted)
}

/** Text size, brightness, colour and font for the whole app (Settings > Appearance > Text). */
object TextAppearanceRepository {
    private const val KEY = "appearance.text"
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(load())
    val state: StateFlow<TextAppearance> = _state.asStateFlow()

    private fun load(): TextAppearance =
        ServerStorage.read(KEY)?.let { runCatching { json.decodeFromString(TextAppearance.serializer(), it) }.getOrNull() }
            ?: TextAppearance()

    fun update(transform: (TextAppearance) -> TextAppearance) {
        val next = transform(_state.value)
        _state.value = next
        ServerStorage.write(KEY, json.encodeToString(TextAppearance.serializer(), next))
    }

    fun reload() { _state.value = load() }
}
