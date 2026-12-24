package tv.oboy.app.features.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.core.ui.OboyTokens
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.servers.ServerConnection
import tv.oboy.app.features.servers.ServerFailure
import tv.oboy.app.features.servers.ServerProvider
import tv.oboy.app.features.servers.ServerProviders
import tv.oboy.app.features.servers.ServerRepository
import tv.oboy.app.features.servers.plex.PlexProvider
import tv.oboy.app.features.servers.silo.SiloProvider
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.emby_logo
import oboy.composeapp.generated.resources.jellyfin_logo
import oboy.composeapp.generated.resources.plex_add_description
import oboy.composeapp.generated.resources.plex_logo
import oboy.composeapp.generated.resources.servers_add_description
import oboy.composeapp.generated.resources.servers_empty
import oboy.composeapp.generated.resources.servers_section_add
import oboy.composeapp.generated.resources.servers_section_connected
import oboy.composeapp.generated.resources.silo_add_description
import oboy.composeapp.generated.resources.silo_logo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.mediaServersSettingsContent(
    isTablet: Boolean,
    onServerClick: () -> Unit,
) {
    item {
        val uiState by remember {
            ServerRepository.ensureLoaded()
            ServerRepository.uiState
        }.collectAsStateWithLifecycle()
        var signIn by remember { mutableStateOf<ServerSignInRequest?>(null) }
        fun open(connection: ServerConnection) {
            MediaServerSelection.connectionId = connection.id
            onServerClick()
        }

        SettingsSection(
            title = stringResource(Res.string.servers_section_connected),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                if (uiState.connections.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.servers_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.oboy.colors.textMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
                uiState.connections.forEachIndexed { index, connection ->
                    if (index > 0) SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = connection.name,
                        description = connection.statusText(uiState.failures[connection.id]),
                        icon = Icons.Rounded.Dns,
                        isTablet = isTablet,
                        onClick = { open(connection) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(OboyTokens.Space.s16))
        SettingsSection(
            title = stringResource(Res.string.servers_section_add),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                ServerProviders.registered.forEachIndexed { index, provider ->
                    if (index > 0) SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = provider.displayName,
                        description = provider.addDescription(),
                        icon = Icons.Rounded.Add,
                        iconPainter = provider.logo(),
                        isTablet = isTablet,
                        onClick = { signIn = ServerSignInRequest(provider) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(OboyTokens.Space.s16))
        SettingsSection(title = "TV guide (XMLTV)", isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                tv.oboy.app.features.iptv.XmltvSettingsCard(Modifier.padding(12.dp))
            }
        }

        Spacer(modifier = Modifier.height(OboyTokens.Space.s16))
        SettingsSection(title = "Live TV", isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                tv.oboy.app.features.iptv.LiveBehaviourSettings(Modifier.padding(12.dp))
                tv.oboy.app.features.iptv.NameTranslationSettings(Modifier.padding(12.dp))
            }
        }

        // On a TV or computer, typing logins with a remote is slow: offer the phone page by QR code.
        if (tv.oboy.app.core.tv.DeviceMode.isTv || tv.oboy.app.features.player.PlayerKeyBridge.desktop) {
            Spacer(modifier = Modifier.height(OboyTokens.Space.s16))
            SettingsSection(title = "Add from your phone", isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) {
                    tv.oboy.app.features.setup.PhoneSetupCard(Modifier.padding(12.dp))
                }
            }
        }

        signIn?.let { request ->
            ServerSignInSheet(
                request = request,
                onConnected = { connection ->
                    signIn = null
                    open(connection)
                },
                onDismiss = { signIn = null },
            )
        }
    }
}

@Composable
private fun ServerConnection.statusText(failure: ServerFailure?): String =
    listOfNotNull(identity(), status(failure)?.first).joinToString(" · ")

@Composable
private fun ServerProvider.logo(): Painter? = when (id) {
    "jellyfin" -> painterResource(Res.drawable.jellyfin_logo)
    "emby" -> painterResource(Res.drawable.emby_logo)
    PlexProvider.ID -> painterResource(Res.drawable.plex_logo)
    SiloProvider.ID -> painterResource(Res.drawable.silo_logo)
    else -> null
}

@Composable
private fun ServerProvider.addDescription(): String = when (id) {
    PlexProvider.ID -> stringResource(Res.string.plex_add_description)
    SiloProvider.ID -> stringResource(Res.string.silo_add_description)
    else -> stringResource(Res.string.servers_add_description, displayName)
}

