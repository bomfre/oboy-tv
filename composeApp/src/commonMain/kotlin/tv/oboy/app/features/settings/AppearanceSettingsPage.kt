package tv.oboy.app.features.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.AppTheme
import tv.oboy.app.core.ui.OboyBottomSheetActionRow
import tv.oboy.app.core.ui.OboyModalBottomSheet
import tv.oboy.app.core.ui.OboyStatusModal
import tv.oboy.app.core.ui.dismissOboyBottomSheet
import tv.oboy.app.core.ui.labelRes
import tv.oboy.app.isIos
import kotlinx.coroutines.launch
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.cd_selected
import oboy.composeapp.generated.resources.settings_appearance_amoled_black
import oboy.composeapp.generated.resources.settings_appearance_amoled_description
import oboy.composeapp.generated.resources.settings_appearance_app_icon
import oboy.composeapp.generated.resources.settings_appearance_app_language
import oboy.composeapp.generated.resources.settings_appearance_app_language_restart_message
import oboy.composeapp.generated.resources.settings_appearance_app_language_restart_title
import oboy.composeapp.generated.resources.settings_appearance_app_language_sheet_title
import oboy.composeapp.generated.resources.settings_appearance_section_display
import oboy.composeapp.generated.resources.settings_appearance_section_theme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.appearanceSettingsContent(
    isTablet: Boolean,
    selectedTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    amoledEnabled: Boolean,
    onAmoledToggle: (Boolean) -> Unit,
    appIconState: AppIconSettingsState,
    onAppIconSelected: (AppIconOption) -> Unit,
    onAppIconFailureDismissed: () -> Unit,
    selectedAppLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit,
) {
    item {
        SettingsSection(
            title = stringResource(Res.string.settings_appearance_section_theme),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                AppearanceThemeStylePicker(isTablet = isTablet)
            }
        }
    }
    item(key = "appearance_colours") {
        SettingsSection(
            title = "Colour",
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                AppearanceThemePicker(
                    isTablet = isTablet,
                    selectedTheme = selectedTheme,
                    onThemeSelected = onThemeSelected,
                )
            }
        }
    }
    item(key = "text_appearance") { TextAppearanceSection(isTablet) }
    run {
        item(key = "nav_layout") {
            tv.oboy.app.core.tv.NavLayoutSettings.ensureLoaded()
            val layout by tv.oboy.app.core.tv.NavLayoutSettings.layout.collectAsState()
            SettingsSection(title = "Layout", isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) {
                    SettingsChipRow(
                        title = "App layout",
                        description = when (layout) {
                            tv.oboy.app.core.tv.AppLayout.MODERN -> when {
                                tv.oboy.app.core.tv.DeviceMode.isTv -> "Modern layout: the menu down the left that opens as you move onto it."
                                isTablet -> "Modern layout: the floating menu bar at the top."
                                else -> "Modern layout: the floating tab bar and the big banner on Home."
                            }
                            tv.oboy.app.core.tv.AppLayout.CLASSIC -> if (isTablet || tv.oboy.app.core.tv.DeviceMode.isTv) {
                                "Classic layout: a fixed row of icons down the left, a clock and a Live now row of your channels on Home."
                            } else {
                                "Classic layout: tabs with names at the bottom, and Home with your channels live now, sports and your rows."
                            }
                            tv.oboy.app.core.tv.AppLayout.SIDE_MENU -> "Side menu: the modern layout with the menu down the left side. It opens when you point at it."
                            tv.oboy.app.core.tv.AppLayout.TV -> if (tv.oboy.app.core.tv.DeviceMode.isTv) {
                                "TV interface: big pages for Home, Live TV, Sports and Music, made for a remote or a game controller."
                            } else {
                                "TV interface: big pages for Home, Live TV, Sports and Music. Use the arrow keys, a game controller or the mouse."
                            }
                        },
                        isTablet = isTablet,
                    ) {
                        listOfNotNull(
                            tv.oboy.app.core.tv.AppLayout.MODERN to "Modern layout",
                            tv.oboy.app.core.tv.AppLayout.CLASSIC to "Classic layout",
                            (tv.oboy.app.core.tv.AppLayout.SIDE_MENU to "Side menu").takeIf { isTablet && !tv.oboy.app.core.tv.DeviceMode.isTv },
                            (tv.oboy.app.core.tv.AppLayout.TV to "TV interface").takeIf { tv.oboy.app.core.tv.tvInterfaceAvailable() },
                        ).forEach { (value, label) ->
                            tv.oboy.app.core.ui.controls.FilterChip(
                                selected = layout == value,
                                onClick = { tv.oboy.app.core.tv.NavLayoutSettings.set(value) },
                                label = { androidx.compose.material3.Text(label) },
                            )
                        }
                    }
                    if (layout == tv.oboy.app.core.tv.AppLayout.TV && tv.oboy.app.core.tv.tvInterfaceAvailable()) {
                        val options = tv.oboy.app.core.tv.tvInterfaceOptions()
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsSwitchRow(
                            title = "Moving backgrounds",
                            description = "Home shows a big picture of the highlighted title. Turn this off if a slower TV box stutters.",
                            checked = options.movingBackgrounds,
                            isTablet = isTablet,
                            onCheckedChange = { on -> tv.oboy.app.core.tv.TvInterfaceSettings.update { it.copy(movingBackgrounds = on) } },
                        )
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsSwitchRow(
                            title = "Live previews",
                            description = "Live TV plays the highlighted channel in a small window without sound. Turn this off on a slower TV box, " +
                                "or if your playlist allows only one connection.",
                            checked = options.livePreviews,
                            isTablet = isTablet,
                            onCheckedChange = { on -> tv.oboy.app.core.tv.TvInterfaceSettings.update { it.copy(livePreviews = on) } },
                        )
                    }
                }
            }
        }
    }
    item {
        var showLanguageSheet by remember { mutableStateOf(false) }
        var showLanguageRestartDialog by remember { mutableStateOf(false) }
        val layoutDirection = LocalLayoutDirection.current
        var showAppIconPicker by remember { mutableStateOf(false) }
        SettingsSection(
            title = stringResource(Res.string.settings_appearance_section_display),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_appearance_amoled_black),
                    description = stringResource(Res.string.settings_appearance_amoled_description),
                    checked = amoledEnabled,
                    isTablet = isTablet,
                    onCheckedChange = onAmoledToggle,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.settings_appearance_app_icon),
                    description = stringResource(appIconState.selected.labelResource),
                    enabled = appIconState.pending == null,
                    isTablet = isTablet,
                    trailingContent = {
                        AppIconThumbnail(
                            icon = appIconState.selected,
                            modifier = Modifier.size(if (isTablet) 44.dp else 40.dp),
                            cornerRadius = if (isTablet) 11.dp else 10.dp,
                        )
                    },
                    onClick = {
                        onAppIconFailureDismissed()
                        showAppIconPicker = true
                    },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.settings_appearance_app_language),
                    description = stringResource(selectedAppLanguage.labelRes),
                    isTablet = isTablet,
                    onClick = { showLanguageSheet = true },
                )
            }
        }

        if (showLanguageSheet) {
            AppearanceLanguageBottomSheet(
                selectedLanguage = selectedAppLanguage,
                onLanguageSelected = {
                    onAppLanguageSelected(it)
                    showLanguageSheet = false
                    val newLayoutDirection = if (it.isRightToLeft()) LayoutDirection.Rtl else LayoutDirection.Ltr
                    if (isIos && newLayoutDirection != layoutDirection) showLanguageRestartDialog = true
                },
                onDismiss = { showLanguageSheet = false },
            )
        }

        OboyStatusModal(
            title = stringResource(Res.string.settings_appearance_app_language_restart_title),
            message = stringResource(Res.string.settings_appearance_app_language_restart_message),
            isVisible = showLanguageRestartDialog,
            onConfirm = { showLanguageRestartDialog = false },
        )

        if (showAppIconPicker) {
            AppIconPicker(
                isTablet = isTablet,
                state = appIconState,
                onSelected = onAppIconSelected,
                onDismiss = {
                    onAppIconFailureDismissed()
                    showAppIconPicker = false
                },
            )
        }
    }
}

private data class AppLanguageSheetOption(
    val language: AppLanguage,
    val labelRes: StringResource,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceLanguageBottomSheet(
    selectedLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val options = remember {
        AppLanguage.entries.map { language ->
            AppLanguageSheetOption(
                language = language,
                labelRes = language.labelRes,
            )
        }
    }

    OboyModalBottomSheet(
        onDismissRequest = {
            coroutineScope.launch {
                dismissOboyBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
            }
        },
        sheetState = sheetState,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        ) {
            item {
                Text(
                    text = stringResource(Res.string.settings_appearance_app_language_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }

            items(options) { option ->
                OboyBottomSheetActionRow(
                    title = stringResource(option.labelRes),
                    selected = option.language == selectedLanguage,
                    onClick = {
                        onLanguageSelected(option.language)
                        coroutineScope.launch {
                            dismissOboyBottomSheet(sheetState = sheetState, onDismiss = onDismiss)
                        }
                    },
                    trailingContent = {
                        if (option.language == selectedLanguage) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(Res.string.cd_selected),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
            }
        }
    }
}
