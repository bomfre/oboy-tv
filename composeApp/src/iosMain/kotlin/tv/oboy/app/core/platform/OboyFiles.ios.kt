package tv.oboy.app.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

private val unsafeNameCharacters = Regex("[^A-Za-z0-9._-]")

@OptIn(ExperimentalForeignApi::class)
internal actual object OboyFiles {
    private val library get() = "${NSHomeDirectory()}/Library"

    actual fun gunzip(bytes: ByteArray): ByteArray {
        if (bytes.size < 2 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return bytes
        val chunks = ArrayList<ByteArray>()
        val buffer = ByteArray(64 * 1024)
        memScoped {
            val stream = alloc<z_stream>()
            stream.zalloc = null
            stream.zfree = null
            stream.opaque = null
            bytes.usePinned { input ->
                buffer.usePinned { output ->
                    stream.next_in = input.addressOf(0).reinterpret()
                    stream.avail_in = bytes.size.convert()
                    // 15 bits of window, plus 16 to read the gzip wrapper.
                    check(inflateInit2_(stream.ptr, 15 + 16, ZLIB_VERSION, sizeOf<z_stream>().convert()) == Z_OK) {
                        "Couldn't unpack the file."
                    }
                    try {
                        while (true) {
                            stream.next_out = output.addressOf(0).reinterpret()
                            stream.avail_out = buffer.size.convert()
                            val status = inflate(stream.ptr, Z_NO_FLUSH)
                            val produced = buffer.size - stream.avail_out.toInt()
                            if (produced > 0) chunks += buffer.copyOf(produced)
                            if (status == Z_STREAM_END) break
                            check(status == Z_OK) { "The compressed file is damaged." }
                        }
                    } finally {
                        inflateEnd(stream.ptr)
                    }
                }
            }
        }
        val out = ByteArray(chunks.sumOf { it.size })
        var at = 0
        for (chunk in chunks) {
            chunk.copyInto(out, at)
            at += chunk.size
        }
        return out
    }

    actual fun writeCacheFile(name: String, bytes: ByteArray): String =
        write("$library/Caches/oboy", name, bytes)

    actual fun writeAppFile(folder: String, name: String, bytes: ByteArray): String =
        write(appFolder(folder), name, bytes)

    actual fun readAppFile(folder: String, name: String): ByteArray? =
        NSData.dataWithContentsOfFile("${appFolder(folder)}/${safeName(name)}")?.toByteArray()

    // An iPhone app always writes inside its own space, so there is nothing to allow.
    actual fun hasAllFilesAccess(): Boolean = true

    private fun appFolder(folder: String) =
        "$library/Application Support/oboy/${folder.replace(unsafeNameCharacters, "_")}"

    private fun safeName(name: String) = name.replace(unsafeNameCharacters, "_").take(80)

    private fun write(folder: String, name: String, bytes: ByteArray): String {
        NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
        val path = "$folder/${safeName(name)}"
        check(bytes.toNSData().writeToFile(path, atomically = true)) { "Couldn't save $name." }
        return fileAddress(path)
    }
}

internal fun fileAddress(path: String): String = NSURL.fileURLWithPath(path).absoluteString ?: "file://$path"

/**
 * iOS moves the app's folder when the app is updated or reinstalled, so a saved file address has to
 * be pointed at the folder in use now.
 */
internal fun String.withCurrentAppFolder(): String {
    val home = NSURL.fileURLWithPath(NSHomeDirectory(), isDirectory = true).path?.trimEnd('/') ?: return this
    return replace(Regex("(/private)?/var/mobile/Containers/Data/Application/[0-9A-Fa-f-]{36}"), home)
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

/** Recordings and downloads live in the app's own folder in the Files app; there is no other folder to pick. */
@Composable
internal actual fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit = {
    tv.oboy.app.core.ui.OboyToastController.show(
        "On iPhone and iPad, files are kept in the Files app, under On My iPhone, Oboy TV.",
        4000L,
    )
}

@Composable
internal actual fun rememberImagePicker(onPicked: (ByteArray?) -> Unit): () -> Unit {
    val presenter = LocalUIViewController.current
    val latest = rememberUpdatedState(onPicked)
    val delegate = remember {
        object : NSObject(), PHPickerViewControllerDelegateProtocol {
            override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                picker.dismissViewControllerAnimated(true, null)
                val provider = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider
                if (provider == null) {
                    latest.value(null)
                    return
                }
                provider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                    // Photos are often HEIC, which the shared picture code can't read.
                    val jpeg = data?.let { UIImage(data = it) }?.let(::shrunkJpeg)
                    dispatch_async(dispatch_get_main_queue()) { latest.value(jpeg) }
                }
            }
        }
    }
    return {
        val configuration = PHPickerConfiguration().apply {
            selectionLimit = 1
            filter = PHPickerFilter.imagesFilter
        }
        val picker = PHPickerViewController(configuration)
        picker.delegate = delegate
        presenter.presentViewController(picker, true, null)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun shrunkJpeg(image: UIImage): ByteArray? {
    val (width, height) = image.size.useContents { width to height }
    val scale = minOf(1.0, 1024.0 / maxOf(width, height, 1.0))
    val w = width * scale
    val h = height * scale
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(w, h), false, 1.0)
    image.drawInRect(CGRectMake(0.0, 0.0, w, h))
    val small = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    return UIImageJPEGRepresentation(small ?: image, 0.9)?.toByteArray()
}

@Composable
internal actual fun rememberStorageAccessRequest(onResult: (Boolean) -> Unit): () -> Unit = { onResult(true) }
