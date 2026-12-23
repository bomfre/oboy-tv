package tv.oboy.app.features.settings

import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.runtime.collectAsState
import tv.oboy.app.core.ui.Slider
import tv.oboy.app.core.build.AppFeaturePolicy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.items
import tv.oboy.app.core.ui.DialogButton
import tv.oboy.app.core.ui.DialogButtons
import tv.oboy.app.core.ui.DialogOption
import tv.oboy.app.core.ui.DialogSurface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.addons.enabledAddons
import tv.oboy.app.features.usenet.BUILT_IN_USENET_GROUP_NAME
import tv.oboy.app.features.usenet.UsenetRepository
import tv.oboy.app.isIos
import tv.oboy.app.features.player.PlayerSettingsRepository
import tv.oboy.app.features.player.SOURCE_FALLBACK_MAX_SOURCES_RANGE
import tv.oboy.app.features.player.SOURCE_STARTUP_TIMEOUT_SECONDS_RANGE
import tv.oboy.app.features.player.SOURCE_STARTUP_TIMEOUT_SECONDS_STEP
import tv.oboy.app.features.player.STREAM_AUTO_PLAY_TIMEOUT_VALUES
import tv.oboy.app.features.plugins.PluginsUiState
import tv.oboy.app.features.plugins.PluginRepository
import tv.oboy.app.features.streams.StreamAutoPlayMode
import tv.oboy.app.features.streams.StreamAutoPlaySource
import oboy.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.features.player.PlayerSettingsUiState

