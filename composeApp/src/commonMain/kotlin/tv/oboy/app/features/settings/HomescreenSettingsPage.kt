package tv.oboy.app.features.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.LocalOboyReorderSession
import tv.oboy.app.core.ui.OboyReorderableItem
import tv.oboy.app.core.ui.OboyActionLabel
import tv.oboy.app.core.ui.OboyLoadingIndicator
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.home.HomeCatalogSettingsItem
import tv.oboy.app.features.home.HomeCatalogSettingsRepository
import tv.oboy.app.features.home.components.HomeEmptyStateCard
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.action_retry
import oboy.composeapp.generated.resources.action_reset
import oboy.composeapp.generated.resources.layout_hide_unreleased
import oboy.composeapp.generated.resources.layout_hide_unreleased_sub
import oboy.composeapp.generated.resources.layout_catalog_type
import oboy.composeapp.generated.resources.layout_catalog_type_sub
import oboy.composeapp.generated.resources.settings_homescreen_empty_message
import oboy.composeapp.generated.resources.settings_homescreen_empty_title
import oboy.composeapp.generated.resources.settings_homescreen_addon_catalog_count
import oboy.composeapp.generated.resources.settings_homescreen_follow_addons_order
import oboy.composeapp.generated.resources.settings_homescreen_follow_addons_order_description
import oboy.composeapp.generated.resources.settings_homescreen_keep_home_focused
import oboy.composeapp.generated.resources.settings_homescreen_limit_reached
import oboy.composeapp.generated.resources.settings_homescreen_load_failed_title
import oboy.composeapp.generated.resources.settings_homescreen_no_sources_selected
import oboy.composeapp.generated.resources.settings_homescreen_pin_to_move_toast
import oboy.composeapp.generated.resources.settings_homescreen_section_catalogs
import oboy.composeapp.generated.resources.settings_homescreen_section_catalogs_collections
import oboy.composeapp.generated.resources.settings_homescreen_section_collections
import oboy.composeapp.generated.resources.settings_homescreen_section_hero
import oboy.composeapp.generated.resources.settings_homescreen_section_hero_sources
import oboy.composeapp.generated.resources.settings_homescreen_selected_count
import oboy.composeapp.generated.resources.settings_homescreen_show_hero
import oboy.composeapp.generated.resources.settings_homescreen_show_hero_description
import oboy.composeapp.generated.resources.settings_homescreen_summary
import oboy.composeapp.generated.resources.settings_homescreen_summary_hint
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableCollectionItemScope

internal fun LazyListScope.homescreenSettingsContent(
    isTablet: Boolean,
    heroEnabled: Boolean,
    showCatalogType: Boolean,
    hideUnreleasedContent: Boolean,
    items: List<HomeCatalogSettingsItem>,
) {
    val selectedHeroSourceCount = items.count { it.heroSourceEnabled }
    item(key = "home_style") {
        SettingsSection(title = "HOME STYLE", isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                val style by tv.oboy.app.features.sports.SportsRepository.homeStyle.collectAsState()
                tv.oboy.app.features.sports.HomeStyle.entries.forEachIndexed { i, option ->
                    if (i > 0) SettingsGroupDivider(isTablet = isTablet)
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth()
                            .clickable { tv.oboy.app.features.sports.SportsRepository.setHomeStyle(option) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                            Text(option.description, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        tv.oboy.app.core.ui.controls.RadioButton(
                            selected = style == option,
                            onClick = { tv.oboy.app.features.sports.SportsRepository.setHomeStyle(option) },
                        )
                    }
                }
            }
        }
    }
    item(key = "home_sources") { HomeSourcesSection(isTablet) }
    item {
        SettingsSection(
            title = stringResource(Res.string.settings_homescreen_section_hero),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_homescreen_show_hero),
                    description = stringResource(Res.string.settings_homescreen_show_hero_description),
                    checked = heroEnabled,
                    isTablet = isTablet,
                    onCheckedChange = HomeCatalogSettingsRepository::setHeroEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.layout_catalog_type),
                    description = stringResource(Res.string.layout_catalog_type_sub),
                    checked = showCatalogType,
                    isTablet = isTablet,
                    onCheckedChange = HomeCatalogSettingsRepository::setShowCatalogType,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.layout_hide_unreleased),
                    description = stringResource(Res.string.layout_hide_unreleased_sub),
                    checked = hideUnreleasedContent,
                    isTablet = isTablet,
                    onCheckedChange = HomeCatalogSettingsRepository::setHideUnreleasedContent,
                )
            }
        }
    }
    item {
        val catalogOnlyItems = items.filter { !it.isCollection }
        if (heroEnabled && catalogOnlyItems.isNotEmpty()) {
            var heroSourcesExpanded by remember { mutableStateOf(false) }
            SettingsSection(
                title = stringResource(Res.string.settings_homescreen_section_hero_sources),
                isTablet = isTablet,
            ) {
                HeroSourcesDropdown(
                    isTablet = isTablet,
                    items = catalogOnlyItems,
                    selectedHeroSourceCount = selectedHeroSourceCount,
                    expanded = heroSourcesExpanded,
                    onExpandedChange = { heroSourcesExpanded = it },
                )
            }
        }
    }
}

