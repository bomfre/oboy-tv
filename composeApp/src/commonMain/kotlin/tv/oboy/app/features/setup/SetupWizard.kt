package tv.oboy.app.features.setup

import tv.oboy.app.core.tv.roundIndication
import androidx.compose.foundation.layout.fillMaxHeight
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.tv.DeviceMode
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Person
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.CircularProgressIndicator
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import tv.oboy.app.core.ui.controls.OutlinedTextField
import tv.oboy.app.core.ui.controls.RadioButton
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.controls.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import tv.oboy.app.core.auth.AuthRepository
import tv.oboy.app.core.auth.isAnonymous
import tv.oboy.app.features.auth.AccountSignIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.core.platform.OboyFiles
import tv.oboy.app.core.platform.rememberImagePicker
import tv.oboy.app.features.addons.AddAddonResult
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.iptv.OboyBackup
import tv.oboy.app.features.iptv.rememberTextFileImporter
import tv.oboy.app.features.player.AudioLanguageOption
import tv.oboy.app.features.player.AvailableLanguageOptions
import tv.oboy.app.features.player.PlayerSettingsRepository
import tv.oboy.app.features.player.SubtitleLanguageOption
import tv.oboy.app.features.profiles.ProfileRepository
import tv.oboy.app.features.servers.ServerProviders
import tv.oboy.app.features.servers.ServerRepository
import tv.oboy.app.features.servers.ServerStorage
import tv.oboy.app.features.settings.AppLanguage
import tv.oboy.app.features.settings.FoldersSection
import tv.oboy.app.features.settings.ThemeSettingsRepository
import tv.oboy.app.features.sports.HomeStyle
import tv.oboy.app.features.sports.SportsRepository
import tv.oboy.app.isIos

/** The first-start setup: shown once, before Home, on a new install. */
object SetupWizard {
    private const val KEY = "setup.done"
    val visible = MutableStateFlow(false)

    /** Shows the wizard on a fresh install. People who already have sources skip it. */
    fun checkOnStart() {
        if (ServerStorage.read(KEY) == "1") return
        if (ServerRepository.uiState.value.connections.isNotEmpty() || ServerRepository.enabledConnections().isNotEmpty()) {
            finish(); return
        }
        visible.value = true
    }

    fun finish() {
        ServerStorage.write(KEY, "1")
        visible.value = false
    }

    /** Your account says setup was finished on another device. */
    fun closeIfDone() { if (ServerStorage.read(KEY) == "1") visible.value = false }

    /** Settings can run it again. */
    fun open() { visible.value = true }
}

private enum class Step(val title: String) {
    Welcome("Welcome"), Profile("Your profile"), Look("Home screen"), Languages("Languages"),
    Folders("Folders"), Source("Your first source"), Done("All set"),
}

@Composable
fun SetupWizardHost() {
    LaunchedEffect(Unit) { SetupWizard.checkOnStart() }
    val visible by SetupWizard.visible.collectAsState()
    if (!visible) return
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        SetupWizardScreen()
    }
}

