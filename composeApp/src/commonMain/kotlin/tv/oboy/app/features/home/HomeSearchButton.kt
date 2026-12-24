package tv.oboy.app.features.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.compose_nav_search
import oboy.composeapp.generated.resources.sidebar_search
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.core.ui.OboyTokens
import tv.oboy.app.core.ui.accentBrush
import tv.oboy.app.core.ui.gradientMask
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.core.ui.oboyPlatformExtraTopPadding
import tv.oboy.app.core.ui.themePalette

/** Opens Search. [floating] is the one in the upper right corner of Home, over the banner. */
@Composable
internal fun HomeSearchButton(onClick: () -> Unit, modifier: Modifier = Modifier, floating: Boolean = true) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val colors = MaterialTheme.oboy.colors
    Box(
        modifier
            .then(if (floating) Modifier.padding(top = statusBar + oboyPlatformExtraTopPadding + 22.dp, end = 16.dp) else Modifier)
            .size(width = if (floating) 52.dp else 40.dp, height = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            // Over the banner it looks like the selected tab: the theme's accent on a dark base that stays readable.
            .then(if (floating) Modifier.background(Color(0xFF14181C).copy(alpha = 0.72f)) else Modifier)
            .background(if (floating) colors.accent.copy(alpha = OboyTokens.Opacity.selected) else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(Res.drawable.sidebar_search),
            contentDescription = stringResource(Res.string.compose_nav_search),
            tint = if (floating) Color.White else colors.textPrimary,
            modifier = Modifier.size(if (floating) 26.dp else 24.dp)
                .then(if (floating) Modifier.gradientMask(MaterialTheme.themePalette.accentBrush()) else Modifier),
        )
    }
}
