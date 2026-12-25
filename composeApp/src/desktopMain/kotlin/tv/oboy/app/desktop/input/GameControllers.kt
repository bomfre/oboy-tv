package tv.oboy.app.desktop.input

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tv.oboy.app.core.tv.DeviceMode
import java.awt.Component
import java.awt.KeyboardFocusManager
import java.awt.Window
import java.awt.event.KeyEvent
import java.util.concurrent.Executors
import kotlin.math.abs

internal enum class PadButton { UP, DOWN, LEFT, RIGHT, A, B, X, Y, LEFT_SHOULDER, RIGHT_SHOULDER, MENU }

/** One way to read the first connected game controller. Null when none is connected. */
internal fun interface PadReader {
    fun read(): Set<PadButton>?
}

/** Turns what is held down on a controller into key presses, with repeats for the arrows as on a keyboard. */
internal class PadKeys(private val firstRepeatMs: Long = 380L, private val repeatMs: Long = 95L) {
    data class Press(val button: PadButton, val down: Boolean)

    private var held: Set<PadButton> = emptySet()
    private var nextRepeat = 0L

    fun update(now: Set<PadButton>, atMs: Long): List<Press> {
        val out = mutableListOf<Press>()
        (held - now).forEach { out += Press(it, down = false) }
        val fresh = now - held
        fresh.forEach { out += Press(it, down = true) }
        if (fresh.any { it in ARROWS }) {
            nextRepeat = atMs + firstRepeatMs
        } else if (atMs >= nextRepeat) {
            now.firstOrNull { it in ARROWS }?.let {
                out += Press(it, down = true)
                nextRepeat = atMs + repeatMs
            }
        }
        held = now
        return out
    }

    private companion object {
        val ARROWS = setOf(PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT)
    }
}

/**
 * Game controllers in the TV interface on Windows and macOS. They act as the keyboard does: the D-pad and
 * left stick are the arrows, A is Enter and B is Escape. In the player the shoulder buttons change channel,
 * X opens subtitles, Y the audio list and Menu goes full screen.
 */
internal object GameControllers {
    private const val POLL_MS = 16L
    private const val LOOK_AGAIN_MS = 2_000L

    /** True while a controller's button is being passed on, to tell it from the same key on the keyboard. */
    var sending = false
        private set

    /** Reads the controllers until cancelled; keys go to [window] and the dialogs over it. Call on the UI thread. */
    suspend fun run(window: Window) {
        val reader = runCatching {
            when (DesktopHostOs.current) {
                DesktopHostOs.WINDOWS -> XInputReader.open()
                DesktopHostOs.MACOS -> MacPadReader.open()
                else -> null
            }
        }.getOrNull() ?: return
        // Looking for controllers can take a while on Windows, so never on the UI thread.
        val background: CoroutineDispatcher = Executors.newSingleThreadExecutor { Thread(it, "game-controllers").apply { isDaemon = true } }.asCoroutineDispatcher()
        val keys = PadKeys()
        while (true) {
            if (!DeviceMode.remoteOnDesktop) {
                delay(LOOK_AGAIN_MS)
                continue
            }
            val state = withContext(background) { runCatching { reader.read() }.getOrNull() }
            val focused = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusedWindow
            // A controller also reaches apps in the background; only the window in front may use it.
            val mine = focused != null && (focused === window || focused.owner === window)
            keys.update(if (mine) state.orEmpty() else emptySet(), System.currentTimeMillis()).forEach(::send)
            delay(if (state == null) LOOK_AGAIN_MS else POLL_MS)
        }
    }

    private fun send(press: PadKeys.Press) {
        val target = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: return
        val (code, char) = when (press.button) {
            PadButton.UP -> KeyEvent.VK_UP to KeyEvent.CHAR_UNDEFINED
            PadButton.DOWN -> KeyEvent.VK_DOWN to KeyEvent.CHAR_UNDEFINED
            PadButton.LEFT -> KeyEvent.VK_LEFT to KeyEvent.CHAR_UNDEFINED
            PadButton.RIGHT -> KeyEvent.VK_RIGHT to KeyEvent.CHAR_UNDEFINED
            PadButton.A -> KeyEvent.VK_ENTER to '\n'
            PadButton.B -> KeyEvent.VK_ESCAPE to '\u001b'
            PadButton.X -> KeyEvent.VK_S to 's'
            PadButton.Y -> KeyEvent.VK_A to 'a'
            PadButton.LEFT_SHOULDER -> KeyEvent.VK_PAGE_DOWN to KeyEvent.CHAR_UNDEFINED
            PadButton.RIGHT_SHOULDER -> KeyEvent.VK_PAGE_UP to KeyEvent.CHAR_UNDEFINED
            PadButton.MENU -> KeyEvent.VK_F11 to KeyEvent.CHAR_UNDEFINED
        }
        sending = true
        try {
            target.dispatchEvent(event(target, press.down, code, char))
        } finally {
            sending = false
        }
    }

