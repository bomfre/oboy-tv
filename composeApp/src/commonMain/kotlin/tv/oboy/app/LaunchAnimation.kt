package tv.oboy.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.app_brand_name
import oboy.composeapp.generated.resources.launch_symbol
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.features.settings.AppIconOption

internal val LocalLaunchAnimationLoading = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

internal val LocalLaunchIcon = staticCompositionLocalOf { AppIconOption.ORIGINAL }

private const val WORDMARK = "OBOY TV"

/**
 * Oboy TV's opening: the icon drops in with a soft bounce while two signal rings
 * ripple out like a broadcast, then the name types itself in letter by letter.
 */
@Composable
internal fun LaunchAnimation(onFinished: () -> Unit) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val iconScale = remember { Animatable(0.4f) }
    val iconAlpha = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val letters = remember { Animatable(0f) }
    val tagline = remember { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        withFrameNanos { }
        coroutineScope {
            val a = async { iconAlpha.animateTo(1f, tween(220)) }
            val b = async { iconScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
            val c = async { delay(180); ring.animateTo(1f, tween(900, easing = LinearEasing)) }
            a.await(); b.await()
            letters.animateTo(WORDMARK.length.toFloat(), tween(520, easing = LinearEasing))
            tagline.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
            c.await()
        }
        delay(260)
        currentOnFinished()
    }

    val accent = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
            Canvas(Modifier.size(200.dp)) {
                val p = ring.value
                for (i in 0..1) {
                    val t = ((p - i * 0.35f) / 0.65f).coerceIn(0f, 1f)
                    if (t <= 0f || t >= 1f) continue
                    drawCircle(
                        brush = Brush.sweepGradient(listOf(Color(0xFF3DDCFF), Color(0xFFB04DFF), Color(0xFF3DDCFF))),
                        radius = size.minDimension * (0.3f + 0.22f * t),
                        alpha = (1f - t) * 0.8f,
                        style = Stroke(width = 4.dp.toPx() * (1f - t) + 1f),
                    )
                }
            }
            Image(
                painter = painterResource(Res.drawable.launch_symbol),
                contentDescription = stringResource(Res.string.app_brand_name),
                modifier = Modifier
                    .size(112.dp)
                    .graphicsLayer {
                        scaleX = iconScale.value; scaleY = iconScale.value; alpha = iconAlpha.value
                    }
                    .clip(RoundedCornerShape(26.dp)),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.Center) {
            WORDMARK.forEachIndexed { i, ch ->
                val t = (letters.value - i).coerceIn(0f, 1f)
                Text(
                    ch.toString(),
                    color = if (i >= 5) accent else MaterialTheme.colorScheme.onBackground,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                    modifier = Modifier.graphicsLayer {
                        alpha = t
                        translationY = (1f - t) * 18f
                    },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Live TV · Films · Series · Sports",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer { alpha = tagline.value },
        )
    }
}
