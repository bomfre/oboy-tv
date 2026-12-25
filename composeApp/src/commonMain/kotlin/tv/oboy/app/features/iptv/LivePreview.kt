package tv.oboy.app.features.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tv.oboy.app.core.ui.LocalScreenActive
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.multiview.Multiview
import tv.oboy.app.features.sports.SportsOverlay
import tv.oboy.app.features.player.AndroidPlaybackEngine
import tv.oboy.app.features.player.PlatformPlayerSurface
import tv.oboy.app.features.player.PlayerEngineController
import tv.oboy.app.features.player.PlayerResizeMode

/** Gives the preview's connection back before the full player asks for it: many playlists allow only one. */
internal object LivePreviewGate {
    var handedOver by mutableStateOf(false)
        private set

    /** Stops every preview, then runs [open]. */
    suspend fun release(wasPlaying: Boolean, open: () -> Unit) {
        handedOver = true
        if (wasPlaying) delay(RELEASE_MS)
        open()
        // The page is covered by the player by now; if the channel never opened, previews come back.
        delay(RESUME_MS)
        handedOver = false
    }

    fun resume() { handedOver = false }

    private const val RELEASE_MS = 250L
    private const val RESUME_MS = 6_000L
}

/**
 * A small window playing [channel] once the highlight has rested on it for [waitMs]. With [enabled] off, or
 * while something covers the page, it shows the channel's logo and uses no connection.
 */
@Composable
internal fun LivePreview(
    channel: LiveChannel?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    sound: Boolean = false,
    waitMs: Long = 1_100L,
    /** For the Sports page, which lies over the page it was opened from. */
    onSports: Boolean = false,
    onPlaying: (Boolean) -> Unit = {},
) {
    val covered by Multiview.open.collectAsState()
    val sports by SportsOverlay.page.collectAsState()
    val mayPlay = enabled && LocalScreenActive.current && !covered && (onSports || sports == null) && !LivePreviewGate.handedOver
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B0D12)),
        contentAlignment = Alignment.Center,
    ) {
        if (channel == null) return@Box
        ChannelLogo(channel, Modifier.fillMaxWidth(0.42f).fillMaxHeight(0.42f))
        if (!mayPlay) {
            LaunchedEffect(Unit) { onPlaying(false) }
            return@Box
        }
        key(channel.id) {
            var link by remember { mutableStateOf<Pair<String, Map<String, String>>?>(null) }
            var controller by remember { mutableStateOf<PlayerEngineController?>(null) }
            var loading by remember { mutableStateOf(true) }
            var failed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                onPlaying(false)
                delay(waitMs)
                link = runCatching { LiveTvRepository.resolve(channel) }.getOrNull()
                if (link == null) failed = true else onPlaying(true)
            }
            LaunchedEffect(controller, sound) { controller?.setMuted(!sound) }
            val ready = link
            if (ready != null && !failed) {
                PlatformPlayerSurface(
                    sourceUrl = ready.first,
                    sourceHeaders = ready.second,
                    streamType = "live",
                    modifier = Modifier.fillMaxSize(),
                    playWhenReady = true,
                    resizeMode = PlayerResizeMode.Fit,
                    playbackEngine = AndroidPlaybackEngine.ExoPlayer,
                    onControllerReady = { c -> controller = c; c.setMuted(!sound) },
                    onSnapshot = { s -> loading = s.isLoading },
                    onError = { e -> if (e != null) failed = true },
                )
                if (loading) CircularProgressIndicator(Modifier.size(24.dp), color = MaterialTheme.oboy.colors.accent, strokeWidth = 2.dp)
            }
        }
    }
}