internal fun LazyListScope.catalogsSettingsContent(
    isTablet: Boolean,
    followAddonsOrder: Boolean,
    items: List<HomeCatalogSettingsItem>,
    isCatalogLoading: Boolean,
    catalogErrorMessage: String?,
) {
    item {
        HomescreenSummaryCard(
            isTablet = isTablet,
            enabledCatalogCount = items.count { it.enabled },
            totalCatalogCount = items.size,
            selectedHeroSourceCount = items.count { it.heroSourceEnabled },
        )
    }
    if (isCatalogLoading && items.isEmpty()) {
        item {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                OboyLoadingIndicator(
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    } else if (catalogErrorMessage != null && items.isEmpty()) {
        item {
            HomeEmptyStateCard(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(Res.string.settings_homescreen_load_failed_title),
                message = catalogErrorMessage,
                actionLabel = stringResource(Res.string.action_retry),
                onActionClick = AddonRepository::refreshAll,
            )
        }
    } else if (items.isEmpty()) {
        item {
            HomeEmptyStateCard(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(Res.string.settings_homescreen_empty_title),
                message = stringResource(Res.string.settings_homescreen_empty_message),
            )
        }
    } else {
        item(key = HOMESCREEN_CATALOGS_HEADER_KEY) {
            val catalogCount = items.count { !it.isCollection }
            val collectionCount = items.count { it.isCollection }
            val sectionTitle = when {
                collectionCount > 0 && catalogCount > 0 -> stringResource(Res.string.settings_homescreen_section_catalogs_collections)
                collectionCount > 0 -> stringResource(Res.string.settings_homescreen_section_collections)
                else -> stringResource(Res.string.settings_homescreen_section_catalogs)
            }
            SettingsSection(
                title = sectionTitle,
                isTablet = isTablet,
                actions = {
                    OboyActionLabel(
                        text = stringResource(Res.string.action_reset),
                        onClick = HomeCatalogSettingsRepository::resetToDefaults,
                    )
                },
            ) {
                SettingsGroup(isTablet = isTablet) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_homescreen_follow_addons_order),
                        description = stringResource(Res.string.settings_homescreen_follow_addons_order_description),
                        checked = followAddonsOrder,
                        isTablet = isTablet,
                        onCheckedChange = HomeCatalogSettingsRepository::setFollowAddonsOrder,
                    )
                }
            }
        }
        val entries = homescreenCatalogListEntries(items, followAddonsOrder)
        itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
            HomescreenCatalogListEntry(
                entry = entry,
                isFirst = index == 0,
                isLast = index == entries.lastIndex,
                isTablet = isTablet,
            )
        }
    }
}

