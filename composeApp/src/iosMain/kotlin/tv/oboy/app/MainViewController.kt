package tv.oboy.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import tv.oboy.app.core.ui.LocalFold
import tv.oboy.app.core.ui.LocalVerticalBarPadding
import tv.oboy.app.core.ui.LocalVerticalBarWidth
import tv.oboy.app.features.autosync.AutoSyncPreferencesIos
import platform.UIKit.UIColor
import platform.UIKit.UIViewController

private val oboyBackgroundColor = UIColor(red = 0.051, green = 0.051, blue = 0.051, alpha = 1.0)

/** The whole app in one Compose screen; Swift puts the system tab bar on top of it. */
@Suppress("unused")
fun MainViewController(verticalBar: VerticalBar, hinge: Hinge): UIViewController =
    oboyComposeViewController(verticalBar, hinge) { App() }

private fun oboyComposeViewController(
    verticalBar: VerticalBar,
    hinge: Hinge,
    content: @androidx.compose.runtime.Composable () -> Unit,
): UIViewController {
    AutoSyncPreferencesIos.initialize()
    return ComposeUIViewController(
        configure = { onFocusBehavior = OnFocusBehavior.DoNothing },
        content = {
            CompositionLocalProvider(
                LocalVerticalBarPadding provides verticalBar.padding,
                LocalVerticalBarWidth provides verticalBar.width,
                LocalFold provides hinge.fold,
                content = content,
            )
        },
    ).apply {
        view.backgroundColor = oboyBackgroundColor
    }
}
