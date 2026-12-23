package tv.oboy.app.core.ui

import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.theme_amber
import oboy.composeapp.generated.resources.theme_crimson
import oboy.composeapp.generated.resources.theme_emerald
import oboy.composeapp.generated.resources.theme_ocean
import oboy.composeapp.generated.resources.theme_rose
import oboy.composeapp.generated.resources.theme_violet
import oboy.composeapp.generated.resources.theme_white
import oboy.composeapp.generated.resources.theme_liquid_glass
import oboy.composeapp.generated.resources.theme_aurora
import oboy.composeapp.generated.resources.theme_sunset
import oboy.composeapp.generated.resources.theme_gold
import oboy.composeapp.generated.resources.theme_jade
import oboy.composeapp.generated.resources.theme_rose_gold
import oboy.composeapp.generated.resources.theme_arctic_blue
import oboy.composeapp.generated.resources.theme_graphite
import oboy.composeapp.generated.resources.theme_custom
import org.jetbrains.compose.resources.StringResource

enum class AppTheme {
    LIQUID_GLASS,
    AURORA,
    SUNSET,
    GOLD,
    JADE,
    ROSE_GOLD,
    ARCTIC_BLUE,
    GRAPHITE,
    CUSTOM,
    CRIMSON,
    OCEAN,
    VIOLET,
    EMERALD,
    AMBER,
    ROSE,
    WHITE,
}

val AppTheme.labelRes: StringResource
    get() = when (this) {
        AppTheme.GOLD -> Res.string.theme_gold
        AppTheme.JADE -> Res.string.theme_jade
        AppTheme.ROSE_GOLD -> Res.string.theme_rose_gold
        AppTheme.ARCTIC_BLUE -> Res.string.theme_arctic_blue
        AppTheme.GRAPHITE -> Res.string.theme_graphite
        AppTheme.CUSTOM -> Res.string.theme_custom
        AppTheme.CRIMSON -> Res.string.theme_crimson
        AppTheme.OCEAN -> Res.string.theme_ocean
        AppTheme.VIOLET -> Res.string.theme_violet
        AppTheme.EMERALD -> Res.string.theme_emerald
        AppTheme.AMBER -> Res.string.theme_amber
        AppTheme.ROSE -> Res.string.theme_rose
        AppTheme.WHITE -> Res.string.theme_white
        AppTheme.LIQUID_GLASS -> Res.string.theme_liquid_glass
        AppTheme.AURORA -> Res.string.theme_aurora
        AppTheme.SUNSET -> Res.string.theme_sunset
    }
