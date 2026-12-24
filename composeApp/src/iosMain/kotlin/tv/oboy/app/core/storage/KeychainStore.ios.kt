package tv.oboy.app.core.storage

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.CoreFoundation.*
import platform.Foundation.NSUserDefaults
import platform.Security.*

/**
 * The generic-password items of one Keychain service, readable on this device only after its first unlock.
 *
 * Some sideloading tools sign the app without Keychain access (errSecMissingEntitlement). Values then go to
 * the app's own preferences, so the app still starts and remembers its settings.
 */
@OptIn(ExperimentalForeignApi::class)
internal class KeychainStore(private val service: String) {
    private val defaults get() = NSUserDefaults.standardUserDefaults
    private val fallbackPrefix = "keychain.$service."

    fun read(key: String): String? = query(key) { query ->
        CFDictionarySetValue(query, kSecReturnData, kCFBooleanTrue)
        CFDictionarySetValue(query, kSecMatchLimit, kSecMatchLimitOne)
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, result.ptr)
            if (status == errSecItemNotFound || status == errSecMissingEntitlement) {
                return@memScoped defaults.stringForKey(fallbackPrefix + key)
            }
            // Not treated as empty: the next save would overwrite what is stored.
            check(status == errSecSuccess) { "Unable to read $service (OSStatus $status)" }
            val data: CFDataRef = result.value?.reinterpret() ?: return@memScoped null
            try {
                val length = CFDataGetLength(data).toInt()
                val bytes = CFDataGetBytePtr(data)
                if (length == 0 || bytes == null) "" else ByteArray(length) { bytes[it].toByte() }.decodeToString()
            } finally {
                CFRelease(data)
            }
        }
    }

    fun write(key: String, value: String?) {
        if (value == null) {
            query(key) { checkDelete(SecItemDelete(it)) }
            defaults.removeObjectForKey(fallbackPrefix + key)
            return
        }
        val status = query(key) { save(it, value) }
        if (status == errSecMissingEntitlement) {
            defaults.setObject(value, forKey = fallbackPrefix + key)
        } else {
            check(status == errSecSuccess) { "Unable to save $service (OSStatus $status)" }
            defaults.removeObjectForKey(fallbackPrefix + key)
        }
    }

    fun clear() {
        query(null) { checkDelete(SecItemDelete(it)) }
        defaults.dictionaryRepresentation().keys
            .filterIsInstance<String>()
            .filter { it.startsWith(fallbackPrefix) }
            .forEach(defaults::removeObjectForKey)
    }

    private fun save(query: CFMutableDictionaryRef, value: String): Int {
        val bytes = value.encodeToByteArray().toUByteArray()
        val data = (if (bytes.isEmpty()) CFDataCreate(null, null, 0L) else CFDataCreate(null, bytes.refTo(0), bytes.size.toLong()))
            ?: error("Unable to encode a value for $service")
        val attributes = dictionary()
        try {
            CFDictionarySetValue(attributes, kSecValueData, data)
            val updated = SecItemUpdate(query, attributes)
            if (updated != errSecItemNotFound) return updated
            CFDictionarySetValue(query, kSecValueData, data)
            CFDictionarySetValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            return SecItemAdd(query, null)
        } finally {
            CFRelease(attributes)
            CFRelease(data)
        }
    }

    private fun checkDelete(status: Int) {
        check(status == errSecSuccess || status == errSecItemNotFound || status == errSecMissingEntitlement) {
            "Unable to clear $service (OSStatus $status)"
        }
    }

    private fun dictionary(): CFMutableDictionaryRef =
        CFDictionaryCreateMutable(null, 0L, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
            ?: error("Unable to create a Keychain query")

    private inline fun <T> query(key: String?, block: (CFMutableDictionaryRef) -> T): T {
        val serviceName = CFStringCreateWithCString(null, service, kCFStringEncodingUTF8)
            ?: error("Unable to encode the Keychain service")
        val account = key?.let { CFStringCreateWithCString(null, it, kCFStringEncodingUTF8) }
        val query = dictionary()
        try {
            CFDictionarySetValue(query, kSecClass, kSecClassGenericPassword)
            CFDictionarySetValue(query, kSecAttrService, serviceName)
            account?.let { CFDictionarySetValue(query, kSecAttrAccount, it) }
            return block(query)
        } finally {
            CFRelease(query)
            account?.let { CFRelease(it) }
            CFRelease(serviceName)
        }
    }
}
