package tv.oboy.app.features.membership

import tv.oboy.app.core.ui.AppTheme
import tv.oboy.app.core.ui.CustomThemeColors

private val supporterThemes = linkedMapOf(
    AppTheme.GOLD to CosmeticEntitlement.GOLD_THEME,
    AppTheme.JADE to CosmeticEntitlement.JADE_THEME,
    AppTheme.ROSE_GOLD to CosmeticEntitlement.ROSE_GOLD_THEME,
    AppTheme.ARCTIC_BLUE to CosmeticEntitlement.ARCTIC_BLUE_THEME,
    AppTheme.GRAPHITE to CosmeticEntitlement.GRAPHITE_THEME,
)

private val standardThemes = listOf(AppTheme.WHITE) + AppTheme.entries.filterNot {
    it == AppTheme.WHITE || it == AppTheme.CUSTOM || it in supporterThemes
}

/** Every theme is free in Oboy TV: no supporter lock. */
fun availableAppThemes(entitlements: CosmeticEntitlements): List<AppTheme> =
    listOf(AppTheme.LIQUID_GLASS, AppTheme.AURORA, AppTheme.SUNSET) + supporterThemes.keys + AppTheme.CUSTOM +
        standardThemes.filterNot { it == AppTheme.LIQUID_GLASS || it == AppTheme.AURORA || it == AppTheme.SUNSET }

fun resolveAppTheme(
    selectedTheme: AppTheme?,
    entitlements: CosmeticEntitlements,
): AppTheme {
    if (selectedTheme == null) {
        return supporterThemes
            .filterValues(entitlements::includes)
            .keys
            .firstOrNull()
            ?: AppTheme.WHITE
    }
    return selectedTheme.takeIf { it in availableAppThemes(entitlements) } ?: AppTheme.WHITE
}

fun resolveCustomThemeColors(colors: CustomThemeColors, memberTier: MemberTier?): CustomThemeColors =
    if (memberTier == null) CustomThemeColors.solid(colors.second) else colors
