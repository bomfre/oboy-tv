package tv.oboy.app.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One source in a priority list: an addon, a server or a provider. */
data class SourcePriorityRow(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val enabled: Boolean = true,
)

/**
 * A numbered list of sources, first = asked first. Each row has a switch (when [onToggle] is given)
 * and up/down buttons, which work with touch, a mouse and a TV remote alike.
 * Used for film/series search and details, playback sources and music addons.
 */
@Composable
fun SourcePriorityList(
    rows: List<SourcePriorityRow>,
    onMove: (key: String, delta: Int) -> Unit,
    modifier: Modifier = Modifier,
    onToggle: ((key: String, enabled: Boolean) -> Unit)? = null,
    emptyText: String = "Nothing installed yet.",
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (rows.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        rows.forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${index + 1}",
                    modifier = Modifier.width(28.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (row.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        row.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (row.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    row.subtitle?.let {
                        Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = { onMove(row.key, -1) }, enabled = index > 0) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up")
                }
                IconButton(onClick = { onMove(row.key, 1) }, enabled = index < rows.lastIndex) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down")
                }
                if (onToggle != null) {
                    Switch(checked = row.enabled, onCheckedChange = { onToggle(row.key, it) })
                }
            }
        }
    }
}

/** Moves [key] by [delta] places in [order], which lists every current key. */
fun movedInOrder(order: List<String>, key: String, delta: Int): List<String> {
    val i = order.indexOf(key).takeIf { it >= 0 } ?: return order
    val j = (i + delta).coerceIn(0, order.lastIndex)
    if (i == j) return order
    return order.toMutableList().apply { add(j, removeAt(i)) }
}

/** [keys] sorted by a saved [order]; keys the order doesn't know keep their place after the known ones. */
fun sortedBySavedOrder(keys: List<String>, order: List<String>): List<String> {
    if (order.isEmpty()) return keys
    val rank = order.withIndex().associate { it.value to it.index }
    return keys.withIndex().sortedBy { (i, k) -> rank[k] ?: (order.size + i) }.map { it.value }
}