    private fun event(target: Component, down: Boolean, code: Int, char: Char) =
        KeyEvent(target, if (down) KeyEvent.KEY_PRESSED else KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, code, char)
}

/** Half way out counts as pushed, on the axis it leans to most. */
internal fun stickDirection(x: Float, y: Float): PadButton? = when {
    maxOf(abs(x), abs(y)) < 0.5f -> null
    abs(x) > abs(y) -> if (x > 0) PadButton.RIGHT else PadButton.LEFT
    else -> if (y > 0) PadButton.UP else PadButton.DOWN
}

/** Xbox controllers, and others that present themselves as one, through Windows' own XInput. */
private class XInputReader(private val getState: Function) : PadReader {
    private val state = Memory(16)

    override fun read(): Set<PadButton>? {
        for (index in 0 until 4) {
            state.clear()
            if (getState.invokeInt(arrayOf<Any>(index, state)) != 0) continue
            val bits = state.getShort(4).toInt()
            return buildSet {
                BITS.forEach { (bit, button) -> if (bits and bit != 0) add(button) }
                stickDirection(state.getShort(8) / 32768f, state.getShort(10) / 32768f)?.let(::add)
            }
        }
        return null
    }

    companion object {
        private val BITS = mapOf(
            0x0001 to PadButton.UP, 0x0002 to PadButton.DOWN, 0x0004 to PadButton.LEFT, 0x0008 to PadButton.RIGHT,
            0x0010 to PadButton.MENU, 0x0100 to PadButton.LEFT_SHOULDER, 0x0200 to PadButton.RIGHT_SHOULDER,
            0x1000 to PadButton.A, 0x2000 to PadButton.B, 0x4000 to PadButton.X, 0x8000 to PadButton.Y,
        )

        fun open(): PadReader? = listOf("xinput1_4", "xinput1_3", "xinput9_1_0").firstNotNullOfOrNull { name ->
            runCatching { XInputReader(NativeLibrary.getInstance(name).getFunction("XInputGetState")) }.getOrNull()
        }
    }
}

/** Any controller macOS knows (Xbox, PlayStation, Switch Pro and others), through its GameController framework. */
private class MacPadReader(objc: NativeLibrary) : PadReader {
    private val sendMessage = objc.getFunction("objc_msgSend")
    private val getClass = objc.getFunction("objc_getClass")
    private val selector = objc.getFunction("sel_registerName")
    private val poolPush = objc.getFunction("objc_autoreleasePoolPush")
    private val poolPop = objc.getFunction("objc_autoreleasePoolPop")
    private val selectors = mutableMapOf<String, Pointer>()

    private fun sel(name: String): Pointer = selectors.getOrPut(name) { selector.invokePointer(arrayOf<Any>(name)) }
    private fun Pointer.get(name: String): Pointer? = sendMessage.invokePointer(arrayOf<Any>(this, sel(name)))
    private fun Pointer.has(name: String): Boolean =
        sendMessage.invokeInt(arrayOf<Any>(this, sel("respondsToSelector:"), sel(name))) and 0xff != 0
    private fun Pointer.pressed(button: String): Boolean {
        val input = if (has(button)) get(button) else null
        return input != null && sendMessage.invokeInt(arrayOf<Any>(input, sel("isPressed"))) and 0xff != 0
    }

    override fun read(): Set<PadButton>? {
        val pool = poolPush.invokePointer(emptyArray())
        try {
            val controllers = getClass.invokePointer(arrayOf<Any>("GCController"))?.get("controllers") ?: return null
            val pad = controllers.get("firstObject")?.takeIf { it.has("extendedGamepad") }?.get("extendedGamepad") ?: return null
            return buildSet {
                pad.get("dpad")?.let { addDirections(it) }
                pad.get("leftThumbstick")?.let { addDirections(it) }
                if (pad.pressed("buttonA")) add(PadButton.A)
                if (pad.pressed("buttonB")) add(PadButton.B)
                if (pad.pressed("buttonX")) add(PadButton.X)
                if (pad.pressed("buttonY")) add(PadButton.Y)
                if (pad.pressed("leftShoulder")) add(PadButton.LEFT_SHOULDER)
                if (pad.pressed("rightShoulder")) add(PadButton.RIGHT_SHOULDER)
                if (pad.pressed("buttonMenu")) add(PadButton.MENU)
            }
        } finally {
            poolPop.invokeVoid(arrayOf<Any?>(pool))
        }
    }

    private fun MutableSet<PadButton>.addDirections(pad: Pointer) {
        if (pad.pressed("up")) add(PadButton.UP)
        if (pad.pressed("down")) add(PadButton.DOWN)
        if (pad.pressed("left")) add(PadButton.LEFT)
        if (pad.pressed("right")) add(PadButton.RIGHT)
    }

    companion object {
        fun open(): PadReader? {
            NativeLibrary.getInstance("/System/Library/Frameworks/GameController.framework/GameController")
            return MacPadReader(NativeLibrary.getInstance("objc"))
        }
    }
}
