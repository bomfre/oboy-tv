package tv.oboy.app.features.home.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import tv.oboy.app.core.format.formatReleaseDateForDisplay
import tv.oboy.app.core.ui.OboyPosterCard
import tv.oboy.app.core.ui.OboyPosterShape
import tv.oboy.app.core.ui.rememberPosterCardStyleUiState
import tv.oboy.app.features.home.MetaPreview
import tv.oboy.app.features.library.LocalLibraryMembershipLookup
import tv.oboy.app.features.home.PosterShape

@Composable
fun HomePosterCard(
    item: MetaPreview,
    modifier: Modifier = Modifier,
    useLandscapeBackdropMode: Boolean = false,
    isWatched: Boolean = false,
    isInLibrary: Boolean? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    showLandscapeOverlay: Boolean = true,
) {
    val posterCardStyle = rememberPosterCardStyleUiState()
    val isLandscapeMode = useLandscapeBackdropMode || posterCardStyle.catalogLandscapeModeEnabled
    val effectiveLandscapePoster = if (posterCardStyle.alwaysShowLandscapeClearlogo) null else item.landscapePoster
    val imageUrl = if (isLandscapeMode) {
        effectiveLandscapePoster ?: item.banner ?: item.poster
    } else item.poster
    val fallbackImageUrl = if (isLandscapeMode && !effectiveLandscapePoster.isNullOrBlank()) {
        // Landscape custom poster -> fall back to original backdrop, then portrait
        item.banner ?: item.rawPosterUrl
    } else {
        item.rawPosterUrl
    }

    OboyPosterCard(
        title = item.name,
        imageUrl = imageUrl,
        modifier = modifier,
        fallbackImageUrl = fallbackImageUrl,
        shape = if (isLandscapeMode) OboyPosterShape.Landscape else item.posterShape.toOboyPosterShape(),
        detailLine = if (isLandscapeMode || posterCardStyle.hideLabelsEnabled) null else item.releaseInfo?.let { formatReleaseDateForDisplay(it) },
        showTitleBelow = !posterCardStyle.hideLabelsEnabled,
        bottomLeftLogoUrl = if (isLandscapeMode && showLandscapeOverlay && effectiveLandscapePoster.isNullOrBlank()) item.logo else null,
        bottomLeftText = if (isLandscapeMode && showLandscapeOverlay && effectiveLandscapePoster.isNullOrBlank() && item.logo.isNullOrBlank() && !posterCardStyle.hideLabelsEnabled) item.name else null,
        isWatched = isWatched,
        isInLibrary = isInLibrary ?: LocalLibraryMembershipLookup.current.contains(item.id, item.type),
        onClick = onClick,
        onLongClick = onLongClick,
    )
}

private fun PosterShape.toOboyPosterShape(): OboyPosterShape =
    when (this) {
        PosterShape.Poster -> OboyPosterShape.Poster
        PosterShape.Square -> OboyPosterShape.Square
        PosterShape.Landscape -> OboyPosterShape.Landscape
    }