@Composable
internal fun PlaybackStreamSettings(
    isTablet: Boolean,
    settings: PlayerSettingsUiState,
) {
    var showReuseCacheDurationDialog by remember { mutableStateOf(false) }
    var showAutoPlayModeDialog by remember { mutableStateOf(false) }
    var showAutoPlaySourceDialog by remember { mutableStateOf(false) }
    var showAutoPlayAddonSelectionDialog by remember { mutableStateOf(false) }
    var showAutoPlayPluginSelectionDialog by remember { mutableStateOf(false) }
    var showAutoPlayRegexDialog by remember { mutableStateOf(false) }
    var limitDialog by remember { mutableStateOf<String?>(null) }
    val limits by tv.oboy.app.features.streams.StreamAutoPlayLimits.settings.collectAsState()
    val pluginsEnabled = AppFeaturePolicy.pluginsEnabled
    val addonUiState by AddonRepository.uiState.collectAsStateWithLifecycle()
    val pluginUiState = if (pluginsEnabled) {
        val state by PluginRepository.uiState.collectAsStateWithLifecycle()
        state
    } else {
        PluginsUiState(pluginsEnabled = false)
    }
    val hapticFeedback = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 18.dp else 12.dp)) {
        SettingsSection(
            title = stringResource(Res.string.settings_playback_section_stream_selection),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_reuse_last_link),
                    description = stringResource(Res.string.settings_playback_reuse_last_link_description),
                    checked = settings.streamReuseLastLinkEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setStreamReuseLastLinkEnabled,
                )
                if (settings.streamReuseLastLinkEnabled) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_last_link_cache_duration),
                        description = formatReuseCacheDuration(settings.streamReuseLastLinkCacheHours),
                        isTablet = isTablet,
                        onClick = { showReuseCacheDurationDialog = true },
                    )
                }
            }
        }

        SettingsSection(
            title = stringResource(Res.string.settings_playback_section_stream_auto_play),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.settings_playback_stream_selection_mode),
                    description = stringResource(settings.streamAutoPlayMode.labelRes),
                    isTablet = isTablet,
                    onClick = { showAutoPlayModeDialog = true },
                )
                if (settings.streamAutoPlayMode == StreamAutoPlayMode.REGEX_MATCH) {
                    SettingsGroupDivider(isTablet = isTablet)
                    val notSetLabel = stringResource(Res.string.settings_playback_not_set)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_regex_pattern),
                        description = settings.streamAutoPlayRegex.ifBlank { notSetLabel },
                        isTablet = isTablet,
                        onClick = { showAutoPlayRegexDialog = true },
                    )
                }
                if (settings.streamAutoPlayMode != StreamAutoPlayMode.MANUAL) {
                    val L = tv.oboy.app.features.streams.StreamAutoPlayLimits
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = "Auto-play min quality",
                        description = L.qualityLabel(limits.minQuality),
                        icon = androidx.compose.material.icons.Icons.Rounded.HighQuality,
                        isTablet = isTablet,
                        onClick = { limitDialog = "min" },
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = "Auto-play max quality",
                        description = limits.maxQuality?.let(L::qualityLabel) ?: "Unlimited",
                        icon = androidx.compose.material.icons.Icons.Rounded.HighQuality,
                        isTablet = isTablet,
                        onClick = { limitDialog = "max" },
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = "Auto-play max file size",
                        description = limits.maxSizeGb?.let { "$it GB" } ?: "Unlimited",
                        icon = androidx.compose.material.icons.Icons.Rounded.Storage,
                        isTablet = isTablet,
                        onClick = { limitDialog = "size" },
                    )
                }
                if (settings.streamAutoPlayMode != StreamAutoPlayMode.MANUAL) {
                    // Excludes the engine switch on error (Android only): both react to the same failure.
                    // Only the switch that is off is locked, so both stay reachable if both ended up on.
                    val blockedByEngineSwitch = !isIos && settings.autoSwitchPlaybackEngineOnError &&
                        !settings.streamAutoPlayFallbackOnFailure
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_playback_fallback_next_source),
                        description = stringResource(
                            if (blockedByEngineSwitch) {
                                Res.string.settings_playback_fallback_next_source_blocked_by_engine_switch
                            } else {
                                Res.string.settings_playback_fallback_next_source_description
                            },
                        ),
                        checked = settings.streamAutoPlayFallbackOnFailure,
                        enabled = !settings.externalPlayerEnabled && !blockedByEngineSwitch,
                        isTablet = isTablet,
                        onCheckedChange = PlayerSettingsRepository::setStreamAutoPlayFallbackOnFailure,
                    )
                    if (settings.streamAutoPlayFallbackOnFailure && !blockedByEngineSwitch) {
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsSliderRow(
                            title = stringResource(Res.string.settings_playback_fallback_max_sources),
                            value = settings.streamAutoPlayFallbackMaxSources,
                            valueText = { count -> count.toString() },
                            valueRange = SOURCE_FALLBACK_MAX_SOURCES_RANGE,
                            step = 1,
                            isTablet = isTablet,
                            enabled = !settings.externalPlayerEnabled,
                            onValueChange = PlayerSettingsRepository::setStreamAutoPlayFallbackMaxSources,
                        )
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsSliderRow(
                            title = stringResource(Res.string.settings_playback_fallback_startup_timeout),
                            value = settings.streamAutoPlayFallbackStartupTimeoutSeconds,
                            valueText = { seconds -> stringResource(Res.string.settings_playback_timeout_seconds, seconds) },
                            valueRange = SOURCE_STARTUP_TIMEOUT_SECONDS_RANGE,
                            step = SOURCE_STARTUP_TIMEOUT_SECONDS_STEP,
                            isTablet = isTablet,
                            enabled = !settings.externalPlayerEnabled,
                            onValueChange = PlayerSettingsRepository::setStreamAutoPlayFallbackStartupTimeoutSeconds,
                        )
                    }
                }
                SettingsGroupDivider(isTablet = isTablet)
                val timeoutSec = settings.streamAutoPlayTimeoutSeconds
                val timeoutLabel = when (timeoutSec) {
                    0 -> stringResource(Res.string.settings_playback_timeout_instant)
                    Int.MAX_VALUE -> stringResource(Res.string.settings_playback_timeout_unlimited)
                    else -> stringResource(Res.string.settings_playback_timeout_seconds, timeoutSec)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isTablet) 18.dp else 16.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = stringResource(Res.string.settings_playback_stream_timeout),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(Res.string.settings_playback_stream_timeout_description),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ValueBox(text = timeoutLabel, modifier = Modifier.wrapContentWidth())
                    }
                    val timeoutIndex = STREAM_AUTO_PLAY_TIMEOUT_VALUES.indexOf(timeoutSec)
                        .coerceAtLeast(0)
                    val maxIndex = (STREAM_AUTO_PLAY_TIMEOUT_VALUES.size - 1).toFloat()
                    var sliderValue by remember(timeoutIndex) { mutableFloatStateOf(timeoutIndex.toFloat()) }
                    var lastHapticStep by remember(timeoutIndex) { mutableStateOf(timeoutIndex.toFloat()) }
                    Slider(
                        value = sliderValue,
                        onValueChange = {
                            val snapped = snapToStep(it, 1f)
                            sliderValue = snapped

                            if (snapped != lastHapticStep) {
                                lastHapticStep = snapped
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onValueChangeFinished = {
                            val index = sliderValue.toInt().coerceIn(0, STREAM_AUTO_PLAY_TIMEOUT_VALUES.size - 1)
                            PlayerSettingsRepository.setStreamAutoPlayTimeoutSeconds(STREAM_AUTO_PLAY_TIMEOUT_VALUES[index])
                        },
                        valueRange = 0f..maxIndex,
                        steps = calculateSteps(0f, maxIndex, 1f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.settings_playback_source_scope),
                    description = stringResource(settings.streamAutoPlaySource.labelRes(pluginsEnabled)),
                    isTablet = isTablet,
                    onClick = { showAutoPlaySourceDialog = true },
                )
                if (settings.streamAutoPlaySource != StreamAutoPlaySource.ENABLED_PLUGINS_ONLY) {
                    SettingsGroupDivider(isTablet = isTablet)
                    val addonSubtitle = if (settings.streamAutoPlaySelectedAddons.isEmpty()) {
                        stringResource(Res.string.settings_playback_all_addons)
                    } else {
                        stringResource(
                            Res.string.settings_playback_selected_count,
                            settings.streamAutoPlaySelectedAddons.size,
                        )
                    }
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_allowed_addons),
                        description = addonSubtitle,
                        isTablet = isTablet,
                        onClick = { showAutoPlayAddonSelectionDialog = true },
                    )
                }
                if (pluginsEnabled && settings.streamAutoPlaySource != StreamAutoPlaySource.INSTALLED_ADDONS_ONLY) {
                    SettingsGroupDivider(isTablet = isTablet)
                    val pluginSubtitle = if (settings.streamAutoPlaySelectedPlugins.isEmpty()) {
                        stringResource(Res.string.settings_playback_all_plugins)
                    } else {
                        stringResource(
                            Res.string.settings_playback_selected_count,
                            settings.streamAutoPlaySelectedPlugins.size,
                        )
                    }
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_allowed_plugins),
                        description = pluginSubtitle,
                        isTablet = isTablet,
                        onClick = { showAutoPlayPluginSelectionDialog = true },
                    )
                }
            }
        }
    }

    limitDialog?.let { which ->
        val L = tv.oboy.app.features.streams.StreamAutoPlayLimits
        val options: List<Pair<String, Int?>> = when (which) {
            "min" -> listOf("Any" to null) + L.qualityOptions.map { L.qualityLabel(it) to it }
            "max" -> L.qualityOptions.map { L.qualityLabel(it) to it } + ("Unlimited" to null)
            else -> L.sizeOptions.map { "$it GB" to it } + ("Unlimited" to null)
        }
        val current = when (which) { "min" -> limits.minQuality; "max" -> limits.maxQuality; else -> limits.maxSizeGb }
        DialogSurface(
            onDismissRequest = { limitDialog = null },
            title = when (which) { "min" -> "Auto-play min quality"; "max" -> "Auto-play max quality"; else -> "Auto-play max file size" },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Streams that say their quality or size are skipped when they fall outside this. The list still shows everything.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                options.forEach { (label, value) ->
                    DialogOption(text = label, selected = value == current, onClick = {
                        L.update {
                            when (which) {
                                "min" -> it.copy(minQuality = value)
                                "max" -> it.copy(maxQuality = value)
                                else -> it.copy(maxSizeGb = value)
                            }
                        }
                        limitDialog = null
                    })
                }
            }
        }
    }

    if (showReuseCacheDurationDialog) {
        ReuseCacheDurationDialog(
            selectedHours = settings.streamReuseLastLinkCacheHours,
            onDurationSelected = { hours ->
                PlayerSettingsRepository.setStreamReuseLastLinkCacheHours(hours)
                showReuseCacheDurationDialog = false
            },
            onDismiss = { showReuseCacheDurationDialog = false },
        )
    }

    if (showAutoPlayModeDialog) {
        StreamAutoPlayModeDialog(
            selectedMode = settings.streamAutoPlayMode,
            onModeSelected = {
                PlayerSettingsRepository.setStreamAutoPlayMode(it)
                showAutoPlayModeDialog = false
            },
            onDismiss = { showAutoPlayModeDialog = false },
        )
    }

    if (showAutoPlaySourceDialog) {
        StreamAutoPlaySourceDialog(
            pluginsEnabled = pluginsEnabled,
            selectedSource = settings.streamAutoPlaySource,
            onSourceSelected = {
                PlayerSettingsRepository.setStreamAutoPlaySource(it)
                showAutoPlaySourceDialog = false
            },
            onDismiss = { showAutoPlaySourceDialog = false },
        )
    }

    if (showAutoPlayAddonSelectionDialog) {
        val usenetEnabled = if (UsenetRepository.isSupported) {
            val usenetState by remember {
                UsenetRepository.ensureLoaded()
                UsenetRepository.uiState
            }.collectAsStateWithLifecycle()
            usenetState.sources.enabled
        } else {
            false
        }
        val addonNames = addonUiState.addons
            .enabledAddons()
            .mapNotNull { it.manifest }
            .filter { manifest -> manifest.resources.any { resource -> resource.name == "stream" } }
            .map { it.name }
            // Auto-play counts built-in Usenet among the addons, so it can be allowed like one.
            .plus(listOfNotNull(BUILT_IN_USENET_GROUP_NAME.takeIf { usenetEnabled }))
            .distinct()
            .sorted()
        StreamAutoPlayProviderSelectionDialog(
            title = stringResource(Res.string.settings_playback_allowed_addons),
            allLabel = stringResource(Res.string.settings_playback_all_addons),
            items = addonNames,
            selectedItems = settings.streamAutoPlaySelectedAddons,
            onSelectionSaved = {
                PlayerSettingsRepository.setStreamAutoPlaySelectedAddons(it)
                showAutoPlayAddonSelectionDialog = false
            },
            onDismiss = { showAutoPlayAddonSelectionDialog = false },
        )
    }

    if (pluginsEnabled && showAutoPlayPluginSelectionDialog) {
        val pluginNames = pluginUiState.scrapers
            .filter { it.enabled }
            .map { it.name }
            .distinct()
            .sorted()
        StreamAutoPlayProviderSelectionDialog(
            title = stringResource(Res.string.settings_playback_allowed_plugins),
            allLabel = stringResource(Res.string.settings_playback_all_plugins),
            items = pluginNames,
            selectedItems = settings.streamAutoPlaySelectedPlugins,
            onSelectionSaved = {
                PlayerSettingsRepository.setStreamAutoPlaySelectedPlugins(it)
                showAutoPlayPluginSelectionDialog = false
            },
            onDismiss = { showAutoPlayPluginSelectionDialog = false },
        )
    }

    if (showAutoPlayRegexDialog) {
        StreamAutoPlayRegexDialog(
            initialRegex = settings.streamAutoPlayRegex,
            onSave = {
                PlayerSettingsRepository.setStreamAutoPlayRegex(it)
                showAutoPlayRegexDialog = false
            },
            onDismiss = { showAutoPlayRegexDialog = false },
        )
    }
}

