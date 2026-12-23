package tv.oboy.app.features.player

import java.io.File
import uk.co.caprica.vlcj.factory.discovery.provider.DiscoveryDirectoryProvider

/**
 * Points vlcj at the VLC engine shipped inside the Oboy TV installer, so the person does not
 * have to install VLC. Windows: <resources>/vlc (libvlc.dll + plugins). Mac: <resources>/vlc/lib
 * (dylibs) with <resources>/vlc/plugins beside it. Falls back to an installed VLC when missing.
 */
class BundledVlcDirectoryProvider : DiscoveryDirectoryProvider {
    private fun bundledDir(): File? {
        val base = System.getProperty("compose.application.resources.dir")?.let(::File) ?: return null
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val dir = if (os.contains("mac")) File(base, "vlc/lib") else File(base, "vlc")
        return dir.takeIf { it.isDirectory && (it.listFiles()?.any { f -> f.name.startsWith("libvlc") } == true) }
    }

    override fun priority(): Int = 1000

    override fun directories(): Array<String> = bundledDir()?.let { arrayOf(it.absolutePath) } ?: emptyArray()

    override fun supported(): Boolean = bundledDir() != null
}
