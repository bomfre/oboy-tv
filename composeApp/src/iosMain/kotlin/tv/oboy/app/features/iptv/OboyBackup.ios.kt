package tv.oboy.app.features.iptv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.writeToFile
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject
import tv.oboy.app.core.platform.toNSData

@Composable
internal actual fun rememberTextFileSaver(onResult: (Result<Unit>) -> Unit): (fileName: String, text: String) -> Unit {
    val presenter = LocalUIViewController.current
    val latest = rememberUpdatedState(onResult)
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                latest.value(Result.success(Unit))
            }
        }
    }
    return { fileName, text ->
        val path = NSTemporaryDirectory().trimEnd('/') + "/" + fileName.replace('/', '-')
        if (text.encodeToByteArray().toNSData().writeToFile(path, atomically = true)) {
            // The system asks where to keep it: this iPhone, iCloud Drive or another app.
            val picker = UIDocumentPickerViewController(
                forExportingURLs = listOf(NSURL.fileURLWithPath(path)),
                asCopy = true,
            )
            picker.delegate = delegate
            presenter.presentViewController(picker, true, null)
        } else {
            latest.value(Result.failure(IllegalStateException("Couldn't write the file.")))
        }
    }
}
