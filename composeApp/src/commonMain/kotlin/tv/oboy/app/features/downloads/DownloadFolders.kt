package tv.oboy.app.features.downloads

data class DownloadFolderOption(val id: String, val label: String, val detail: String)

/** Where new downloads are saved. Downloads already made stay where they are. */
internal expect object DownloadFolders {
    fun options(): List<DownloadFolderOption>
    fun selectedId(): String
    fun select(id: String)
}
