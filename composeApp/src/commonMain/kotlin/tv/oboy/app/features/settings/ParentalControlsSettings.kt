package tv.oboy.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import tv.oboy.app.core.ui.controls.Button
import tv.oboy.app.core.ui.controls.Checkbox
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.controls.Dialog
import androidx.compose.ui.window.DialogProperties
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.iptv.IPTV_PROVIDER_IDS
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.parental.ParentalControls
import tv.oboy.app.features.servers.ServerRepository

/** Settings > Advanced > Parental controls. */
internal fun LazyListScope.parentalControlsItem(isTablet: Boolean) {
    item(key = "advanced_parental") {
        val settings by ParentalControls.settings.collectAsState()
        val unlocked by ParentalControls.unlocked.collectAsState()
        var open by remember { mutableStateOf(false) }
        SettingsSection(title = "Parental controls", isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = "Parental controls",
                    description = when {
                        !settings.enabled -> "Off. Hide sources, categories or channels behind a PIN."
                        unlocked -> "Unlocked for now. Locked items show until the app restarts."
                        else -> {
                            val n = settings.lockedSources.size + settings.lockedCategories.size + settings.lockedChannels.size
                            "On · $n item${if (n == 1) "" else "s"} hidden"
                        }
                    },
                    icon = Icons.Rounded.ChildCare,
                    isTablet = isTablet,
                    onClick = { open = true },
                )
            }
        }
        if (open) ParentalControlsDialog { open = false }
    }
}

@Composable
private fun ParentalControlsDialog(onDismiss: () -> Unit) {
    val settings by ParentalControls.settings.collectAsState()
    // Managing always needs the PIN, even when locked items are showing.
    var verified by remember { mutableStateOf(false) }
    var changingPin by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    Text("Parental controls", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                when {
                    !settings.enabled || changingPin -> PinSetup(
                        title = if (changingPin) "Choose a new PIN" else "Choose a PIN",
                        onDone = { pin -> ParentalControls.setPin(pin); verified = true; changingPin = false },
                    )
                    !verified -> PinEntry { pin ->
                        val ok = ParentalControls.checkPin(pin)
                        if (ok) verified = true
                        ok
                    }
                    else -> ManageLocks(onChangePin = { changingPin = true }, onTurnOff = { ParentalControls.turnOff(); onDismiss() })
                }
            }
        }
    }
}

@Composable
private fun PinSetup(title: String, onDone: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            "The PIN is asked to show locked content or change these settings. Use 4 to 8 digits.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PinField(pin, "PIN") { pin = it }
        PinField(again, "PIN again") { again = it }
        Button(onClick = { onDone(pin) }, enabled = pin.length in 4..8 && pin == again) { Text("Save PIN") }
    }
}

@Composable
private fun PinEntry(onSubmit: (String) -> Boolean) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Enter your PIN", style = MaterialTheme.typography.titleMedium)
        PinField(pin, "PIN") { pin = it; wrong = false }
        if (wrong) Text("That PIN isn't right.", color = MaterialTheme.colorScheme.error)
        Button(onClick = { wrong = !onSubmit(pin); if (wrong) pin = "" }, enabled = pin.length >= 4) { Text("Continue") }
    }
}

