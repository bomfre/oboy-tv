package tv.oboy.app.core.ui

/** Set by the window, so that closing from inside the app is the same as closing the window. */
var desktopExit: (() -> Unit)? = null

actual fun platformExitApp() {
    desktopExit?.invoke()
}
