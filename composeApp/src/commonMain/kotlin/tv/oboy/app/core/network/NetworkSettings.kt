package tv.oboy.app.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.servers.ServerStorage

/** A public DNS-over-HTTPS service. [bootstrapIp] reaches it even when the network's own DNS can't. */
data class DnsProvider(val id: String, val name: String, val url: String, val bootstrapIp: String?, val note: String = "")

/** DNS and User-Agent choices from Settings > Advanced. */
object NetworkSettings {
    private const val KEY_DNS = "network.dns"
    private const val KEY_DNS_URL = "network.dns.custom"
    private const val KEY_UA = "network.useragent"

    val providers = listOf(
        DnsProvider("system", "System default", "", null, "Your network's own DNS"),
        DnsProvider("cloudflare", "Cloudflare", "https://cloudflare-dns.com/dns-query", "1.1.1.1", "Fast, no filtering"),
        DnsProvider("cloudflare-security", "Cloudflare (blocks malware)", "https://security.cloudflare-dns.com/dns-query", "1.1.1.2"),
        DnsProvider("cloudflare-family", "Cloudflare (family)", "https://family.cloudflare-dns.com/dns-query", "1.1.1.3", "Blocks malware and adult sites"),
        DnsProvider("google", "Google", "https://dns.google/dns-query", "8.8.8.8"),
        DnsProvider("quad9", "Quad9", "https://dns.quad9.net/dns-query", "9.9.9.9", "Blocks malicious sites"),
        DnsProvider("adguard", "AdGuard", "https://dns.adguard-dns.com/dns-query", "94.140.14.14", "Blocks ads and trackers"),
        DnsProvider("adguard-unfiltered", "AdGuard (no filtering)", "https://unfiltered.adguard-dns.com/dns-query", "94.140.14.140"),
        DnsProvider("adguard-family", "AdGuard (family)", "https://family.adguard-dns.com/dns-query", "94.140.14.15"),
        DnsProvider("opendns", "OpenDNS (Cisco)", "https://doh.opendns.com/dns-query", "208.67.222.222"),
        DnsProvider("mullvad", "Mullvad", "https://dns.mullvad.net/dns-query", "194.242.2.2", "No filtering, no logs"),
        DnsProvider("mullvad-adblock", "Mullvad (blocks ads)", "https://adblock.dns.mullvad.net/dns-query", "194.242.2.3"),
        DnsProvider("controld", "Control D", "https://freedns.controld.com/p0", "76.76.2.0"),
        DnsProvider("nextdns", "NextDNS", "https://dns.nextdns.io/dns-query", "45.90.28.0"),
        DnsProvider("dnssb", "DNS.SB", "https://doh.dns.sb/dns-query", "185.222.222.222"),
        DnsProvider("cleanbrowsing", "CleanBrowsing (family)", "https://doh.cleanbrowsing.org/doh/family-filter/", "185.228.168.168"),
        DnsProvider("alidns", "AliDNS", "https://dns.alidns.com/dns-query", "223.5.5.5"),
        DnsProvider("custom", "Custom DNS-over-HTTPS address", "", null),
    )

    private val _dnsId = MutableStateFlow(ServerStorage.read(KEY_DNS) ?: "system")
    val dnsId: StateFlow<String> = _dnsId.asStateFlow()
    private val _customDnsUrl = MutableStateFlow(ServerStorage.read(KEY_DNS_URL).orEmpty())
    val customDnsUrl: StateFlow<String> = _customDnsUrl.asStateFlow()
    private val _userAgent = MutableStateFlow(ServerStorage.read(KEY_UA).orEmpty())
    /** Empty means the app's own. */
    val userAgent: StateFlow<String> = _userAgent.asStateFlow()

    /** The chosen DNS service, or null for the system's. */
    val activeDns: DnsProvider?
        get() {
            val id = _dnsId.value
            if (id == "system") return null
            if (id == "custom") return _customDnsUrl.value.takeIf { it.startsWith("https://") }?.let { DnsProvider("custom", "Custom", it, null) }
            return providers.firstOrNull { it.id == id }
        }

    fun setDns(id: String, customUrl: String? = null) {
        _dnsId.value = id
        ServerStorage.write(KEY_DNS, id)
        if (customUrl != null) {
            _customDnsUrl.value = customUrl.trim()
            ServerStorage.write(KEY_DNS_URL, customUrl.trim())
        }
        dnsChanged?.invoke()
    }

    fun setUserAgent(value: String) {
        _userAgent.value = value.trim()
        ServerStorage.write(KEY_UA, value.trim())
    }

    /** Set by the platform so cached DNS answers are dropped when the choice changes. */
    var dnsChanged: (() -> Unit)? = null

    val userAgentPresets = listOf(
        "Default" to "",
        "VLC" to "VLC/3.0.21 LibVLC/3.0.21",
        "Chrome (Windows)" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        "Firefox" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0",
        "Safari (Mac)" to "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15",
        "Android phone" to "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
        "IPTV Smarters" to "IPTVSmartersPlayer",
        "TiviMate" to "TiviMate/5.1.6 (Android 12)",
        "Kodi" to "Kodi/21.1 (Linux; Android 12) Android/12 Sys_CPU/aarch64 App_Bitness/64 Version/21.1",
    )
}
