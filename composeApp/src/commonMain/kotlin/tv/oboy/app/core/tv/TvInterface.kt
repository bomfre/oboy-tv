package tv.oboy.app.core.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.player.PlayerKeyBridge
import tv.oboy.app.features.servers.ServerStorage

/** What a slower TV box may want to turn off in the TV interface. */
data class TvInterfaceOptions(
    /** The picture of the highlighted title fills the screen behind Home. */
    val movingBackgrounds: Boolean = true,
    /** The highlighted channel plays in a small window in Live TV. */
    val livePreviews: Boolean = true,
)

object TvInterfaceSettings {
    private const val BACKGROUNDS = "ui.tv.backgrounds"
    private const val PREVIEWS = "ui.tv.previews"
    private val _options = MutableStateFlow(TvInterfaceOptions())
    val options: StateFlow<TvInterfaceOptions> = _options.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        fun on(key: String) = runCatching { ServerStorage.read(key) }.getOrNull() != "0"
        _options.value = TvInterfaceOptions(on(BACKGROUNDS), on(PREVIEWS))
    }

    fun update(transform: (TvInterfaceOptions) -> TvInterfaceOptions) {
        ensureLoaded()
        val next = transform(_options.value)
        _options.value = next
        ServerStorage.write(BACKGROUNDS, if (next.movingBackgrounds) "1" else "0")
        ServerStorage.write(PREVIEWS, if (next.livePreviews) "1" else "0")
    }
}

/** The TV interface needs a TV or a computer window; phones and tablets keep their own layouts. */
fun tvInterfaceAvailable(): Boolean = DeviceMode.isTv || PlayerKeyBridge.desktop

/** Whether the big-screen pages show: chosen in Appearance, and the window is wide enough for them. */
@Composable
fun usesTvInterface(): Boolean {
    NavLayoutSettings.ensureLoaded()
    val layout by NavLayoutSettings.layout.collectAsState()
    if (layout != AppLayout.TV || !tvInterfaceAvailable()) return false
    if (DeviceMode.isTv) return true
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { size.width.toDp() >= 840.dp && size.height.toDp() >= 460.dp }
}

@Composable
fun tvInterfaceOptions(): TvInterfaceOptions {
    TvInterfaceSettings.ensureLoaded()
    val options by TvInterfaceSettings.options.collectAsState()
    return options
}
