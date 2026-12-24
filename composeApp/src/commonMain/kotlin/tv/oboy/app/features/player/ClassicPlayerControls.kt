package tv.oboy.app.features.player

import tv.oboy.app.core.tv.roundIndication
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import tv.oboy.app.core.ui.controls.AlertDialog
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.features.servers.ServerStorage

/** Which player controls show: the modern ones, or the classic ones (round buttons, volume slider, clock). */
enum class PlayerStyle { MODERN, CLASSIC }

object PlayerStyleSettings {
    private const val KEY = "player.style"
    private val _style = MutableStateFlow<PlayerStyle?>(null)
    private var loaded = false

    /** The saved choice; with none, computers get the classic controls and phones and TVs the modern ones. */
    val style: StateFlow<PlayerStyle?> get() {
        ensureLoaded()
        return _style.asStateFlow()
    }

    fun resolve(saved: PlayerStyle?): PlayerStyle = saved ?: if (PlayerKeyBridge.desktop) PlayerStyle.CLASSIC else PlayerStyle.MODERN

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _style.value = runCatching { ServerStorage.read(KEY)?.let { saved ->
            // 1.1.1 saved these as OBOY / FREBOY.
            when (saved) {
                "OBOY" -> PlayerStyle.MODERN
                "FREBOY" -> PlayerStyle.CLASSIC
                else -> PlayerStyle.valueOf(saved)
            }
        } }.getOrNull()
    }

    fun set(style: PlayerStyle) {
        ensureLoaded()
        _style.value = style
        ServerStorage.write(KEY, style.name)
    }
}

private object PlayerVolumeMemory {
    var beforeMute: Float? = null
}

/** Mutes, or brings back the volume from before muting. */
internal fun PlayerScreenRuntime.toggleMute() {
    val controller = gestureController ?: return
    val current = controller.currentVolume() ?: return
    val level = if (current.isMuted || current.fraction <= 0.001f) {
        controller.setVolume(PlayerVolumeMemory.beforeMute?.takeIf { it > 0f } ?: 0.5f)
    } else {
        PlayerVolumeMemory.beforeMute = current.fraction
        controller.setVolume(0f)
    }
    level?.let(::showVolumeFeedback)
}

/** Mute button and volume slider, for the mouse. Also follows the keyboard and mouse wheel. */
@Composable
internal fun PlayerVolumeControl(
    controller: PlayerGestureController,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var level by remember { mutableFloatStateOf(controller.currentVolume()?.fraction ?: 1f) }
    LaunchedEffect(controller) {
        while (true) {
            controller.currentVolume()?.fraction?.let { level = it }
            delay(300)
        }
    }
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = when {
            level <= 0.001f -> Icons.Rounded.VolumeOff
            level < 0.5f -> Icons.Rounded.VolumeDown
            else -> Icons.Rounded.VolumeUp
        }
        Box(
            Modifier.size(36.dp).clip(CircleShape).clickable {
                onInteraction()
                val current = controller.currentVolume()
                if (current != null && current.fraction > 0.001f) {
                    PlayerVolumeMemory.beforeMute = current.fraction
                    controller.setVolume(0f)
                } else {
                    controller.setVolume(PlayerVolumeMemory.beforeMute?.takeIf { it > 0f } ?: 0.5f)
                }
                controller.currentVolume()?.fraction?.let { level = it }
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = if (level <= 0.001f) "Unmute" else "Mute", tint = Color.White)
        }
        Slider(
            value = level,
            onValueChange = {
                onInteraction()
                level = it
                controller.setVolume(it)
            },
            modifier = Modifier.width(120.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            ),
        )
        Text(
            "${(level * 100).toInt()}",
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier.width(28.dp).padding(start = 6.dp),
        )
    }
}

private val shortcutList = listOf(
    "Space / K" to "Play or pause",
    "← / →" to "Back or forward 10 s (Shift: 60 s)",
    "↑ / ↓" to "Volume up or down",
    "Ctrl + ↑ / ↓, Page Up / Down" to "Previous or next channel",
    "M" to "Mute",
    "Mouse wheel on the picture" to "Volume",
    "Double-click the picture, F or F11" to "Full screen",
    "P" to "Picture in picture",
    "A" to "Audio track",
    "S / C" to "Subtitles",
    "Z" to "Picture size",
    "[ / ]" to "Playback speed",
    "N" to "Next episode",
    "I" to "Stream info",
    "T" to "Sleep timer (Off, 15, 30, 60, 90, 120 min)",
    "H or ?" to "This list",
    "Esc" to "Leave full screen, then go back",
)

@Composable
internal fun KeyboardShortcutsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Keyboard shortcuts") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shortcutList.forEach { (keys, action) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(keys, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(action, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
    )
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    fun two(v: Long) = v.toString().padStart(2, '0')
    return if (h > 0) "$h:${two(m)}:${two(s)}" else "${two(m)}:${two(s)}"
}

