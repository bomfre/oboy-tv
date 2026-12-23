package tv.oboy.app.features.downloads

internal expect object DownloadsClock {
    fun nowEpochMs(): Long
}
