package tv.oboy.app.desktop

import java.io.File
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** AES keys kept in the app's data folder, readable only by the signed-in user. */
object DesktopSecrets {
    private val lock = Any()

    fun secretKey(alias: String): SecretKey = synchronized(lock) {
        val dir = File(DesktopContext.dataDir, "keys").apply { mkdirs() }
        val file = File(dir, alias.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".key")
        val bytes = if (file.isFile && file.length() == 32L) {
            file.readBytes()
        } else {
            ByteArray(32).also(SecureRandom()::nextBytes).also { key ->
                file.writeBytes(key)
                runCatching {
                    file.setReadable(false, false); file.setReadable(true, true)
                    file.setWritable(false, false); file.setWritable(true, true)
                }
            }
        }
        SecretKeySpec(bytes, "AES")
    }
}

/** android.util.Base64 calls, on java.util.Base64. */
object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val URL_SAFE = 8

    fun encodeToString(input: ByteArray, flags: Int): String {
        var enc = if (flags and URL_SAFE != 0) java.util.Base64.getUrlEncoder() else java.util.Base64.getEncoder()
        if (flags and NO_PADDING != 0) enc = enc.withoutPadding()
        return enc.encodeToString(input)
    }

    fun decode(input: String, flags: Int): ByteArray =
        if (flags and URL_SAFE != 0) java.util.Base64.getUrlDecoder().decode(input.trim())
        else java.util.Base64.getMimeDecoder().decode(input.trim())
}
