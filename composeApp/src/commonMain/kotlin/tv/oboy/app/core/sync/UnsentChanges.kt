package tv.oboy.app.core.sync

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import tv.oboy.app.features.servers.ServerStorage

/**
 * Remembers which changes made on this device never reached the account, for example while offline. The next sync sends
 * those before it takes the account's copy, which would otherwise replace them.
 */
internal object UnsentChanges {
    private const val KEY = "account.unsent"
    private val lock = SynchronizedObject()

    fun has(kind: String, profileId: Int): Boolean = "$kind:$profileId" in read()

    /** Runs [send]; the change counts as unsent until it succeeds. */
    suspend fun <T> sending(kind: String, profileId: Int, send: suspend () -> T): T {
        val signedIn = SyncManager.canSync()
        if (signedIn) change { it + "$kind:$profileId" }
        val result = send()
        if (signedIn) change { it - "$kind:$profileId" }
        return result
    }

    private fun read(): Set<String> = ServerStorage.read(KEY)?.lines()?.filter(String::isNotBlank)?.toSet().orEmpty()

    private fun change(transform: (Set<String>) -> Set<String>) = synchronized(lock) {
        val before = read()
        val after = transform(before)
        if (after != before) ServerStorage.write(KEY, after.joinToString("\n").ifEmpty { null })
    }
}