@Composable
private fun PinField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter(Char::isDigit).take(8)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ManageLocks(onChangePin: () -> Unit, onTurnOff: () -> Unit) {
    val settings by ParentalControls.settings.collectAsState()
    val unlocked by ParentalControls.unlocked.collectAsState()
    val servers by ServerRepository.uiState.collectAsState()
    val addons by AddonRepository.uiState.collectAsState()
    // Reading Live TV's state makes the channel lists below appear once they're loaded.
    @Suppress("UNUSED_VARIABLE") val live by LiveTvRepository.state.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { LiveTvRepository.refresh() }
    var expanded by remember { mutableStateOf<String?>(null) }
    var expandedGroup by remember { mutableStateOf<String?>(null) }
    val iptv = servers.connections.filter { it.providerId in IPTV_PROVIDER_IDS }
    val otherServers = servers.connections.filter { it.providerId !in IPTV_PROVIDER_IDS }

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (unlocked) {
                    Button(onClick = ParentalControls::lockAgain) {
                        Icon(Icons.Rounded.Lock, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Hide locked items now")
                    }
                } else {
                    UnlockButton()
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onChangePin) { Text("Change PIN") }
                TextButton(onClick = onTurnOff) { Text("Turn off parental controls", color = MaterialTheme.colorScheme.error) }
            }
            Text(
                "Tick what to hide. Hidden sources, categories and channels disappear from Home, Live TV, search and the source list.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        if (iptv.isNotEmpty()) item { SectionLabel("IPTV accounts") }
        iptv.forEach { c ->
            item(key = "src:" + c.id) {
                LockRow(
                    title = c.name, subtitle = c.providerId.uppercase(), checked = c.id in settings.lockedSources,
                    onToggle = { ParentalControls.toggleSource(c.id) },
                    expandable = true, expanded = expanded == c.id,
                    onExpand = { expanded = if (expanded == c.id) null else c.id; expandedGroup = null },
                )
            }
            if (expanded == c.id && c.id !in settings.lockedSources) {
                val channels = LiveTvRepository.allChannels(c.id)
                if (channels.isEmpty()) {
                    item(key = "empty:" + c.id) {
                        Text(
                            "Open Live TV once so this account's channels are loaded, then come back to lock single categories or channels.",
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 40.dp, bottom = 8.dp),
                        )
                    }
                }
                val groups = channels.groupBy { it.group }
                groups.forEach { (group, list) ->
                    val gKey = c.id + "|" + group
                    item(key = "grp:$gKey") {
                        LockRow(
                            title = group, subtitle = "${list.size} channels",
                            checked = gKey in settings.lockedCategories,
                            onToggle = { ParentalControls.toggleCategory(c.id, group) },
                            indent = 1, expandable = true, expanded = expandedGroup == gKey,
                            onExpand = { expandedGroup = if (expandedGroup == gKey) null else gKey },
                        )
                    }
                    if (expandedGroup == gKey && gKey !in settings.lockedCategories) {
                        items(list.distinctBy { LiveTvRepository.favouriteKey(it) }, key = { "ch:$gKey|" + LiveTvRepository.favouriteKey(it) }) { ch ->
                            val key = LiveTvRepository.favouriteKey(ch)
                            LockRow(
                                title = ch.name, subtitle = null, checked = key in settings.lockedChannels,
                                onToggle = { ParentalControls.toggleChannel(key) }, indent = 2,
                            )
                        }
                    }
                }
            }
        }
        if (otherServers.isNotEmpty()) item { SectionLabel("Servers") }
        items(otherServers, key = { "srv:" + it.id }) { c ->
            LockRow(c.name, c.providerId, c.id in settings.lockedSources, { ParentalControls.toggleSource(c.id) })
        }
        if (addons.addons.isNotEmpty()) item { SectionLabel("Addons") }
        items(addons.addons, key = { "add:" + it.manifestUrl }) { a ->
            LockRow(a.displayTitle, null, a.manifestUrl in settings.lockedSources, { ParentalControls.toggleSource(a.manifestUrl) })
        }
    }
}

@Composable
private fun UnlockButton() {
    var asking by remember { mutableStateOf(false) }
    Button(onClick = { asking = true }) {
        Icon(Icons.Rounded.LockOpen, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Show until restart")
    }
    if (asking) {
        Dialog(onDismissRequest = { asking = false }) {
            Box(Modifier.background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)) {
                PinEntry { pin -> ParentalControls.unlock(pin).also { if (it) asking = false } }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun LockRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onToggle: () -> Unit,
    indent: Int = 0,
    expandable: Boolean = false,
    expanded: Boolean = false,
    onExpand: () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = (indent * 24).dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (expandable && !checked) {
            IconButton(onClick = onExpand) {
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (expanded) "Hide" else "Choose inside")
            }
        }
    }
}
