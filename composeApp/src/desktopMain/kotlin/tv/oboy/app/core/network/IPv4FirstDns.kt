package tv.oboy.app.core.network

import okhttp3.Dns
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/**
 * Reorders DNS results to prefer IPv4 first. This helps avoid broken IPv6 routes
 * on some emulator and network setups.
 *
 * When the phone's own DNS can't find a name (some networks block subtitle and sports hosts),
 * it asks a public DNS-over-HTTPS resolver instead, reached by IP address.
 */
class IPv4FirstDns(private val delegate: Dns = Dns.SYSTEM) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = try {
            delegate.lookup(hostname)
        } catch (e: UnknownHostException) {
            DohFallback.lookup(hostname) ?: throw e
        }
        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
    }
}

internal object DohFallback {
    private val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val resolvers = listOf(
        "https://1.1.1.1/dns-query?type=A&name=",
        "https://8.8.8.8/resolve?type=A&name=",
    )

    fun lookup(hostname: String): List<InetAddress>? {
        if (hostname.isBlank() || hostname.all { it.isDigit() || it == '.' || it == ':' }) return null
        if (!hostname.contains('.') || listOf(".invalid", ".local", ".lan", ".home", ".internal", "localhost").any { hostname.endsWith(it) }) return null
        cache[hostname]?.let { (until, list) -> if (System.currentTimeMillis() < until) return list }
        for (resolver in resolvers) {
            val found = runCatching { query(resolver + URLEncoder.encode(hostname, "UTF-8"), hostname) }.getOrNull()
            if (!found.isNullOrEmpty()) {
                cache[hostname] = System.currentTimeMillis() + 10 * 60_000L to found
                return found
            }
        }
        return null
    }

    private fun query(url: String, hostname: String): List<InetAddress> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 5_000
        conn.setRequestProperty("Accept", "application/dns-json")
        try {
            if (conn.responseCode != 200) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val ipv4 = Regex(""""data"\s*:\s*"(\d{1,3}(?:\.\d{1,3}){3})"""")
            return ipv4.findAll(body).mapNotNull { m ->
                runCatching { InetAddress.getByAddress(hostname, InetAddress.getByName(m.groupValues[1]).address) }.getOrNull()
            }.toList()
        } finally {
            conn.disconnect()
        }
    }
}
