package tv.oboy.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.network.NetworkSettings
import tv.oboy.app.core.ui.DialogButton
import tv.oboy.app.core.ui.DialogButtonStyle
import tv.oboy.app.core.ui.DialogButtons
import tv.oboy.app.core.ui.DialogOption
import tv.oboy.app.core.ui.DialogSurface

/** Settings > Advanced > Network: the DNS service and the User-Agent the app sends. */
internal fun LazyListScope.networkSettingsItem(isTablet: Boolean) {
    item(key = "advanced_network") {
        val dnsId by NetworkSettings.dnsId.collectAsState()
        val customUrl by NetworkSettings.customDnsUrl.collectAsState()
        val userAgent by NetworkSettings.userAgent.collectAsState()
        var dnsDialog by remember { mutableStateOf(false) }
        var uaDialog by remember { mutableStateOf(false) }
        SettingsSection(title = "Network", isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = "DNS provider",
                    description = NetworkSettings.providers.firstOrNull { it.id == dnsId }?.name
                        ?.let { if (dnsId == "custom") customUrl.ifBlank { it } else it } ?: "System default",
                    icon = Icons.Rounded.Public,
                    isTablet = isTablet,
                    onClick = { dnsDialog = true },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = "Custom User-Agent",
                    description = NetworkSettings.userAgentPresets.firstOrNull { it.second == userAgent && it.second.isNotEmpty() }?.first
                        ?: userAgent.ifBlank { "Default" },
                    icon = Icons.Rounded.Language,
                    isTablet = isTablet,
                    onClick = { uaDialog = true },
                )
            }
        }
        if (dnsDialog) DnsDialog(dnsId, customUrl) { dnsDialog = false }
        if (uaDialog) UserAgentDialog(userAgent) { uaDialog = false }
    }
}

@Composable
private fun DnsDialog(current: String, customUrl: String, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(customUrl) }
    var picked by remember { mutableStateOf(current) }
    DialogSurface(onDismissRequest = onDismiss, title = "DNS provider") {
        Text(
            "Looks up addresses through a private DNS-over-HTTPS service instead of your network's. " +
                "It can help when a provider, subtitle or sports site is blocked. It covers the app's own requests and the ExoPlayer engine.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NetworkSettings.providers.forEach { p ->
                DialogOption(
                    text = p.name,
                    description = p.note.ifBlank { null },
                    selected = picked == p.id,
                    onClick = {
                        picked = p.id
                        if (p.id != "custom") {
                            NetworkSettings.setDns(p.id)
                            onDismiss()
                        }
                    },
                )
            }
            if (picked == "custom") {
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text("https://…/dns-query") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        DialogButtons {
            DialogButton(text = "Cancel", onClick = onDismiss)
            if (picked == "custom") {
                DialogButton(
                    text = "Save",
                    style = DialogButtonStyle.Primary,
                    enabled = custom.trim().startsWith("https://"),
                    onClick = { NetworkSettings.setDns("custom", custom); onDismiss() },
                )
            }
        }
    }
}

@Composable
private fun UserAgentDialog(current: String, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    DialogSurface(onDismissRequest = onDismiss, title = "Custom User-Agent") {
        Text(
            "The name the app gives itself to servers and IPTV providers. Some providers only answer certain players. " +
                "A User-Agent set on a single IPTV source still wins for that source.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NetworkSettings.userAgentPresets.forEach { (name, value) ->
                DialogOption(text = name, selected = text == value, onClick = { text = value })
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Or type your own") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        DialogButtons {
            DialogButton(text = "Cancel", onClick = onDismiss)
            DialogButton(
                text = "Save",
                style = DialogButtonStyle.Primary,
                onClick = { NetworkSettings.setUserAgent(text); onDismiss() },
            )
        }
    }
}
