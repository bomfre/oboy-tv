package tv.oboy.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.OboyLoadingIndicator
import tv.oboy.app.core.ui.OboyTokens
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.profiles.OboyProfile
import tv.oboy.app.features.profiles.ProfileBackgroundBackdrop
import tv.oboy.app.features.settings.AppBrandWordmark
import tv.oboy.app.features.settings.AppIconOption
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.app_brand_name
import org.jetbrains.compose.resources.stringResource

internal val launchWordmarkIcon = if (isIos) AppIconOption.ORIGINAL else null

@Composable
internal fun LaunchScreen(
    profile: OboyProfile?,
    backdropVisible: Boolean,
    showProfiles: Boolean,
    playIntro: Boolean,
    onIntroFinished: () -> Unit,
    onLoadingShown: () -> Unit,
    modifier: Modifier = Modifier,
    profiles: @Composable () -> Unit,
) {
    val contentTransition = updateTransition(showProfiles, label = "launch_screen")
    val currentOnLoadingShown by rememberUpdatedState(onLoadingShown)
    LaunchedEffect(contentTransition.currentState, contentTransition.isRunning) {
        if (!contentTransition.currentState && !contentTransition.isRunning) {
            withFrameNanos { }
            currentOnLoadingShown()
        }
    }
    Box(modifier = modifier) {
        AnimatedVisibility(
            visible = backdropVisible,
            enter = fadeIn(tween(OboyTokens.Motion.cinematicMillis)),
            exit = fadeOut(tween(OboyTokens.Motion.slowMillis)),
            modifier = Modifier.fillMaxSize(),
        ) {
            ProfileBackgroundBackdrop(
                profile = profile,
                modifier = Modifier.fillMaxSize(),
            )
        }
        contentTransition.AnimatedContent(
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fadeIn(tween(OboyTokens.Motion.slowMillis))
                    .togetherWith(fadeOut(tween(OboyTokens.Motion.fastMillis)))
            },
        ) { profilesVisible ->
            if (profilesVisible) {
                profiles()
            } else {
                LoadingContent(playIntro, onIntroFinished)
            }
        }
    }
}

@Composable
private fun LoadingContent(playIntro: Boolean, onIntroFinished: () -> Unit) {
    val initialLaunch = remember { playIntro }
    val wordmarkHeight = 49.dp
    val indicatorSize = OboyTokens.Space.s40
    val indicatorState = remember { MutableTransitionState(false) }
    indicatorState.targetState = !playIntro
    Box(
        modifier = Modifier.fillMaxSize().then(
            // Glass themes have a see-through background; the opening needs a solid one or Home shows through it.
            if (initialLaunch) {
                Modifier.background(
                    MaterialTheme.oboy.colors.background.let { if (it.alpha < 1f) androidx.compose.ui.graphics.Color(0xFF0E1117) else it },
                )
            } else Modifier,
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (initialLaunch) {
            LaunchAnimation(onFinished = onIntroFinished)
        } else {
            AppBrandWordmark(
                icon = launchWordmarkIcon,
                contentDescription = stringResource(Res.string.app_brand_name),
                modifier = Modifier.height(wordmarkHeight),
            )
        }
        AnimatedVisibility(
            visibleState = indicatorState,
            modifier = Modifier.offset(y = (wordmarkHeight + indicatorSize) / 2 + MaterialTheme.oboy.spacing.sectionGap),
            enter = fadeIn(
                tween(
                    durationMillis = OboyTokens.Motion.sheetEnterMillis,
                    delayMillis = OboyTokens.Motion.cinematicMillis,
                ),
            ),
        ) {
            OboyLoadingIndicator(size = indicatorSize)
        }
    }
}