@Composable
private fun formatReuseCacheDuration(hours: Int): String = when {
    hours < 24 && hours == 1 -> stringResource(Res.string.settings_playback_duration_hour_one, hours)
    hours < 24 -> stringResource(Res.string.settings_playback_duration_hours, hours)
    hours % 24 == 0 -> {
        val days = hours / 24
        if (days == 1) stringResource(Res.string.settings_playback_duration_day_one, days)
        else stringResource(Res.string.settings_playback_duration_days, days)
    }
    else -> stringResource(Res.string.settings_playback_duration_hours, hours)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ReuseCacheDurationDialog(
    selectedHours: Int,
    onDurationSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(1, 2, 3, 6, 12, 24, 48, 72, 168)

    DialogSurface(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.settings_playback_last_link_cache_duration),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { hours ->
                val isSelected = hours == selectedHours
                DialogOption(
                    text = formatReuseCacheDuration(hours),
                    selected = isSelected,
                    onClick = { onDurationSelected(hours) },
                )
            }
        }

        DialogButtons {
            DialogButton(
                text = stringResource(Res.string.action_done),
                onClick = onDismiss,
            )
        }
    }
}

internal fun StreamAutoPlaySource.labelRes(pluginsEnabled: Boolean): StringResource = when (this) {
    StreamAutoPlaySource.ALL_SOURCES ->
        if (pluginsEnabled) Res.string.settings_playback_source_scope_all_sources
        else Res.string.settings_playback_source_scope_all_addons
    StreamAutoPlaySource.INSTALLED_ADDONS_ONLY -> Res.string.settings_playback_source_scope_installed_addons_only
    StreamAutoPlaySource.ENABLED_PLUGINS_ONLY -> Res.string.settings_playback_source_scope_enabled_plugins_only
}

internal val StreamAutoPlayMode.labelRes: StringResource
    get() = when (this) {
        StreamAutoPlayMode.MANUAL -> Res.string.settings_playback_stream_selection_mode_manual
        StreamAutoPlayMode.FIRST_STREAM -> Res.string.settings_playback_stream_selection_mode_first_stream
        StreamAutoPlayMode.REGEX_MATCH -> Res.string.settings_playback_stream_selection_mode_regex
    }
