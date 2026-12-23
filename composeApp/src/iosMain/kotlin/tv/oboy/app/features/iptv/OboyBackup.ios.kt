package tv.oboy.app.features.iptv

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberTextFileSaver(onResult: (Result<Unit>) -> Unit): (fileName: String, text: String) -> Unit =
    { _, _ -> onResult(Result.failure(UnsupportedOperationException("Saving files isn't available on this device yet."))) }