@Composable
private fun SetupWizardScreen() {
    var step by remember { mutableStateOf(Step.Welcome) }
    // An iPhone has no folders to choose from.
    val steps = remember { Step.entries.filter { !isIos || it != Step.Folders } }
    fun next() { step = steps.getOrElse(steps.indexOf(step) + 1) { Step.Done } }
    fun back() { step = steps.getOrElse(steps.indexOf(step) - 1) { Step.Welcome } }
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        PlatformBackHandler(enabled = step != Step.Welcome) { back() }
        Column(Modifier.widthIn(max = if (DeviceMode.isTv) 860.dp else 640.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
            if (step != Step.Welcome) {
                LinearProgressIndicator(
                    progress = { steps.indexOf(step) / (steps.size - 1f) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
                Text(step.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(step) { s ->
                    if (DeviceMode.isTv && s == Step.Source) {
                        // Beside each other: scrolling through the boxes must not push the QR code off the screen.
                        TvSourceStep()
                        return@AnimatedContent
                    }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (DeviceMode.isTv) 6.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (s) {
                            Step.Welcome -> WelcomeStep(onSetUp = ::next, onPhone = { step = Step.Source })
                            Step.Profile -> ProfileStep()
                            Step.Look -> LookStep()
                            Step.Languages -> LanguagesStep()
                            Step.Folders -> FoldersStep()
                            Step.Source -> SourceStep()
                            Step.Done -> DoneStep()
                        }
                    }
                }
            }
            if (step != Step.Welcome) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (step != Step.Done) TextButton(onClick = ::back) { Text("Back") }
                    Spacer(Modifier.weight(1f))
                    when (step) {
                        Step.Done -> Button(onClick = SetupWizard::finish) { Text("Start watching") }
                        Step.Source -> {
                            TextButton(onClick = ::next) { Text("Skip") }
                            Button(onClick = ::next) { Text("Next") }
                        }
                        else -> Button(onClick = ::next) { Text("Next") }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep(onSetUp: () -> Unit, onPhone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberTextFileImporter { picked ->
        picked.onFailure { status = it.message ?: "Couldn't read the file." }
        picked.onSuccess { text ->
            busy = true
            status = "Restoring your backup…"
            scope.launch {
                runCatching { OboyBackup.restore(text) }.fold(
                    onSuccess = { r ->
                        busy = false
                        status = "Restored ${r.sources} source${if (r.sources == 1) "" else "s"}" +
                            (if (r.addons > 0) " and ${r.addons} addon${if (r.addons == 1) "" else "s"}" else "") + "."
                        SetupWizard.finish()
                    },
                    onFailure = { busy = false; status = it.message ?: "Restore failed." },
                )
            }
        }
    }
    Spacer(Modifier.height(32.dp))
    Text("Welcome to Oboy TV", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    Text(
        "Let's get the app ready: your profile, how Home looks, languages, where downloads and recordings go, and your first playlist or addon. " +
            "Each step can be changed later in Settings.",
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(16.dp))
    Button(onClick = onSetUp, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Set up Oboy TV") }
    if (DeviceMode.isTv) {
        OutlinedButton(onClick = onPhone, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Add playlists and logins from your phone (QR code)")
        }
    }
    val account by AuthRepository.state.collectAsState()
    if (AccountSignIn.isAvailable && account.isAnonymous) {
        OutlinedButton(onClick = AccountSignIn::open, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Sign in to your account")
        }
    }
    OutlinedButton(onClick = { picker() }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Text("Restore from a backup file")
    }
    Text(
        "Have an Oboy TV or Freboy TV backup? Restoring brings back your sources, logins, addons, lists and choices, and skips the rest of setup.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (busy) CircularProgressIndicator()
    status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    TextButton(onClick = SetupWizard::finish) { Text("Skip setup") }
}

@Composable
private fun ProfileStep() {
    val scope = rememberCoroutineScope()
    val state by ProfileRepository.state.collectAsState()
    val active = state.profiles.firstOrNull { it.profileIndex == ProfileRepository.activeProfileId } ?: state.profiles.firstOrNull()
    var name by remember(active?.profileIndex) { mutableStateOf(active?.name.orEmpty()) }
    var avatar by remember(active?.profileIndex) { mutableStateOf(active?.avatarUrl) }
    var extra by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf<String?>(null) }
    val pickImage = rememberImagePicker { bytes ->
        if (bytes != null) {
            avatar = runCatching { OboyFiles.writeAppFile("avatars", "setup_${bytes.size}.img", bytes) }.getOrNull() ?: avatar
        }
    }
    fun save() {
        val p = active ?: return
        scope.launch {
            runCatching {
                ProfileRepository.updateProfile(
                    profileIndex = p.profileIndex, name = name.trim().ifBlank { p.name }, avatarColorHex = p.avatarColorHex,
                    avatarId = if (avatar != p.avatarUrl) null else p.avatarId, avatarUrl = avatar,
                    profileBackgroundId = p.profileBackgroundId, profileBackgroundUrl = p.profileBackgroundUrl,
                    usesPrimaryAddons = p.usesPrimaryAddons,
                )
            }
            saved = "Saved."
        }
    }
    Text("Name your profile and pick a picture from this device.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(interactionSource = null, indication = roundIndication()) { pickImage() },
            contentAlignment = Alignment.Center,
        ) {
            if (avatar != null) AsyncImage(avatar, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Rounded.Person, null, Modifier.size(40.dp))
        }
        OutlinedButton(onClick = { pickImage() }) { Text("Choose picture") }
    }
    OutlinedTextField(name, { name = it }, label = { Text("Profile name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Button(onClick = ::save, enabled = active != null) { Text("Save profile") }
    saved?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    Spacer(Modifier.height(8.dp))
    Text("Add a profile for someone else (optional)", style = MaterialTheme.typography.titleSmall)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(extra, { extra = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(onClick = {
            val n = extra.trim()
            if (n.isEmpty()) return@Button
            scope.launch {
                runCatching { ProfileRepository.createProfile(name = n, avatarColorHex = "#7E57C2") }
                saved = "Added $n."
                extra = ""
            }
        }) { Text("Add") }
    }
}

@Composable
private fun LookStep() {
    val style by SportsRepository.homeStyle.collectAsState()
    Text("Choose how Home looks. You can switch later in Settings > Home screen.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    HomeStyle.entries.forEach { option ->
        ChoiceCard(option.label, option.description, style == option) { SportsRepository.setHomeStyle(option) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguagesStep() {
    val settings by PlayerSettingsRepository.uiState.collectAsState()
    val appLanguage by ThemeSettingsRepository.selectedAppLanguage.collectAsState()
    var picking by remember { mutableStateOf<String?>(null) }
    val common = listOf("en", "es", "fr", "de", "it", "pt", "ar", "am", "tr", "ru", "hi", "zh", "ja")
    val labels = AvailableLanguageOptions.associate { it.code to it.labelRes }

    @Composable
    fun label(code: String): String = when (code) {
        AudioLanguageOption.DEVICE, SubtitleLanguageOption.DEVICE -> "Same as this device"
        AudioLanguageOption.ORIGINAL -> "Original language"
        AudioLanguageOption.DEFAULT -> "The stream's default"
        SubtitleLanguageOption.NONE -> "No subtitles"
        SubtitleLanguageOption.FORCED -> "Only forced subtitles"
        else -> labels[code]?.let { stringResource(it) } ?: code
    }

    Text("App language", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(AppLanguage.DEVICE, AppLanguage.ENGLISH, AppLanguage.SPANISH, AppLanguage.FRENCH, AppLanguage.GERMAN,
            AppLanguage.ARABIC, AppLanguage.PORTUGUESE, AppLanguage.TURKISH).forEach { l ->
            FilterChip(appLanguage == l, { ThemeSettingsRepository.setAppLanguage(l) }, label = { Text(stringResource(l.labelRes)) })
        }
        FilterChip(false, { picking = "app" }, label = { Text("More…") })
    }
    Text("Preferred audio", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(AudioLanguageOption.DEVICE, AudioLanguageOption.ORIGINAL) + common).forEach { c ->
            FilterChip(settings.preferredAudioLanguage == c, { PlayerSettingsRepository.setPreferredAudioLanguage(c) }, label = { Text(label(c)) })
        }
        FilterChip(false, { picking = "audio" }, label = { Text("More…") })
    }
    Text("Preferred subtitles", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(SubtitleLanguageOption.NONE, SubtitleLanguageOption.DEVICE, SubtitleLanguageOption.FORCED) + common).forEach { c ->
            FilterChip(settings.preferredSubtitleLanguage == c, { PlayerSettingsRepository.setPreferredSubtitleLanguage(c) }, label = { Text(label(c)) })
        }
        FilterChip(false, { picking = "subs" }, label = { Text("More…") })
    }
    picking?.let { which ->
        Dialog(onDismissRequest = { picking = null }) {
            Column(
                Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp)).padding(16.dp)
                    .heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
            ) {
                if (which == "app") {
                    AppLanguage.entries.forEach { l ->
                        Text(stringResource(l.labelRes), Modifier.fillMaxWidth().clickable { ThemeSettingsRepository.setAppLanguage(l); picking = null }.padding(12.dp))
                    }
                } else {
                    AvailableLanguageOptions.forEach { o ->
                        Text(stringResource(o.labelRes), Modifier.fillMaxWidth().clickable {
                            if (which == "audio") PlayerSettingsRepository.setPreferredAudioLanguage(o.code)
                            else PlayerSettingsRepository.setPreferredSubtitleLanguage(o.code)
                            picking = null
                        }.padding(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun FoldersStep() {
    Text(
        "Choose where downloads and live recordings are saved. Leave them as they are to keep them inside the app.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FoldersSection()
}

/** On a TV: the QR code always in full on the left, the boxes to type in on the right. */
@Composable
private fun TvSourceStep() {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        PhoneSetupCard(Modifier.weight(0.42f).fillMaxHeight(), stacked = true)
        Column(
            Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Or type it here with the remote", style = MaterialTheme.typography.titleMedium)
            SourceStep()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceStep() {
    val scope = rememberCoroutineScope()
    val servers by ServerRepository.uiState.collectAsState()
    val providers = ServerProviders.registered.filter { it.signInFields != null }
    var kind by remember { mutableStateOf("xtream") }
    var address by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    if (!DeviceMode.isTv) {
        Text(
            "Add the playlist or account you watch with. Oboy TV comes with no channels of its own.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (tv.oboy.app.features.player.PlayerKeyBridge.desktop && !DeviceMode.isTv) {
        PhoneSetupCard(Modifier.fillMaxWidth())
        Text("Or type them here:", style = MaterialTheme.typography.titleSmall)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        providers.forEach { p ->
            FilterChip(kind == p.id, { kind = p.id; message = null }, label = { Text(p.displayName) })
        }
        FilterChip(kind == "addon", { kind = "addon"; message = null }, label = { Text("Addon link") })
    }
    if (kind == "addon") {
        OutlinedTextField(address, { address = it }, label = { Text("Addon address (manifest.json)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    } else {
        val fields = providers.first { it.id == kind }.signInFields!!
        OutlinedTextField(address, { address = it }, label = { Text(fields.address) }, placeholder = { Text(fields.addressHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        fields.username?.let { OutlinedTextField(user, { user = it }, label = { Text(it) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        fields.password?.let {
            OutlinedTextField(
                pass, { pass = it }, label = { Text(it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (fields.passwordSecret) PasswordVisualTransformation() else VisualTransformation.None,
            )
        }
    }
    Button(
        enabled = !busy && address.isNotBlank(),
        onClick = {
            busy = true
            message = "Connecting…"
            scope.launch {
                message = if (kind == "addon") {
                    when (val r = runCatching { AddonRepository.addAddon(address.trim()) }.getOrElse { AddAddonResult.Error(it.message ?: "failed") }) {
                        is AddAddonResult.Error -> "Couldn't add it: ${r.message}"
                        is AddAddonResult.TrackingConsentRequired -> {
                            runCatching { AddonRepository.installWithTrackingConsent(r.manifest) }
                            "Addon added."
                        }
                        else -> "Addon added."
                    }
                } else {
                    runCatching {
                        ServerRepository.connect(providers.first { it.id == kind }, address.trim(), user.trim(), pass)
                    }.fold(
                        onSuccess = { c -> LiveTvRepository.refresh(force = true); "Added ${c.name}. Its channels load in the background." },
                        onFailure = { "Couldn't sign in: ${it.message ?: "check the details and try again"}" },
                    )
                }
                if (message?.startsWith("Added") == true || message == "Addon added.") { address = ""; user = ""; pass = "" }
                busy = false
            }
        },
    ) { Text("Add") }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    message?.let { Text(it, color = if (it.startsWith("Couldn't")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
    if (servers.connections.isNotEmpty()) {
        Text("Added", style = MaterialTheme.typography.titleSmall)
        servers.connections.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("${c.name} · ${ServerRepository.sourceLabel(c)}")
            }
        }
    }
}

@Composable
private fun DoneStep() {
    Spacer(Modifier.height(24.dp))
    Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
    Text("Oboy TV is ready", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(
        "You can add more sources in Settings > Servers, follow your teams in Sports, and run this setup again from Settings > Backup & storage.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ChoiceCard(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(20.dp),
            )
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RadioButton(selected = selected, onClick = if (DeviceMode.isTv) null else onClick)
    }
}
