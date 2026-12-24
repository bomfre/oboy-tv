package tv.oboy.app.features.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.iptv.LiveGuide

/** Stops playback after a while, as in Freboy TV: each press steps Off, 15, 30, 60, 90, 120 minutes. */
object SleepTimer {
    private val steps = listOf(0, 15, 30, 60, 90, 120)
    private val _endsAtSec = MutableStateFlow<Long?>(null)
    val endsAtSec: StateFlow<Long?> = _endsAtSec.asStateFlow()

    fun minutesLeft(): Int? = _endsAtSec.value?.let { ((it - LiveGuide.nowSec()) / 60).toInt().coerceAtLeast(0) }

    fun cycle() {
        val left = minutesLeft()
        val next = steps.firstOrNull { it > (left ?: 0) + 1 } ?: 0
        if (next == 0) {
            _endsAtSec.value = null
            OboyToastController.show("Sleep timer off", 2000L)
        } else {
            _endsAtSec.value = LiveGuide.nowSec() + next * 60L
            OboyToastController.show("Playback stops in $next minutes", 2500L)
        }
    }

    fun clear() {
        _endsAtSec.value = null
    }
}
