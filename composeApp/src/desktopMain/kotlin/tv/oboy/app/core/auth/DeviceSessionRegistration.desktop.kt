package tv.oboy.app.core.auth

internal actual fun currentDeviceClientMetadata(): DeviceClientMetadata {
    val host = runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() }
    val os = System.getProperty("os.name").orEmpty()
    return DeviceClientMetadata(deviceName = host ?: os.ifBlank { "Computer" }, platform = if (os.lowercase().contains("mac")) "macos" else if (os.lowercase().contains("win")) "windows" else "linux")
}
