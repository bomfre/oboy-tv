package tv.oboy.app.features.setup

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import tv.oboy.app.features.addons.AddAddonResult
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.servers.ServerProviders
import tv.oboy.app.features.servers.ServerRepository
import kotlin.random.Random

/** QR code modules, row by row (true = dark), or null where the platform can't make one. */
expect fun qrMatrix(text: String): Array<BooleanArray>?

/** A small web server on the home network, running while the phone setup is open. */
interface LanServerHandle {
    /** Address a phone on the same Wi-Fi opens, like http://192.168.1.20:41234 */
    val baseUrl: String
    fun stop()
}

/**
 * Starts the server, or returns null where it can't run (no Wi-Fi or wired network, or a platform
 * without it). [handler] gets the method, the path and the posted form, and returns the page.
 */
expect fun startLanServer(handler: suspend (method: String, path: String, form: Map<String, String>) -> String?): LanServerHandle?

/**
 * Setting up from a phone: the TV shows a QR code with a one-time address on the home network.
 * The phone's page adds playlists, accounts and addons straight into the TV, so nobody has to
 * type logins with the remote. The address holds a random key and only works while this
 * screen is open.
 */
object PhoneSetup {
    val lastMessage = MutableStateFlow<String?>(null)

    private fun newToken(): String {
        val chars = "abcdefghijkmnpqrstuvwxyz23456789"
        return (1..22).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    fun start(): Pair<LanServerHandle, String>? {
        val token = newToken()
        val server = startLanServer { method, path, form ->
            if (path.trimEnd('/') != "/$token") return@startLanServer null
            if (method == "POST") page(token, submit(form)) else page(token, null)
        } ?: return null
        return server to "${server.baseUrl}/$token"
    }

    private suspend fun submit(form: Map<String, String>): String {
        val kind = form["kind"].orEmpty()
        val address = form["address"].orEmpty().trim()
        if (address.isEmpty()) return "Please fill in the address."
        val message = if (kind == "addon") {
            when (val r = runCatching { AddonRepository.addAddon(address) }.getOrElse { AddAddonResult.Error(it.message ?: "failed") }) {
                is AddAddonResult.Error -> "Couldn't add the addon: ${r.message}"
                is AddAddonResult.TrackingConsentRequired -> {
                    runCatching { AddonRepository.installWithTrackingConsent(r.manifest) }
                    "Addon added to your TV."
                }
                else -> "Addon added to your TV."
            }
        } else {
            val provider = ServerProviders.registered.firstOrNull { it.id == kind && it.signInFields != null }
                ?: return "Pick what kind of source this is."
            runCatching {
                ServerRepository.connect(provider, address, form["username"].orEmpty().trim(), form["password"].orEmpty())
            }.fold(
                onSuccess = { c ->
                    LiveTvRepository.refresh(force = true)
                    "Added ${c.name} to your TV. Its channels load in the background."
                },
                onFailure = { "Couldn't sign in: ${it.message ?: "check the details and try again"}" },
            )
        }
        lastMessage.value = message
        return message
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun page(token: String, message: String?): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        append("<title>Oboy TV setup</title><style>")
        append("body{font-family:system-ui,sans-serif;background:#0d0f14;color:#eee;margin:0;padding:20px;max-width:560px;margin:auto}")
        append("h1{font-size:22px}h2{font-size:17px;margin:0 0 10px}")
        append("details{background:#1a1d25;border-radius:14px;padding:14px 16px;margin:12px 0}summary{font-weight:700;font-size:17px;cursor:pointer}")
        append("label{display:block;font-size:14px;color:#aab;margin:12px 0 4px}")
        append("input{width:100%;box-sizing:border-box;padding:12px;border-radius:10px;border:1px solid #333;background:#0d0f14;color:#fff;font-size:16px}")
        append("button{margin-top:16px;width:100%;padding:14px;border:0;border-radius:12px;background:#4f7cff;color:#fff;font-size:17px;font-weight:700}")
        append(".msg{background:#173a26;padding:12px 14px;border-radius:12px}.err{background:#4a1d1d}p{color:#aab}")
        append("</style></head><body><h1>Oboy TV setup</h1>")
        append("<p>Add your playlists and accounts here. They go straight to your TV. Keep the setup screen open on the TV while you do this.</p>")
        if (message != null) {
            val err = message.startsWith("Couldn't") || message.startsWith("Please") || message.startsWith("Pick")
            append("<div class=\"msg${if (err) " err" else ""}\">${esc(message)}</div>")
        }
        ServerProviders.registered.filter { it.signInFields != null }.forEachIndexed { i, p ->
            val f = p.signInFields!!
            append("<details${if (i == 0) " open" else ""}><summary>${esc(p.displayName)}</summary>")
            append("<form method=\"post\" action=\"/$token\"><input type=\"hidden\" name=\"kind\" value=\"${esc(p.id)}\">")
            append("<label>${esc(f.address)}</label><input name=\"address\" placeholder=\"${esc(f.addressHint)}\" autocapitalize=\"off\" autocorrect=\"off\" required>")
            f.username?.let { append("<label>${esc(it)}</label><input name=\"username\" autocapitalize=\"off\" autocorrect=\"off\">") }
            f.password?.let {
                append("<label>${esc(it)}</label><input name=\"password\" type=\"${if (f.passwordSecret) "password" else "text"}\" autocapitalize=\"off\" autocorrect=\"off\">")
            }
            append("<button type=\"submit\">Add to TV</button></form></details>")
        }
        append("<details><summary>Addon link</summary><form method=\"post\" action=\"/$token\"><input type=\"hidden\" name=\"kind\" value=\"addon\">")
        append("<label>Addon address (manifest.json)</label><input name=\"address\" autocapitalize=\"off\" autocorrect=\"off\" required>")
        append("<button type=\"submit\">Add to TV</button></form></details>")
        append("<p>This page only works on your home network, and only while the TV shows the QR code.</p></body></html>")
    }
}

/**
 * The QR code card for the TV: scan it, then add playlists and logins on the phone.
 * [stacked] puts the code above the text, for a narrow column.
 */
@Composable
fun PhoneSetupCard(modifier: Modifier = Modifier, stacked: Boolean = false) {
    val started = remember { PhoneSetup.start() }
    DisposableEffect(started) { onDispose { started?.first?.stop() } }
    val message by PhoneSetup.lastMessage.collectAsState()
    val url = started?.second
    Surface(modifier = modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        if (stacked) {
            Column(
                Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                QrCode(url, 176.dp)
                PhoneSetupText(url, message, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                QrCode(url, 148.dp)
                PhoneSetupText(url, message)
            }
        }
    }
}

@Composable
private fun QrCode(url: String?, size: Dp) {
    val matrix = remember(url) { url?.let { qrMatrix(it) } } ?: return
    Box(Modifier.size(size + 20.dp).clip(RoundedCornerShape(8.dp)).background(Color.White).padding(10.dp)) {
        Canvas(Modifier.size(size)) {
            val cell = this.size.width / matrix.size
            matrix.forEachIndexed { y, row ->
                row.forEachIndexed { x, dark ->
                    if (dark) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                }
            }
        }
    }
}

@Composable
private fun PhoneSetupText(url: String?, message: String?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Set up from your phone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (url == null) {
            Text("Connect the TV to Wi-Fi or a network cable to use your phone for this.")
        } else {
            Text("Scan the code with your phone's camera, or open this address on a phone on the same Wi-Fi:")
            Text(url, fontWeight = FontWeight.Bold)
            Text(
                "Add your playlists and accounts on the phone and they appear here, with no typing on the remote.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        message?.let {
            Text(it, color = if (it.startsWith("Couldn't")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
    }
}
