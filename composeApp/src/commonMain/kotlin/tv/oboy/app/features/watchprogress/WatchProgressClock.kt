package tv.oboy.app.features.watchprogress

internal expect object WatchProgressClock {
    fun nowEpochMs(): Long
}
