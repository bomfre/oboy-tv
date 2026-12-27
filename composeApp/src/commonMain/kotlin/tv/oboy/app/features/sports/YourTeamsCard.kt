package tv.oboy.app.features.sports

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.tv.tvFocusRing

private val CardShape = RoundedCornerShape(22.dp)
private val PitchGreen = Brush.linearGradient(listOf(Color(0xFF17402A), Color(0xFF1D5C35), Color(0xFF10281B)))

/** The closed "Your teams" card on Home. Pressing it drops down, or folds away, your teams' games. */
@Composable
internal fun YourTeamsCard(summary: String, open: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "yourTeamsArrow")
    Row(
        modifier.fillMaxWidth()
            .tvFocusRing(source, CardShape)
            .clip(CardShape)
            .background(PitchGreen)
            .drawBehind { drawPitch() }
            // On a TV the ring around the card is the highlight.
            .clickable(source, if (DeviceMode.isTv) null else LocalIndication.current, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (open) "Open" else "Closed" }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Your teams", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(
                summary, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD6E9DC),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(28.dp).rotate(turn), tint = Color.White)
    }
}

/** Mown stripes and faint pitch markings. */
private fun DrawScope.drawPitch() {
    val stripe = size.width / 6
    for (i in 0 until 6 step 2) {
        drawRect(Color.White.copy(alpha = 0.03f), Offset(stripe * i, 0f), Size(stripe, size.height))
    }
    val line = Color.White.copy(alpha = 0.10f)
    val width = 2.dp.toPx()
    val halfway = size.width * 0.78f
    val box = 40.dp.toPx()
    drawLine(line, Offset(halfway, 0f), Offset(halfway, size.height), width)
    drawCircle(line, size.height * 0.34f, Offset(halfway, size.height / 2), style = Stroke(width))
    drawRect(line, Offset(size.width - box, size.height * 0.22f), Size(box, size.height * 0.56f), style = Stroke(width))
}

/** The card's second line: your teams' next game, or why there is none. */
internal fun yourTeamsSummary(next: SportEvent?, loading: Boolean, today: LocalDate, zone: TimeZone = TimeZone.currentSystemDefault()): String {
    if (next == null) return if (loading) "Loading your teams' games…" else "No more games coming up"
    val game = if (next.headToHead) "${next.home!!.short} vs ${next.away!!.short}" else next.name
    val date = Instant.fromEpochSeconds(next.startSec).toLocalDateTime(zone)
    val weekday = date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    val day = when ((date.date.toEpochDays() - today.toEpochDays()).toInt()) {
        0 -> "today"
        1 -> "tomorrow"
        in 2..6 -> weekday
        else -> "$weekday ${date.date.toString().takeLast(2).trimStart('0')}"
    }
    val time = "${date.hour.toString().padStart(2, '0')}:${date.minute.toString().padStart(2, '0')}"
    return "Next: $game, $day $time"
}
