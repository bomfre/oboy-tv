package tv.oboy.app.features.setup

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

// Shared by the Android and desktop apps (compiled into both).

actual fun qrMatrix(text: String): Array<BooleanArray>? = runCatching {
    val hints = mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y) } }
}.getOrNull()

/** The address of this device on the home network (Wi-Fi or cable), if it has one. */
private fun lanAddress(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual }
        .sortedBy { n -> if (n.name.startsWith("wlan") || n.name.startsWith("eth") || n.name.startsWith("en")) 0 else 1 }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .let { list -> list.firstOrNull { it.isSiteLocalAddress } ?: list.firstOrNull { !it.isLinkLocalAddress } }
        ?.hostAddress
}.getOrNull()

actual fun startLanServer(handler: suspend (method: String, path: String, form: Map<String, String>) -> String?): LanServerHandle? {
    val host = lanAddress() ?: return null
    val socket = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(0)) } }.getOrNull() ?: return null
    val pool = Executors.newFixedThreadPool(2)
    val acceptor = Thread {
        while (!socket.isClosed) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            pool.execute { runCatching { serve(client, handler) }; runCatching { client.close() } }
        }
    }.apply { isDaemon = true; name = "oboy-phone-setup"; start() }
    return object : LanServerHandle {
        override val baseUrl = "http://$host:${socket.localPort}"
        override fun stop() {
            runCatching { socket.close() }
            pool.shutdownNow()
            acceptor.interrupt()
        }
    }
}

private fun serve(client: Socket, handler: suspend (String, String, Map<String, String>) -> String?) {
    client.soTimeout = 15_000
    val input = BufferedInputStream(client.getInputStream())
    fun readLine(): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) return out.toString(Charsets.UTF_8.name()).trimEnd('\r')
            if (out.size() > 8192) return null
            out.write(b)
        }
    }
    val requestLine = readLine() ?: return
    val parts = requestLine.split(' ')
    if (parts.size < 2) return
    val method = parts[0].uppercase()
    val path = parts[1].substringBefore('?')
    var length = 0
    while (true) {
        val line = readLine() ?: break
        if (line.isEmpty()) break
        val name = line.substringBefore(':').trim().lowercase()
        if (name == "content-length") length = line.substringAfter(':').trim().toIntOrNull() ?: 0
    }
    val form = if (method == "POST" && length in 1..16_384) {
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) break
            read += n
        }
        String(body, 0, read, Charsets.UTF_8).split('&').filter { it.contains('=') }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
    } else {
        emptyMap()
    }
    val page = if (method == "GET" || method == "POST") runBlocking { handler(method, path, form) } else null
    val status = if (page == null) "404 Not Found" else "200 OK"
    val bytes = (page ?: "Not found").toByteArray(Charsets.UTF_8)
    val out = client.getOutputStream()
    out.write(
        ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray(),
    )
    out.write(bytes)
    out.flush()
}
