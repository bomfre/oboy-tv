package tv.oboy.app.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.jetbrains_sans_bold
import oboy.composeapp.generated.resources.inter_bold
import oboy.composeapp.generated.resources.inter_regular
import oboy.composeapp.generated.resources.inter_semibold
import oboy.composeapp.generated.resources.jetbrains_sans_regular
import oboy.composeapp.generated.resources.jetbrains_sans_semibold
import org.jetbrains.compose.resources.Font

val LocalAppTheme = staticCompositionLocalOf { AppTheme.WHITE }
val LocalThemePalette = staticCompositionLocalOf { ThemeColors.White }

val MaterialTheme.themePalette: ThemeColorPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalThemePalette.current

val MaterialTheme.appTheme: AppTheme
    @Composable
    @ReadOnlyComposable
    get() = LocalAppTheme.current

private fun contentColorFor(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF111111) else Color(0xFFF5F7F8)

private fun buildColorScheme(palette: ThemeColorPalette, amoled: Boolean = false) = darkColorScheme(
    primary = palette.secondary,
    onPrimary = palette.onSecondary,
    primaryContainer = palette.focusBackground,
    onPrimaryContainer = contentColorFor(palette.focusBackground),
    secondary = palette.secondaryVariant,
    onSecondary = palette.onSecondaryVariant,
    background = if (amoled) Color.Black else palette.background,
    onBackground = Color(0xFFF5F7F8),
    surface = palette.backgroundElevated,
    onSurface = Color(0xFFF5F7F8),
    surfaceVariant = palette.backgroundCard,
    onSurfaceVariant = Color(0xFF969CA3),
    outline = Color(0xFF252A2A),
    error = Color(0xFFE36A8A),
    onError = Color(0xFFFCE5EC),
)

private val JetBrainsSans: FontFamily
    @Composable
    get() = when (TextAppearanceRepository.state.value.font) {
        TextFont.APP -> if (ThemeStyleSettings.style.value == ThemeStyle.PURE_GLASS) FontFamily(
            Font(Res.font.inter_bold, FontWeight.Bold, FontStyle.Normal),
            Font(Res.font.inter_semibold, FontWeight.SemiBold, FontStyle.Normal),
            Font(Res.font.inter_regular, FontWeight.Normal, FontStyle.Normal),
        ) else FontFamily(
            Font(Res.font.jetbrains_sans_bold, FontWeight.Bold, FontStyle.Normal),
            Font(Res.font.jetbrains_sans_semibold, FontWeight.SemiBold, FontStyle.Normal),
            Font(Res.font.jetbrains_sans_regular, FontWeight.Normal, FontStyle.Normal),
        )
        TextFont.SYSTEM -> FontFamily.SansSerif
        TextFont.SERIF -> FontFamily.Serif
        TextFont.MONO -> FontFamily.Monospace
    }

private val OboyTypography: Typography
    @Composable
    get() = Typography(
        displayLarge = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.pageDisplay,
            lineHeight = OboyTokens.LineHeight.pageDisplay,
            fontWeight = FontWeight.Bold,
            letterSpacing = OboyTokens.LetterSpacing.pageDisplay,
        ),
        headlineLarge = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.headline,
            lineHeight = OboyTokens.LineHeight.headline,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = OboyTokens.LetterSpacing.headline,
        ),
        titleLarge = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.titleSm,
            lineHeight = OboyTokens.LineHeight.materialTitleLarge,
            fontWeight = FontWeight.SemiBold,
        ),
        titleMedium = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.bodyLg,
            lineHeight = OboyTokens.LineHeight.bodyMd,
            fontWeight = FontWeight.SemiBold,
        ),
        bodyLarge = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.bodyApp,
            lineHeight = OboyTokens.LineHeight.bodyApp,
            fontWeight = FontWeight.Normal,
        ),
        bodyMedium = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.bodyMd,
            lineHeight = OboyTokens.LineHeight.bodyMd,
            fontWeight = FontWeight.Normal,
        ),
        labelLarge = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.bodyMd,
            lineHeight = OboyTokens.LineHeight.bodySm,
            fontWeight = FontWeight.SemiBold,
        ),
        labelMedium = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.labelSm,
            lineHeight = OboyTokens.LineHeight.labelXs,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = OboyTokens.LetterSpacing.label,
        ),
    )

private val OboyTypeTokens: OboyTypeScale
    @Composable
    get() = OboyTypeScale(
        labelXs = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.labelXs,
            lineHeight = OboyTokens.LineHeight.labelXs,
            fontWeight = FontWeight.SemiBold,
        ),
        labelSm = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.labelSm,
            lineHeight = OboyTokens.LineHeight.labelSm,
            fontWeight = FontWeight.SemiBold,
        ),
        bodySm = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.bodySm,
            lineHeight = OboyTokens.LineHeight.bodySm,
            fontWeight = FontWeight.Normal,
        ),
        bodyMd = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.bodyMd,
            lineHeight = OboyTokens.LineHeight.bodyMd,
            fontWeight = FontWeight.Normal,
        ),
        bodyLg = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.bodyLg,
            lineHeight = OboyTokens.LineHeight.bodyLg,
            fontWeight = FontWeight.Normal,
        ),
        titleSm = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.titleSm,
            lineHeight = OboyTokens.LineHeight.titleSm,
            fontWeight = FontWeight.SemiBold,
        ),
        titleMd = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.titleMd,
            lineHeight = OboyTokens.LineHeight.titleMd,
            fontWeight = FontWeight.SemiBold,
        ),
        titleLg = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.titleLg,
            lineHeight = OboyTokens.LineHeight.titleLg,
            fontWeight = FontWeight.SemiBold,
        ),
        displaySm = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.displaySm,
            lineHeight = OboyTokens.LineHeight.displaySm,
            fontWeight = FontWeight.Bold,
        ),
        displayMd = TextStyle(
            fontFamily = JetBrainsSans,
            fontSize = OboyTokens.Type.displayMd,
            lineHeight = OboyTokens.LineHeight.displayMd,
            fontWeight = FontWeight.Bold,
        ),
    )

