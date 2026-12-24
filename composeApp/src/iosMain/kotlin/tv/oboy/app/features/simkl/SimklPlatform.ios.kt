package tv.oboy.app.features.simkl

import tv.oboy.app.core.storage.KeychainStore
import tv.oboy.app.core.storage.ProfileScopedKey
import tv.oboy.app.features.plugins.cryptointerop.CC_SHA256
import tv.oboy.app.features.plugins.cryptointerop.CC_SHA256_DIGEST_LENGTH
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.refTo
import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults
import platform.Foundation.timeIntervalSince1970
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault

internal actual object SimklPlatformClock {
    actual fun nowEpochMs(): Long = (NSDate().timeIntervalSince1970 * 1_000.0).toLong()
}

internal actual object SimklPkceCrypto {
    @OptIn(ExperimentalForeignApi::class)
    actual fun secureRandomBytes(size: Int): ByteArray {
        require(size > 0)
        val bytes = ByteArray(size)
        val status = SecRandomCopyBytes(kSecRandomDefault, size.toULong(), bytes.refTo(0))
        check(status == errSecSuccess) { "Secure random generation failed" }
        return bytes
    }

    @OptIn(ExperimentalForeignApi::class)
    actual fun sha256(value: ByteArray): ByteArray {
        require(value.isNotEmpty())
        val output = UByteArray(CC_SHA256_DIGEST_LENGTH.toInt())
        CC_SHA256(value.refTo(0), value.size.toUInt(), output.refTo(0))
        return ByteArray(output.size) { index -> output[index].toByte() }
    }
}

internal actual object SimklAuthStorage {
    private const val METADATA_KEY = "simkl_auth_metadata"
    private const val ACCESS_TOKEN_KEY = "simkl_access_token"
    private const val CODE_VERIFIER_KEY = "simkl_code_verifier"
    private val keychain = KeychainStore("tv.oboy.media.simkl")

    actual fun loadMetadataPayload(): String? =
        NSUserDefaults.standardUserDefaults.stringForKey(ProfileScopedKey.of(METADATA_KEY))

    actual fun saveMetadataPayload(payload: String) {
        NSUserDefaults.standardUserDefaults.setObject(payload, forKey = ProfileScopedKey.of(METADATA_KEY))
    }

    actual fun loadAccessToken(): String? = loadKeychainValue(ACCESS_TOKEN_KEY)

    actual fun saveAccessToken(value: String?) = saveKeychainValue(ACCESS_TOKEN_KEY, value)

    actual fun loadCodeVerifier(): String? = loadKeychainValue(CODE_VERIFIER_KEY)

    actual fun saveCodeVerifier(value: String?) = saveKeychainValue(CODE_VERIFIER_KEY, value)

    actual fun removeProfile(profileId: Int) {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(ProfileScopedKey.of(METADATA_KEY, profileId))
        deleteKeychainValue(ACCESS_TOKEN_KEY, profileId)
        deleteKeychainValue(CODE_VERIFIER_KEY, profileId)
    }

    private fun loadKeychainValue(key: String): String? =
        runCatching { keychain.read(ProfileScopedKey.of(key)) }.getOrNull()

    private fun saveKeychainValue(key: String, value: String?) =
        keychain.write(ProfileScopedKey.of(key), value?.takeIf { it.isNotBlank() })

    private fun deleteKeychainValue(key: String, profileId: Int) =
        keychain.write(ProfileScopedKey.of(key, profileId), null)
}
