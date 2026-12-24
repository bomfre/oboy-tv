package tv.oboy.app.features.setup

actual fun qrMatrix(text: String): Array<BooleanArray>? = null

actual fun startLanServer(handler: suspend (method: String, path: String, form: Map<String, String>) -> String?): LanServerHandle? = null
