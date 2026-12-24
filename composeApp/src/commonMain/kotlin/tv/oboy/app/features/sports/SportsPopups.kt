package tv.oboy.app.features.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import tv.oboy.app.core.ui.controls.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

/** Shows kick-off and goal pop-ups for the teams you follow, over whatever is on screen. */
@Composable
fun SportsPopupHost() {
    LaunchedEffect(Unit) { SportsAlerts.run() }
    val popup by SportsAlerts.popup.collectAsState()
    var opened by remember { mutableStateOf<SportEvent?>(null) }
    val settings by SportsRepository.settings.collectAsState()
    val p = popup
    if (p != null) {
        LaunchedEffect(p.id) {
            delay(15_000)
            if (SportsAlerts.popup.value?.id == p.id) SportsAlerts.dismiss()
        }
        Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, 24), properties = PopupProperties(focusable = false)) {
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xF2141A2A))
                    .border(1.dp, if (p.goal) SportsAccent else Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(20.dp), tint = SportsAccent)
                    Spacer(Modifier.size(8.dp))
                    Text(p.title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                Text(p.text, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = SportsAlerts::dismiss) { Text("Dismiss") }
                    Spacer(Modifier.size(6.dp))
                    FilledTonalButton(onClick = { opened = p.event; SportsAlerts.dismiss() }) { Text("Watch") }
                }
            }
        }
    }
    opened?.let { e -> EventSheet(e, settings.hideScores, onDismiss = { opened = null }, onWatch = { opened = null }) }
}

/** Live scores of your teams' games, small, in a corner of the player. */
@Composable
fun SportsPlayerTicker() {
    val settings by SportsRepository.settings.collectAsState()
    val followed by SportsRepository.followed.collectAsState()
    if (!settings.scoresOverPlayer || settings.hideScores) return
    val live = followed.filter { it.state == MatchState.LIVE && it.headToHead }.take(3)
    if (live.isEmpty()) return
    Popup(alignment = Alignment.TopEnd, offset = IntOffset(-24, 24), properties = PopupProperties(focusable = false)) {
        Column(
            Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xCC000000)).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (e in live) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${e.home!!.abbr ?: e.home.short} ${e.home.score ?: 0}-${e.away!!.score ?: 0} ${e.away.abbr ?: e.away.short}",
                        color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    )
                    e.detail?.let {
                        Text("  $it", color = LiveRed, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