@Composable
private fun HeroSourcesDropdown(
    isTablet: Boolean,
    items: List<HomeCatalogSettingsItem>,
    selectedHeroSourceCount: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    val noSourcesSelected = stringResource(Res.string.settings_homescreen_no_sources_selected)
    SettingsGroup(isTablet = isTablet) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .clickable { onExpandedChange(!expanded) },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        Res.string.settings_homescreen_selected_count,
                        selectedHeroSourceCount,
                        HomeCatalogSettingsRepository.HERO_SOURCE_SELECTION_LIMIT,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = items.filter { it.heroSourceEnabled }
                        .joinToString(separator = ", ") { it.displayTitle }
                        .ifBlank { noSourcesSelected },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                SettingsGroupDivider(isTablet = isTablet)
                items.forEachIndexed { index, item ->
                    if (index > 0) {
                        SettingsGroupDivider(isTablet = isTablet)
                    }
                    SettingsSwitchRow(
                        title = item.displayTitle,
                        description = if (!item.heroSourceEnabled &&
                            selectedHeroSourceCount >= HomeCatalogSettingsRepository.HERO_SOURCE_SELECTION_LIMIT
                        ) {
                            stringResource(
                                Res.string.settings_homescreen_limit_reached,
                                item.addonName,
                                HomeCatalogSettingsRepository.HERO_SOURCE_SELECTION_LIMIT,
                            )
                        } else {
                            item.addonName
                        },
                        checked = item.heroSourceEnabled,
                        enabled = item.heroSourceEnabled ||
                            selectedHeroSourceCount < HomeCatalogSettingsRepository.HERO_SOURCE_SELECTION_LIMIT,
                        isTablet = isTablet,
                        onCheckedChange = { HomeCatalogSettingsRepository.setHeroSourceEnabled(item.key, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomescreenSummaryCard(
    isTablet: Boolean,
    enabledCatalogCount: Int,
    totalCatalogCount: Int,
    selectedHeroSourceCount: Int,
) {
    SettingsGroup(isTablet = isTablet) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(Res.string.settings_homescreen_keep_home_focused),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(
                    Res.string.settings_homescreen_summary,
                    enabledCatalogCount,
                    totalCatalogCount,
                    selectedHeroSourceCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.settings_homescreen_summary_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private class HomescreenCatalogListEntry(
    val key: String,
    val items: List<HomeCatalogSettingsItem>,
    val isAddonBlock: Boolean = false,
)

private fun homescreenCatalogListEntries(
    items: List<HomeCatalogSettingsItem>,
    followAddonsOrder: Boolean,
): List<HomescreenCatalogListEntry> {
    if (!followAddonsOrder) {
        return items.map { HomescreenCatalogListEntry(homescreenCatalogRowKey(it.key), listOf(it)) }
    }
    val entries = mutableListOf<HomescreenCatalogListEntry>()
    var block = mutableListOf<HomeCatalogSettingsItem>()
    fun closeBlock() {
        if (block.isEmpty()) return
        entries += HomescreenCatalogListEntry(homescreenCatalogBlockKey(block.first().key), block, isAddonBlock = true)
        block = mutableListOf()
    }
    items.forEach { item ->
        if (item.isCollection || item.addonKey == null) {
            closeBlock()
            entries += HomescreenCatalogListEntry(homescreenCatalogRowKey(item.key), listOf(item))
        } else {
            if (block.isNotEmpty() && block.last().addonKey != item.addonKey) closeBlock()
            block += item
        }
    }
    closeBlock()
    return entries
}

@Composable
private fun LazyItemScope.HomescreenCatalogListEntry(
    entry: HomescreenCatalogListEntry,
    isFirst: Boolean,
    isLast: Boolean,
    isTablet: Boolean,
) {
    val collapsed = entry.isAddonBlock && LocalOboyReorderSession.current?.isCompact == true
    OboyReorderableItem(
        key = entry.key,
        enabled = entry.items.none { it.isPinnedToTop },
    ) { dragHandleScope, isDragging ->
        Column(
            modifier = Modifier.settingsCardSegment(
                isFirst = isFirst,
                isLast = isLast,
                isLifted = isDragging,
            ),
        ) {
            if (collapsed) {
                if (!isFirst) {
                    SettingsGroupDivider(isTablet = isTablet)
                }
                HomescreenCollapsedAddonRow(
                    addonName = entry.items.first().addonName,
                    catalogCount = entry.items.size,
                    isTablet = isTablet,
                )
                return@Column
            }
            entry.items.forEachIndexed { index, item ->
                key(item.key) {
                    HomescreenCatalogEntryRow(
                        item = item,
                        showDivider = !isFirst || index > 0,
                        isTablet = isTablet,
                        dragHandleScope = dragHandleScope,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomescreenCatalogEntryRow(
    item: HomeCatalogSettingsItem,
    showDivider: Boolean,
    isTablet: Boolean,
    dragHandleScope: ReorderableCollectionItemScope?,
) {
    var expanded by rememberSaveable(item.key) { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current
    val pinToMoveToast = stringResource(Res.string.settings_homescreen_pin_to_move_toast)
    if (showDivider) {
        SettingsGroupDivider(isTablet = isTablet)
    }
    HomescreenCatalogRow(
        item = item,
        isTablet = isTablet,
        expanded = expanded,
        onExpandedChange = { expanded = it },
        onTitleChange = { HomeCatalogSettingsRepository.setCustomTitle(item.key, it) },
        onEnabledChange = { HomeCatalogSettingsRepository.setEnabled(item.key, it) },
        dragHandleScope = dragHandleScope,
        onPinnedDragAttempt = {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            OboyToastController.show(pinToMoveToast)
        },
    )
}

@Composable
private fun HomescreenCollapsedAddonRow(
    addonName: String,
    catalogCount: Int,
    isTablet: Boolean,
) {
    val tokens = MaterialTheme.oboy
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isTablet) 20.dp else 16.dp,
                vertical = if (isTablet) 18.dp else 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = addonName,
            style = MaterialTheme.typography.bodyLarge,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = pluralStringResource(Res.plurals.settings_homescreen_addon_catalog_count, catalogCount, catalogCount),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textMuted,
        )
    }
}


@Composable
private fun HomeSourcesSection(isTablet: Boolean) {
    val sources = tv.oboy.app.features.home.HomeSources
    val settings by sources.settings.collectAsState()
    var entries by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(emptyList<tv.oboy.app.features.home.HomeSourceEntry>()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        entries = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val addons = tv.oboy.app.features.addons.AddonRepository.uiState.value.addons
            sources.entries(tv.oboy.app.features.home.buildHomeCatalogDefinitions(addons))
        }
    }
    SettingsSection(title = "SOURCES ON HOME", isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet) {
            tv.oboy.app.features.home.HomeSourceKind.entries.forEachIndexed { i, kind ->
                if (i > 0) SettingsGroupDivider(isTablet = isTablet)
                val on = kind.name !in settings.hiddenKinds
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().clickable { sources.setKindVisible(kind, !on) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text(kind.label, style = MaterialTheme.typography.bodyLarge)
                        Text(kind.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    tv.oboy.app.core.ui.controls.Switch(checked = on, onCheckedChange = { sources.setKindVisible(kind, it) })
                }
                val ofKind = entries.filter { it.kind == kind }
                if (on && ofKind.size > 1) {
                    for (e in ofKind) {
                        val sourceOn = e.id !in settings.hiddenSources
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth().clickable { sources.setSourceVisible(e.id, !sourceOn) }
                                .padding(start = 32.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(e.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            tv.oboy.app.core.ui.controls.Checkbox(checked = sourceOn, onCheckedChange = { sources.setSourceVisible(e.id, it) })
                        }
                    }
                }
            }
        }
    }
}
