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
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.core.ui.oboyPlatformExtraTopPadding

/** Opens Search. [floating] is the one in the upper right corner of Home, over the banner. */
@Composable
internal fun HomeSearchButton(onClick: () -> Unit, modifier: Modifier = Modifier, floating: Boolean = true) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        modifier
            .then(if (floating) Modifier.padding(top = statusBar + oboyPlatformExtraTopPadding + 22.dp, end = 16.dp) else Modifier)
            .size(width = if (floating) 52.dp else 40.dp, height = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (floating) Color(0xFF26313A).copy(alpha = 0.82f) else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(Res.drawable.sidebar_search),
            contentDescription = stringResource(Res.string.compose_nav_search),
            tint = if (floating) Color.White else MaterialTheme.oboy.colors.textPrimary,
            modifier = Modifier.size(24.dp),
        )
    }
}
