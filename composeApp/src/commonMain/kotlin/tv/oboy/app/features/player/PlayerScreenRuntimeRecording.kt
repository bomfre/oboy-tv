package tv.oboy.app.features.player

import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.recordings.RecordingStore
import tv.oboy.app.features.recordings.Recordings

/** Starts or stops copying the live channel that is playing into the recordings folder. */
internal fun PlayerScreenRuntime.toggleLiveRecording() {
    val controller = playerController ?: return
    val active = Recordings.active.value
    if (active != null) {
        controller.setStreamRecord(null)
        Recordings.stopped()
        OboyToastController.show("Recording saved to ${active.path.substringBeforeLast('/')}", 4000L)
        return
    }
    val path = runCatching { RecordingStore.newRecordingPath(title) }.getOrElse {
        OboyToastController.show("Couldn't open the recordings folder: ${it.message}", 4000L)
        return
    }
    if (!controller.setStreamRecord(path)) {
        val engine = controller.playbackEngine
        if (engine != null && engine != AndroidPlaybackEngine.Libmpv && engine.switchTarget == AndroidPlaybackEngine.Libmpv) {
            // Recording only works on libmpv: switch there and start recording once it plays.
            recordAfterEngineSwitch = true
            OboyToastController.show("Switching to the libmpv player to record…", 3000L)
            switchPlaybackEngine()
        } else {
            OboyToastController.show("Recording needs the libmpv player. Use the Switch player button, then record.", 4000L)
        }
        return
    }
    Recordings.started(title, path)
    OboyToastController.show("Recording $title", 2000L)
}

/** Called when the player closes, so a recording never runs on with no picture. */
internal fun PlayerScreenRuntime.stopLiveRecordingOnExit() {
    val active = Recordings.active.value ?: return
    playerController?.setStreamRecord(null)
    Recordings.stopped()
    OboyToastController.show("Recording saved: ${active.path.substringAfterLast('/')}", 3000L)
}
