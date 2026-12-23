package tv.oboy.app.features.iptv

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberTextFileImporter(onResult: (Result<String>) -> Unit): () -> Unit =
    { onResult(Result.failure(UnsupportedOperationException("Importing files isn't available on this device yet."))) }
