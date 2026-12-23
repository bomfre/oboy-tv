package tv.oboy.app.features.player

import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberCastLauncher(): (() -> Unit)? {
    val context = LocalContext.current
    return remember(context) {
        {
            val intents = listOf(
                Intent(Settings.ACTION_CAST_SETTINGS),
                Intent("android.settings.WIFI_DISPLAY_SETTINGS"),
                Intent(Settings.ACTION_DISPLAY_SETTINGS),
            )
            for (intent in intents) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) break
            }
        }
    }
}
