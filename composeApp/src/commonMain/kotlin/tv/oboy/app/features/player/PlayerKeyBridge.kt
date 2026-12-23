package tv.oboy.app.features.player

import androidx.compose.ui.input.key.KeyEvent

/**
 * Keyboard shortcuts reach the player from the whole window on a computer, whichever button has focus.
 * The desktop window sets [toggleFullscreen] and [togglePictureInPicture]; the open player sets [handler].
 */
object PlayerKeyBridge {
    /** True while a text box in the player has the keyboard, so letters type instead of acting as shortcuts. */
    var textInputOpen = false
    var handler: ((KeyEvent) -> Boolean)? = null
    var toggleFullscreen: (() -> Unit)? = null
    var togglePictureInPicture: (() -> Unit)? = null
}
