package tv.oboy.app.features.downloads

internal actual object DownloadFolders {
    actual fun options(): List<DownloadFolderOption> = emptyList()
    actual fun selectedId(): String = "private"
    actual fun select(id: String) = Unit
}
