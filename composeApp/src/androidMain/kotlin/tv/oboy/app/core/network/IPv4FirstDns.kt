package tv.oboy.app.core.network

import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Reorders DNS results to prefer IPv4 first. This helps avoid broken IPv6 routes
 * on some emulator and network setups.
 *
 * With a DNS service chosen in Settings > Advanced, names are looked up there (over HTTPS).
 * Otherwise the system's DNS is used, and when it can't find a name (some networks block
 * subtitle and sports hosts) a public DNS-over-HTTPS resolver is asked instead.
 */
class IPv4FirstDns(private val delegate: Dns = Dns.SYSTEM) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val provider = NetworkSettings.activeDns
        val addresses = if (provider != null && DohFallback.usable(hostname) && !DohClient.isProviderHost(hostname)) {
            DohClient.lookup(provider, hostname) ?: runCatching { delegate.lookup(hostname) }.getOrNull()
                ?: throw UnknownHostException(hostname)
        } else {
            try {
                delegate.lookup(hostname)
            } catch (e: UnknownHostException) {
                DohFallback.lookup(hostname) ?: throw e
            }
        }
        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
    }
}

/** DNS-over-HTTPS in the standard wire format, which every public service answers. */
internal object DohClient {
    private val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()

    init {
        NetworkSettings.dnsChanged = { cache.clear() }
    }

    fun isProviderHost(hostname: String): Boolean =
        NetworkSettings.providers.any { runCatching { URL(it.url).host }.getOrNull() == hostname } ||
            runCatching { URL(NetworkSettings.customDnsUrl.value).host }.getOrNull() == hostname

    private val clients = ConcurrentHashMap<String, OkHttpClient>()

    private fun client(provider: DnsProvider): OkHttpClient = clients.getOrPut(provider.url) {
        val host = URL(provider.url).host
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .dns { name ->
                // The service's own name: try the network's DNS, then its known address.
                runCatching { Dns.SYSTEM.lookup(name) }.getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: provider.bootstrapIp?.takeIf { name == host }?.let { listOf(InetAddress.getByName(it)) }
                    ?: DohFallback.lookup(name)
                    ?: throw UnknownHostException(name)
            }
            .build()
    }

    fun lookup(provider: DnsProvider, hostname: String): List<InetAddress>? {
        val key = provider.url + "|" + hostname
        cache[key]?.let { (until, list) -> if (System.currentTimeMillis() < until) return list }
        return runCatching {
            val request = Request.Builder()
                .url(provider.url)
                .header("Accept", "application/dns-message")
                .post(query(hostname).toRequestBody("application/dns-message".toMediaType()))
                .build()
            client(provider).newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val (ttl, ips) = parse(response.body?.bytes() ?: return@use null)
                if (ips.isEmpty()) return@use null
                val list = ips.map { InetAddress.getByAddress(hostname, it) }
                cache[key] = System.currentTimeMillis() + ttl.coerceIn(60, 3600) * 1000L to list
                list
            }
        }.getOrNull()
    }

    private fun query(hostname: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        hostname.trimEnd('.').split('.').forEach { label ->
            val bytes = label.toByteArray(Charsets.UTF_8)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(byteArrayOf(0, 0, 1, 0, 1))
        return out.toByteArray()
    }

    /** The IPv4 addresses in the answer, and the shortest time they may be kept. */
    private fun parse(b: ByteArray): Pair<Long, List<ByteArray>> {
        fun u16(i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
        fun skipName(start: Int): Int {
            var i = start
            while (i < b.size) {
                val len = b[i].toInt() and 0xFF
                if (len == 0) return i + 1
                if (len and 0xC0 == 0xC0) return i + 2
                i += len + 1
            }
            return i
        }
        val questions = u16(4)
        val answers = u16(6)
        var i = 12
        repeat(questions) { i = skipName(i) + 4 }
        var ttl = Long.MAX_VALUE
        val ips = mutableListOf<ByteArray>()
        repeat(answers) {
            if (i >= b.size) return@repeat
            i = skipName(i)
            val type = u16(i)
            val recordTtl = ((u16(i + 4).toLong()) shl 16) or u16(i + 6).toLong()
            val length = u16(i + 8)
            val data = i + 10
            if (type == 1 && length == 4) {
                ips += b.copyOfRange(data, data + 4)
                ttl = minOf(ttl, recordTtl)
            }
            i = data + length
        }
        return (if (ttl == Long.MAX_VALUE) 300 else ttl) to ips
    }
}

internal object DohFallback {
    private val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val resolvers = listOf(
        "https://1.1.1.1/dns-query?type=A&name=",
        "https://8.8.8.8/resolve?type=A&name=",
    )

    /** False for addresses and local names, which public DNS can't answer. */
    fun usable(hostname: String): Boolean =
        hostname.isNotBlank() && !hostname.all { it.isDigit() || it == '.' || it == ':' } &&
            hostname.contains('.') &&
            listOf(".invalid", ".local", ".lan", ".home", ".internal", "localhost").none { hostname.endsWith(it) }

    fun lookup(hostname: String): List<InetAddress>? {
        if (!usable(hostname)) return null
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
