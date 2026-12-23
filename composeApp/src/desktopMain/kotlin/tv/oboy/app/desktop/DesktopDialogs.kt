package tv.oboy.app.desktop

import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/** Native open, save and folder dialogs. Results come back on the Swing thread. */
object DesktopDialogs {
    private val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

    fun openFile(title: String = "Open", onResult: (File?) -> Unit) = SwingUtilities.invokeLater {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
        dialog.isVisible = true
        onResult(dialog.file?.let { File(dialog.directory, it) })
    }

    fun saveFile(suggestedName: String, title: String = "Save", onResult: (File?) -> Unit) = SwingUtilities.invokeLater {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
        dialog.file = suggestedName
        dialog.isVisible = true
        onResult(dialog.file?.let { File(dialog.directory, it) })
    }

    fun chooseFolder(onResult: (File?) -> Unit) = SwingUtilities.invokeLater {
        if (isMac) {
            System.setProperty("apple.awt.fileDialogForDirectories", "true")
            try {
                val dialog = FileDialog(null as Frame?, "Choose folder", FileDialog.LOAD)
                dialog.isVisible = true
                onResult(dialog.file?.let { File(dialog.directory, it) })
            } finally {
                System.setProperty("apple.awt.fileDialogForDirectories", "false")
            }
        } else {
            val chooser = JFileChooser().apply {
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                dialogTitle = "Choose folder"
            }
            onResult(if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null)
        }
    }
}
