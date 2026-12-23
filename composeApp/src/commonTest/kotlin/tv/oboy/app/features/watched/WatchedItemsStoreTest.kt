package tv.oboy.app.features.watched

import tv.oboy.app.features.tracking.TrackingProviderId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchedItemsStoreTest {
    @Test
    fun `concurrent updates publish coherent item snapshots`() = runBlocking {
        val store = WatchedItemsStore()

        coroutineScope {
            repeat(4) { writer ->
                launch(Dispatchers.Default) {
                    repeat(500) { index ->
                        val key = "$writer:$index"
                        val item = WatchedItem(
                            id = key,
                            type = "movie",
                            name = key,
                            markedAtEpochMs = index.toLong(),
                        )
                        store.update { oboyItems, providerItems, dirtyOboyKeys, dirtyProviderKeys ->
                            oboyItems[key] = item
                            providerItems
                                .getOrPut(TrackingProviderId.TRAKT, ::mutableMapOf)[key] = item
                            dirtyOboyKeys += key
                            dirtyProviderKeys
                                .getOrPut(TrackingProviderId.TRAKT, ::mutableSetOf) += key
                        }
                    }
                }
            }
            repeat(4) {
                launch(Dispatchers.Default) {
                    repeat(500) {
                        store.read { oboyItems, providerItems, dirtyOboyKeys, dirtyProviderKeys ->
                            val oboyKeys = oboyItems.keys.toSet()
                            assertEquals(oboyKeys, providerItems[TrackingProviderId.TRAKT].orEmpty().keys)
                            assertEquals(oboyKeys, dirtyOboyKeys)
                            assertEquals(oboyKeys, dirtyProviderKeys[TrackingProviderId.TRAKT].orEmpty())
                        }
                    }
                }
            }
        }

        store.read { oboyItems, providerItems, dirtyOboyKeys, dirtyProviderKeys ->
            assertEquals(2_000, oboyItems.size)
            assertEquals(oboyItems.keys, providerItems[TrackingProviderId.TRAKT].orEmpty().keys)
            assertEquals(oboyItems.keys, dirtyOboyKeys)
            assertEquals(oboyItems.keys, dirtyProviderKeys[TrackingProviderId.TRAKT])
        }
    }
}