@Composable
private fun ClassicClock() {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val t = kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
            text = "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
            delay(10_000)
        }
    }
    Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ClassicButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    big: Boolean = false,
    tint: Color = Color.White,
) {
    Box(
        modifier = Modifier
            .then(LocalPlayButtonFocus.current?.takeIf { big }?.let { Modifier.focusRequester(it) } ?: Modifier)
            .size(if (big) 66.dp else 48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(interactionSource = null, indication = roundIndication(), onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(if (big) 38.dp else 28.dp))
    }
}

/** The classic controls: title and clock on top, a row of round buttons and a volume slider below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerScreenRuntime.ClassicPlayerControls(
    displayedPositionMs: Long,
    modifier: Modifier = Modifier,
) {
    val isLive = activeVideoId?.startsWith("live:") == true
    val bump = {
        controlsVisible = true
        controlsActivityTick += 1
    }
    fun act(block: () -> Unit): () -> Unit = {
        block()
        bump()
    }
    val recording = tv.oboy.app.features.recordings.Recordings.active.collectAsStateWithLifecycle().value
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.25f).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))),
        )
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.45f).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))),
        )
        Column(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!tv.oboy.app.core.tv.DeviceMode.isTv) ClassicButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = {
                    flushWatchProgress()
                    args.onBack()
                })
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = when {
                        activeSeasonNumber != null && activeEpisodeNumber != null ->
                            "S$activeSeasonNumber E$activeEpisodeNumber" + (activeEpisodeTitle?.let { " · $it" } ?: "")
                        else -> activeStreamTitle?.takeIf { it.isNotBlank() && it != title }
                    }
                    if (sub != null) {
                        Text(sub, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                ClassicClock()
            }
            Spacer(Modifier.weight(1f))
            if (isLive) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "LIVE",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFE53935))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            } else {
                val duration = playbackSnapshot.durationMs
                var scrub by remember { mutableStateOf<Float?>(null) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatTime(displayedPositionMs), color = Color.White)
                    Slider(
                        value = scrub ?: if (duration > 0) displayedPositionMs.coerceIn(0, duration).toFloat() else 0f,
                        valueRange = 0f..(if (duration > 0) duration.toFloat() else 1f),
                        enabled = duration > 0,
                        onValueChange = {
                            bump()
                            scrub = it
                            isScrubbingTimeline = true
                            scrubbingPositionMs = it.toLong()
                        },
                        onValueChangeFinished = {
                            val target = scrub?.toLong()
                            scrub = null
                            if (target != null) {
                                finishTimelineScrub(target)
                                playerController?.seekTo(target)
                                scheduleProgressSyncAfterSeek()
                            }
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFFFF7043),
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                        ),
                    )
                    Text(formatTime(duration), color = Color.White)
                }
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val playing = playbackSnapshot.isPlaying
                if (isLive) {
                    ClassicButton(Icons.Rounded.KeyboardArrowUp, "Previous channel", act { tv.oboy.app.features.iptv.LiveTvPlayback.zap(-1) })
                    ClassicButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", act { togglePlayback() }, big = true)
                    ClassicButton(Icons.Rounded.KeyboardArrowDown, "Next channel", act { tv.oboy.app.features.iptv.LiveTvPlayback.zap(1) })
                } else {
                    ClassicButton(Icons.Rounded.Replay10, "Back 10 s", act { seekBy(-10_000L) })
                    ClassicButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", act { togglePlayback() }, big = true)
                    ClassicButton(Icons.Rounded.Forward10, "Forward 10 s", act { seekBy(10_000L) })
                }
                ClassicButton(Icons.Rounded.Audiotrack, "Audio", act {
                    refreshTracks()
                    showAudioModal = true
                })
                ClassicButton(Icons.Rounded.Subtitles, "Subtitles", act {
                    refreshTracks()
                    showSubtitleModal = true
                })
                if (!isLive) ClassicButton(Icons.Rounded.Speed, "Speed", act { cyclePlaybackSpeed() })
                ClassicButton(Icons.Rounded.AspectRatio, "Picture size", act { cycleResizeMode() })
                playerController?.playbackEngine?.switchTarget?.let { target ->
                    ClassicButton(Icons.Rounded.SwapHoriz, "Switch player (${target.label})", act { showSwitchEngineConfirm = true })
                }
                if (isLive) {
                    val isRec = recording != null
                    ClassicButton(
                        if (isRec) Icons.Rounded.StopCircle else Icons.Rounded.FiberManualRecord,
                        if (isRec) "Stop recording" else "Record",
                        act { toggleLiveRecording() },
                        tint = if (isRec) Color(0xFFE53935) else Color.White,
                    )
                }
                if (!isLive && activeVideoId != null) ClassicButton(Icons.Rounded.VideoLibrary, "Sources", act { openSourcesPanel() })
                if (nextEpisodeInfo?.hasAired == true) ClassicButton(Icons.Rounded.SkipNext, "Next episode", act { playNextEpisode() })
                (rememberPictureInPictureLauncher() ?: PlayerKeyBridge.togglePictureInPicture)?.let { pip ->
                    ClassicButton(Icons.Rounded.PictureInPictureAlt, "Picture in picture", act { pip() })
                }
                rememberCastLauncher()?.let { cast ->
                    ClassicButton(Icons.Rounded.Cast, "Cast or mirror", act { cast() })
                }
                val sleepEnds = SleepTimer.endsAtSec.collectAsStateWithLifecycle().value
                ClassicButton(
                    Icons.Rounded.Bedtime,
                    if (sleepEnds != null) "Sleep timer: ${SleepTimer.minutesLeft()} min left" else "Sleep timer",
                    act { SleepTimer.cycle() },
                    tint = if (sleepEnds != null) MaterialTheme.colorScheme.primary else Color.White,
                )
                ClassicButton(Icons.Rounded.Info, "Stream info", act { openStreamInfo() })
                if (PlayerKeyBridge.desktop) ClassicButton(Icons.Rounded.Keyboard, "Keyboard shortcuts", act { showShortcutsDialog = true })
                PlayerKeyBridge.toggleFullscreen?.let { full ->
                    ClassicButton(Icons.Rounded.Fullscreen, "Full screen", act { full() })
                }
                gestureController?.let { PlayerVolumeControl(it, onInteraction = bump) }
            }
        }
    }
}
