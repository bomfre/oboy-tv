package tv.oboy.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.TextAppearanceRepository
import tv.oboy.app.core.ui.TextContrast
import tv.oboy.app.core.ui.TextFont
import tv.oboy.app.core.ui.TextSizeChoice
import tv.oboy.app.core.ui.TextTint

/** Settings > Appearance > Text: size, brightness, colour and font for the whole app. */
@Composable
internal fun TextAppearanceSection(isTablet: Boolean) {
    val text by TextAppearanceRepository.state.collectAsState()
    SettingsSection(title = "TEXT", isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text("Easier to read? Pick a bigger size, more contrast, a colour or another font. It changes every screen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp))
                ChoiceRow("Size", TextSizeChoice.entries, text.size, { it.label }) { v -> TextAppearanceRepository.update { it.copy(size = v) } }
                ChoiceRow("Contrast", TextContrast.entries, text.contrast, { it.label }) { v -> TextAppearanceRepository.update { it.copy(contrast = v) } }
                ChoiceRow("Colour", TextTint.entries, text.tint, { it.label }, swatch = { Color(it.color ?: 0xFFFFFFFF) }) { v ->
                    TextAppearanceRepository.update { it.copy(tint = v) }
                }
                ChoiceRow("Font", TextFont.entries, text.font, { it.label }) { v -> TextAppearanceRepository.update { it.copy(font = v) } }
                Text("Sample: Live TV · 463 categories · Premier League 20:00",
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
                Text("Secondary text looks like this.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    swatch: ((T) -> Color)? = null,
    onPick: (T) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
    tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { o ->
            FilterChip(
                selected = o == selected,
                onClick = { onPick(o) },
                label = { Text(label(o)) },
                leadingIcon = swatch?.let { s -> { Box(Modifier.size(14.dp).clip(CircleShape).background(s(o))) } },
            )
        }
    }
}
