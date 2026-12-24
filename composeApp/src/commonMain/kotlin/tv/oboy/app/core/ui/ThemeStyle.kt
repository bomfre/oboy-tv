package tv.oboy.app.core.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.servers.ServerStorage

/**
 * The app's look, chosen under Settings > Appearance > Theme. A theme changes the whole interface
 * (backdrop, surfaces, cards, tab bar, font); the colour, picked separately, only sets the accent.
 */
enum class ThemeStyle(val label: String, val description: String) {
    STANDARD("Standard", "Solid dark screens in your colour."),
    LIQUID_GLASS("Liquid glass", "See-through cards over soft coloured light."),
    PURE_GLASS(
        "Pure glass",
        "Clear frosted glass everywhere, a floating glass tab bar with a magnifying lens and a rounder font.",
    ),
}

val LocalThemeStyle = staticCompositionLocalOf { ThemeStyle.STANDARD }

object ThemeStyleSettings {
    private const val KEY = "ui.theme.style"
    private val _style = MutableStateFlow(ThemeStyle.STANDARD)
    val style: StateFlow<ThemeStyle> = _style.asStateFlow()
    private var loaded = false

    /** [legacyTheme] is the saved colour: before themes and colours were split, Liquid glass was a colour. */
    fun ensureLoaded(legacyTheme: AppTheme? = null) {
        if (loaded) return
        loaded = true
        val saved = runCatching { ServerStorage.read(KEY) }.getOrNull()
        _style.value = ThemeStyle.entries.firstOrNull { it.name == saved }
            ?: if (legacyTheme == AppTheme.LIQUID_GLASS) ThemeStyle.LIQUID_GLASS else ThemeStyle.STANDARD
    }

    fun set(style: ThemeStyle) {
        _style.value = style
        ServerStorage.write(KEY, style.name)
    }
}

/** Colours a glass theme uses: its own surfaces with the chosen colour's accent. */
internal fun ThemeColorPalette.withAccentOf(colour: ThemeColorPalette, keepOwn: Boolean): ThemeColorPalette =
    if (keepOwn) this else copy(
        secondary = colour.secondary,
        secondaryVariant = colour.secondaryVariant,
        accentGradient = colour.accentGradient,
        nativeAccentHex = colour.nativeAccentHex,
        onSecondary = colour.onSecondary,
        onSecondaryVariant = colour.onSecondaryVariant,
        focusRing = colour.focusRing,
    )

internal val PureGlassPalette = ThemeColorPalette(
    secondary = Color(0xFFFFFFFF),
    secondaryVariant = Color(0xFFD9E4FF),
    accentGradient = listOf(Color(0xFFFFFFFF), Color(0xFFD9E4FF)),
    nativeAccentHex = "#FFFFFF",
    onSecondary = Color(0xFF0B0D12),
    onSecondaryVariant = Color(0xFF0B0D12),
    focusRing = Color(0xFFFFFFFF),
    focusBackground = Color(0x40FFFFFF),
    background = Color.Transparent,
    backgroundElevated = Color(0x8C232934),
    backgroundCard = Color(0x2EFFFFFF),
)

/** Pure glass backdrop: deep neutral with gentle daylight, so frosted glass reads as clear, not tinted. */
internal fun Modifier.fillMaxSizePureGlass(): Modifier =
    this.fillMaxSize().drawBehind {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1B2230), Color(0xFF0C0F15), Color(0xFF111820))))
        val w = size.width
        val h = size.height
        fun light(x: Float, y: Float, r: Float, c: Color) = drawCircle(
            brush = Brush.radialGradient(listOf(c, Color.Transparent), center = Offset(x, y), radius = r),
            radius = r, center = Offset(x, y),
        )
        light(w * 0.1f, h * 0.05f, w * 1.1f, Color(0x40C9DCFF))
        light(w * 0.95f, h * 0.45f, w * 0.8f, Color(0x26FFE2C4))
        light(w * 0.3f, h * 0.95f, w * 0.9f, Color(0x2299F0FF))
    }

/** A thin bright rim on glass cards, like light catching the edge of a pane. */
val PureGlassRim: Brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.06f)))
