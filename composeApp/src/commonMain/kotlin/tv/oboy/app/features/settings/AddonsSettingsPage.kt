package tv.oboy.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import tv.oboy.app.features.addons.AddonListRow
import tv.oboy.app.features.addons.addonsPageContent

internal fun LazyListScope.addonsSettingsContent(rows: List<AddonListRow>) {
    addonsPageContent(rows)
    addonLinksImportItem()
}
