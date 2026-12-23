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

@Composable
internal actual fun rememberPictureInPictureLauncher(): (() -> Unit)? {
    val context = LocalContext.current
    val activity = remember(context) {
        var c: android.content.Context? = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    } ?: return null
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return null
    if (!activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return null
    return remember(activity) { { PlayerPictureInPictureManager.enterNow(activity); Unit } }
}
