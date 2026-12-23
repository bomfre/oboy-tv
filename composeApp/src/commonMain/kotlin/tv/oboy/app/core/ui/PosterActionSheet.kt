package tv.oboy.app.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.episode_cd_rewatched
import oboy.composeapp.generated.resources.cd_in_library
import oboy.composeapp.generated.resources.episodes_cd_watched
import org.jetbrains.compose.resources.stringResource

@Composable
fun OboyWatchedBadge(
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.oboy
    val palette = MaterialTheme.themePalette
    Box(
        modifier = modifier
            .size(OboyTokens.Icon.md)
            .clip(tokens.shapes.avatar)
            .background(palette.accentBrush()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = stringResource(Res.string.episodes_cd_watched),
            tint = palette.onSecondary,
            modifier = Modifier.size(OboyTokens.Icon.xs),
        )
    }
}

@Composable
fun OboyLibraryBadge(
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.oboy
    val palette = MaterialTheme.themePalette
    Box(
        modifier = modifier
            .size(OboyTokens.Icon.md)
            .clip(tokens.shapes.avatar)
            .background(palette.accentBrush()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Bookmark,
            contentDescription = stringResource(Res.string.cd_in_library),
            tint = palette.onSecondary,
            modifier = Modifier.size(OboyTokens.Icon.xs),
        )
    }
}

@Composable
fun OboyAnimatedWatchedBadge(
    isVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        OboyWatchedBadge()
    }
}

@Composable
fun OboyRewatchBadge(
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.oboy
    val palette = MaterialTheme.themePalette
    Box(
        modifier = modifier
            .size(OboyTokens.Icon.md)
            .clip(tokens.shapes.avatar)
            .background(palette.accentBrush()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = stringResource(Res.string.episode_cd_rewatched),
            tint = palette.onSecondary,
            modifier = Modifier.size(OboyTokens.Icon.xs + 2.dp),
        )
    }
}

/**
 * The watched marker of an episode, with the rewatch marker beside it when the running session has
 * covered this exact episode.
 */
@Composable
fun OboyAnimatedEpisodeWatchedBadges(
    isWatched: Boolean,
    isRewatched: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = isWatched && isRewatched,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            OboyRewatchBadge()
        }
        OboyAnimatedWatchedBadge(isVisible = isWatched)
    }
}

@Composable
fun BoxScope.OboyPosterWatchedOverlay(
    isWatched: Boolean,
    modifier: Modifier = Modifier,
    padding: Dp = OboyTokens.Space.s6,
    isInLibrary: Boolean = false,
) {
    OboyAnimatedWatchedBadge(
        isVisible = isWatched,
        modifier = modifier
            .align(Alignment.TopEnd)
            .padding(padding),
    )
    AnimatedVisibility(
        visible = isInLibrary && !isWatched,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
            .align(Alignment.TopEnd)
            .padding(padding),
    ) {
        OboyLibraryBadge()
    }
}