private val OboyRippleConfiguration = RippleConfiguration(
    color = Color.Black,
)

@Composable
fun OboyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    appTheme: AppTheme = AppTheme.WHITE,
    amoled: Boolean = false,
    customThemeColors: CustomThemeColors = CustomThemeColors.Default,
    content: @Composable () -> Unit,
) {
    ThemeStyleSettings.ensureLoaded(appTheme)
    val chosenStyle by ThemeStyleSettings.style.collectAsState()
    val style = if (chosenStyle == ThemeStyle.STANDARD && appTheme == AppTheme.LIQUID_GLASS) ThemeStyle.LIQUID_GLASS else chosenStyle
    val palette = remember(appTheme, customThemeColors, style) {
        val colour = ThemeColors.getColorPalette(appTheme, customThemeColors)
        val keepOwn = appTheme == AppTheme.WHITE || appTheme == AppTheme.LIQUID_GLASS
        when (style) {
            ThemeStyle.STANDARD -> colour
            ThemeStyle.LIQUID_GLASS -> ThemeColors.LiquidGlass.withAccentOf(colour, keepOwn)
            ThemeStyle.PURE_GLASS -> PureGlassPalette.withAccentOf(colour, keepOwn)
        }
    }
    val text by TextAppearanceRepository.state.collectAsState()
    val colorScheme = buildColorScheme(palette, amoled = amoled).copy(
        onBackground = text.primary,
        onSurface = text.primary,
        onSurfaceVariant = text.muted,
    )
    val baseTokens = defaultOboyThemeTokens(palette, amoled = amoled, colorScheme = colorScheme)
    val tokens = baseTokens.copy(
        colors = baseTokens.colors.copy(textPrimary = text.primary, textSecondary = text.secondary, textMuted = text.muted),
    )

    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = density.density,
            fontScale = text.size.scale,
        ),
        LocalOboyThemeTokens provides tokens,
        LocalOboyTypeScale provides OboyTypeTokens,
        LocalRippleConfiguration provides OboyRippleConfiguration,
        LocalAppTheme provides appTheme,
        LocalThemeStyle provides style,
        LocalThemePalette provides palette,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OboyTypography,
        ) {
            // Text drawn outside a Surface would otherwise default to black on the dark background.
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colorScheme.onBackground) {
                // One container for every theme, so switching themes keeps the screen you are on.
                androidx.compose.foundation.layout.Box(
                    when (style) {
                        ThemeStyle.LIQUID_GLASS -> androidx.compose.ui.Modifier.fillMaxSizeGlass()
                        ThemeStyle.PURE_GLASS -> androidx.compose.ui.Modifier.fillMaxSizePureGlass()
                        ThemeStyle.STANDARD -> androidx.compose.ui.Modifier.fillMaxSize()
                    },
                ) {
                    SkeletonAnimationProvider(content = content)
                }
            }
        }
    }
}


/** The Liquid glass backdrop: soft cyan, violet and teal light behind see-through cards. */
internal fun androidx.compose.ui.Modifier.fillMaxSizeGlass(): androidx.compose.ui.Modifier =
    this.fillMaxSize().drawBehind {
        drawRect(Color(0xFF060914))
        val w = size.width
        val h = size.height
        fun glow(x: Float, y: Float, r: Float, c: Color) = drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(c, c.copy(alpha = c.alpha * 0.45f), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(x, y), radius = r,
            ),
            radius = r, center = androidx.compose.ui.geometry.Offset(x, y),
        )
        glow(w * 0.15f, h * 0.12f, w * 0.9f, Color(0x5530C8FF))
        glow(w * 0.95f, h * 0.38f, w * 0.85f, Color(0x558C5CFF))
        glow(w * 0.2f, h * 0.78f, w * 0.9f, Color(0x4020E0B0))
        glow(w * 0.85f, h * 0.95f, w * 0.7f, Color(0x40FF5CA8))
    }


/**
 * A full-screen layer drawn over other screens. Liquid glass has a see-through background, so an
 * overlay needs its own backdrop or the screen beneath shows through.
 */
@Composable
fun OboyScreenSurface(content: @Composable () -> Unit) {
    val style = LocalThemeStyle.current
    val bg = MaterialTheme.colorScheme.background
    androidx.compose.foundation.layout.Box(
        if (style == ThemeStyle.PURE_GLASS) androidx.compose.ui.Modifier.fillMaxSizePureGlass()
        else if (style == ThemeStyle.LIQUID_GLASS || bg.alpha < 1f) androidx.compose.ui.Modifier.fillMaxSizeGlass()
        else androidx.compose.ui.Modifier.fillMaxSize().drawBehind { drawRect(bg) },
    ) {
        androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize(), color = Color.Transparent) { content() }
    }
}

/** A solid colour for sheets and dialogs, even on the see-through glass theme. */
@Composable
fun oboySheetColor(): Color {
    val c = MaterialTheme.colorScheme.surface
    return if (c.alpha < 0.9f) Color(0xF2141A2A) else c
}
