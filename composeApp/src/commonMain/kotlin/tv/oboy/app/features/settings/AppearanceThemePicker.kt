package tv.oboy.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.core.ui.AppTheme
import tv.oboy.app.core.ui.CustomThemeColors
import tv.oboy.app.core.ui.OboyTokens
import tv.oboy.app.core.ui.ThemeColors
import tv.oboy.app.core.ui.accentBrush
import tv.oboy.app.core.ui.labelRes
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.membership.MemberAccessRepository
import tv.oboy.app.features.membership.availableAppThemes
import tv.oboy.app.features.profiles.ProfileRepository
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.cd_selected
import oboy.composeapp.generated.resources.custom_theme_edit
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AppearanceThemePicker(
    isTablet: Boolean,
    selectedTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
) {
    val memberAccess by remember {
        MemberAccessRepository.ensureStarted()
        MemberAccessRepository.access
    }.collectAsStateWithLifecycle()
    val customColors by ThemeSettingsRepository.customThemeColors.collectAsStateWithLifecycle()
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val profileId = profileState.activeProfile?.profileIndex
    val gradientEnabled = memberAccess.tier != null
    var showEditor by rememberSaveable(profileId, gradientEnabled) { mutableStateOf(false) }
    // Liquid glass is a theme now (Settings > Appearance > Theme); the grid holds colours only.
    val themes = availableAppThemes(memberAccess.entitlements).filterNot { it == AppTheme.LIQUID_GLASS }
    val themeSpacing = if (isTablet) OboyTokens.Space.s16 else OboyTokens.Space.s12
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isTablet) OboyTokens.Space.s20 else OboyTokens.Space.s16,
                vertical = if (isTablet) OboyTokens.Space.s18 else OboyTokens.Space.s14,
            ),
    ) {
        val preferredColumns = if (isTablet) 4 else 3
        val minThemeCellWidth = if (isTablet) 92.dp else 78.dp
        val themeColumns = ((maxWidth + themeSpacing) / (minThemeCellWidth + themeSpacing))
            .toInt().coerceIn(1, preferredColumns)
        Column(verticalArrangement = Arrangement.spacedBy(themeSpacing)) {
            themes.chunked(themeColumns).forEach { rowThemes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(themeSpacing),
                ) {
                    rowThemes.forEach { theme ->
                        ThemeChip(
                            theme = theme,
                            customColors = customColors,
                            isSelected = theme == selectedTheme,
                            onClick = {
                                if (theme == AppTheme.CUSTOM) showEditor = true else onThemeSelected(theme)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(themeColumns - rowThemes.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (showEditor) {
        CustomThemeEditor(
            initialColors = customColors,
            allowGradient = gradientEnabled,
            onSave = ThemeSettingsRepository::setCustomTheme,
            onDismiss = { showEditor = false },
        )
    }
}

@Composable
private fun ThemeChip(
    theme: AppTheme,
    customColors: CustomThemeColors,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.oboy
    val palette = remember(theme, customColors) { ThemeColors.getColorPalette(theme, customColors) }
    Column(
        modifier = modifier
            .clip(tokens.shapes.compactCard)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = OboyTokens.Space.s4, vertical = OboyTokens.Space.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(OboyTokens.Space.s56).then(
                if (isSelected) Modifier.border(tokens.borders.medium, palette.focusRing, CircleShape)
                else Modifier,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(OboyTokens.Space.s40 + OboyTokens.Space.s4)
                    .clip(CircleShape)
                    .background(palette.accentBrush()),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected || theme == AppTheme.CUSTOM) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.Check else Icons.Default.Edit,
                        contentDescription = stringResource(
                            if (isSelected) Res.string.cd_selected else Res.string.custom_theme_edit,
                        ),
                        tint = palette.onSecondary,
                        modifier = Modifier.size(OboyTokens.Space.s22),
                    )
                }
            }
        }
        Spacer(Modifier.height(OboyTokens.Space.s6))
        Text(
            text = stringResource(theme.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) tokens.colors.textPrimary else tokens.colors.textSecondary,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Theme cards: Standard, Liquid glass, Pure glass. They change the whole look; colours only set the accent. */
@Composable
internal fun AppearanceThemeStylePicker(isTablet: Boolean) {
    val style by tv.oboy.app.core.ui.ThemeStyleSettings.style.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxWidth().padding(
            horizontal = if (isTablet) OboyTokens.Space.s20 else OboyTokens.Space.s16,
            vertical = if (isTablet) OboyTokens.Space.s18 else OboyTokens.Space.s14,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tv.oboy.app.core.ui.ThemeStyle.entries.forEach { option ->
                ThemeStyleCard(option, selected = option == style, modifier = Modifier.weight(1f)) {
                    tv.oboy.app.core.ui.ThemeStyleSettings.set(option)
                }
            }
        }
        androidx.compose.material3.Text(
            style.description + " Pick the colour below.",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ThemeStyleCard(
    option: tv.oboy.app.core.ui.ThemeStyle,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary
    Column(
        modifier
            .clip(shape)
            .border(2.dp, if (selected) accent else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // A small picture of the theme: its backdrop with a card and a tab bar on it.
        Box(
            Modifier.fillMaxWidth().height(72.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).then(
                when (option) {
                    tv.oboy.app.core.ui.ThemeStyle.STANDARD -> Modifier.background(androidx.compose.ui.graphics.Color(0xFF111111))
                    tv.oboy.app.core.ui.ThemeStyle.LIQUID_GLASS -> Modifier.previewGlass()
                    tv.oboy.app.core.ui.ThemeStyle.PURE_GLASS -> Modifier.previewPureGlass()
                },
            ),
        ) {
            val card = when (option) {
                tv.oboy.app.core.ui.ThemeStyle.STANDARD -> androidx.compose.ui.graphics.Color(0xFF242424)
                else -> androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f)
            }
            Box(
                Modifier.align(Alignment.TopStart).padding(8.dp).size(width = 44.dp, height = 30.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(card)
                    .then(if (option == tv.oboy.app.core.ui.ThemeStyle.PURE_GLASS) Modifier.border(0.75.dp, tv.oboy.app.core.ui.PureGlassRim, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)) else Modifier),
            )
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(width = 70.dp, height = 16.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(card)
                    .then(if (option == tv.oboy.app.core.ui.ThemeStyle.PURE_GLASS) Modifier.border(0.75.dp, tv.oboy.app.core.ui.PureGlassRim, androidx.compose.foundation.shape.RoundedCornerShape(50)) else Modifier),
            )
        }
        androidx.compose.material3.Text(
            option.label,
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
            maxLines = 1,
        )
    }
}

private fun Modifier.previewGlass(): Modifier = this.background(
    androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(androidx.compose.ui.graphics.Color(0xFF0E3550), androidx.compose.ui.graphics.Color(0xFF2B1B55), androidx.compose.ui.graphics.Color(0xFF0B3B33)),
    ),
)

private fun Modifier.previewPureGlass(): Modifier = this.background(
    androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(androidx.compose.ui.graphics.Color(0xFF3A4A66), androidx.compose.ui.graphics.Color(0xFF151A24), androidx.compose.ui.graphics.Color(0xFF4A3F38)),
    ),
)
