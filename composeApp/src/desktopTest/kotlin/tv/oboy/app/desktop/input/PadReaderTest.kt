package tv.oboy.app.desktop.input

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PadReaderTest {
    /** Goes through the real Windows and macOS libraries, where a wrong call would take the whole app down. */
    @Test
    fun theSystemAnswersWhenNoControllerIsConnected() {
        val system = System.getProperty("os.name").lowercase()
        val reader = GameControllers.openReader()
        if ("windows" !in system && "mac" !in system) return assertNull(reader)
        assertNotNull(reader)
        repeat(20) { assertNull(reader.read()) }
    }
}
