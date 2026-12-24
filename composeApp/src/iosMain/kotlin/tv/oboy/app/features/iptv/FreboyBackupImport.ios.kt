package tv.oboy.app.features.iptv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject
import tv.oboy.app.core.platform.toByteArray

@Composable
internal actual fun rememberTextFileImporter(onResult: (Result<String>) -> Unit): () -> Unit {
    val presenter = LocalUIViewController.current
    val latest = rememberUpdatedState(onResult)
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
                val accessed = url.startAccessingSecurityScopedResource()
                val result = runCatching {
                    val data = checkNotNull(NSData.dataWithContentsOfURL(url)) { "Couldn't read the file." }
                    data.toByteArray().decodeToString()
                }
                if (accessed) url.stopAccessingSecurityScopedResource()
                latest.value(result)
            }
        }
    }
    return {
        val picker = UIDocumentPickerViewController(
            documentTypes = listOf("public.data", "public.text", "public.json"),
            inMode = UIDocumentPickerMode.UIDocumentPickerModeImport,
        )
        picker.delegate = delegate
        picker.allowsMultipleSelection = false
        presenter.presentViewController(picker, true, null)
    }
}
