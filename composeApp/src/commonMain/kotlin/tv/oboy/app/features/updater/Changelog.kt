package tv.oboy.app.features.updater

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.action_close
import oboy.composeapp.generated.resources.whats_new_title
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.core.tv.tvArrowsScroll
import tv.oboy.app.core.ui.DialogButton
import tv.oboy.app.core.ui.DialogButtons
import tv.oboy.app.core.ui.DialogSurface

internal sealed interface ChangelogLine {
    data class Version(val text: String) : ChangelogLine
    data class Heading(val text: String) : ChangelogLine
    data class Point(val text: String) : ChangelogLine
    data class Plain(val text: String) : ChangelogLine
}

/** The release page ends with which file to download; inside the app the right one is picked already. */
internal const val INSTALL_HEADING = "### Which file to install"

/** Reads the small part of Markdown that files/changelog.md and the release notes use. */
internal fun parseChangelog(text: String): List<ChangelogLine> =
    text.replace("\r", "").substringBefore(INSTALL_HEADING).lines().map(String::trim).filter(String::isNotEmpty).map { line ->
        val plain = line.trimStart('#', '-', '*', ' ').replace("**", "")
        when {
            line.startsWith("### ") -> ChangelogLine.Heading(plain)
            line.startsWith("#") -> ChangelogLine.Version(plain)
            line.startsWith("- ") || line.startsWith("* ") -> ChangelogLine.Point(plain)
            else -> ChangelogLine.Plain(plain)
        }
    }

/** A changelog that scrolls. */
@Composable
internal fun ChangelogText(text: String, scroll: ScrollState, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val colors = MaterialTheme.colorScheme
        val type = MaterialTheme.typography
        parseChangelog(text).forEach { line ->
            when (line) {
                is ChangelogLine.Version ->
                    Text(line.text, Modifier.padding(top = 10.dp), style = type.titleLarge, fontWeight = FontWeight.Bold, color = colors.onSurface)
                is ChangelogLine.Heading ->
                    Text(line.text, Modifier.padding(top = 4.dp), style = type.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.primary)
                is ChangelogLine.Point -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", style = type.bodyMedium, color = colors.onSurfaceVariant)
                    Text(line.text, style = type.bodyMedium, color = colors.onSurface)
                }
                is ChangelogLine.Plain -> Text(line.text, style = type.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** What each version added and fixed, from the file the release page is made from. */
@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    val text by produceState("") {
        value = runCatching { Res.readBytes("files/changelog.md").decodeToString() }.getOrDefault("")
    }
    val scroll = rememberScrollState()
    DialogSurface(onDismissRequest = onDismiss, title = stringResource(Res.string.whats_new_title)) {
        ChangelogText(text, scroll)
        DialogButtons(Modifier.tvArrowsScroll(scroll)) { DialogButton(text = stringResource(Res.string.action_close), onClick = onDismiss) }
    }
}
