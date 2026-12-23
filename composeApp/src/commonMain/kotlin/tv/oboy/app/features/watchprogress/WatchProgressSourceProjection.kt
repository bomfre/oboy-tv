package tv.oboy.app.features.watchprogress

import tv.oboy.app.features.tracking.WatchProgressSource

internal fun projectWatchProgressSourceEntries(
    source: WatchProgressSource,
    oboyEntries: Collection<WatchProgressEntry>,
    providerEntries: Collection<WatchProgressEntry>,
): List<WatchProgressEntry> = if (source.providerId == null) {
    oboyEntries.toList()
} else {
    providerEntries.toList()
}
