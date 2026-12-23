package tv.oboy.app.desktop

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Where Oboy TV keeps its data on Windows and macOS, and a small stand-in for Android's
 * Context and SharedPreferences, so the shared storage code reads the same on every platform.
 */
object DesktopContext {
    const val MODE_PRIVATE = 0

    val dataDir: File by lazy {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val home = System.getProperty("user.home")
        val base = when {
            os.contains("win") -> System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming")
            os.contains("mac") -> File(home, "Library/Application Support")
            else -> System.getenv("XDG_DATA_HOME")?.let(::File) ?: File(home, ".local/share")
        }
        File(base, "Oboy TV").apply { mkdirs() }
    }

    val filesDir: File get() = File(dataDir, "files").apply { mkdirs() }
    val cacheDir: File get() = File(dataDir, "cache").apply { mkdirs() }
    val applicationContext: DesktopContext get() = this

    private val stores = ConcurrentHashMap<String, SharedPreferences>()

    fun getSharedPreferences(name: String, @Suppress("UNUSED_PARAMETER") mode: Int = MODE_PRIVATE): SharedPreferences =
        stores.getOrPut(name) { FilePreferences(File(File(dataDir, "prefs").apply { mkdirs() }, "$name.properties")) }
}

typealias Context = DesktopContext

interface SharedPreferences {
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun contains(key: String): Boolean
    val all: Map<String, *>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }
}

/** Values are kept with a one-letter type prefix in a properties file, written on every change. */
private class FilePreferences(private val file: File) : SharedPreferences {
    private val lock = Any()
    private val values: MutableMap<String, Any> = load()

    private fun load(): MutableMap<String, Any> {
        val out = linkedMapOf<String, Any>()
        if (!file.isFile) return out
        val props = java.util.Properties()
        runCatching { file.inputStream().use(props::load) }
        for (name in props.stringPropertyNames()) {
            val raw = props.getProperty(name) ?: continue
            if (raw.length < 2 || raw[1] != ':') continue
            val v = raw.substring(2)
            out[name] = when (raw[0]) {
                's' -> v
                'i' -> v.toIntOrNull() ?: continue
                'l' -> v.toLongOrNull() ?: continue
                'f' -> v.toFloatOrNull() ?: continue
                'b' -> v == "true"
                'S' -> if (v.isEmpty()) emptySet() else v.split('\u0001').toSet()
                else -> continue
            }
        }
        return out
    }

    private fun save() {
        val props = java.util.Properties()
        for ((k, v) in values) {
            props.setProperty(k, when (v) {
                is String -> "s:$v"
                is Int -> "i:$v"
                is Long -> "l:$v"
                is Float -> "f:$v"
                is Boolean -> "b:$v"
                is Set<*> -> "S:" + v.joinToString("\u0001")
                else -> "s:$v"
            })
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { props.store(it, null) }
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    override fun getString(key: String, defValue: String?): String? = synchronized(lock) { values[key] as? String ?: defValue }
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = synchronized(lock) { (values[key] as? Set<String>) ?: defValues }
    override fun getInt(key: String, defValue: Int): Int = synchronized(lock) { (values[key] as? Number)?.toInt() ?: defValue }
    override fun getLong(key: String, defValue: Long): Long = synchronized(lock) { (values[key] as? Number)?.toLong() ?: defValue }
    override fun getFloat(key: String, defValue: Float): Float = synchronized(lock) { (values[key] as? Number)?.toFloat() ?: defValue }
    override fun getBoolean(key: String, defValue: Boolean): Boolean = synchronized(lock) { values[key] as? Boolean ?: defValue }
    override fun contains(key: String): Boolean = synchronized(lock) { key in values }
    override val all: Map<String, *> get() = synchronized(lock) { values.toMap() }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val changes = linkedMapOf<String, Any?>()
        private var clear = false
        override fun putString(key: String, value: String?) = apply { changes[key] = value }
        override fun putStringSet(key: String, values: Set<String>?) = apply { changes[key] = values?.toSet() }
        override fun putInt(key: String, value: Int) = apply { changes[key] = value }
        override fun putLong(key: String, value: Long) = apply { changes[key] = value }
        override fun putFloat(key: String, value: Float) = apply { changes[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { changes[key] = value }
        override fun remove(key: String) = apply { changes[key] = null }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean {
            synchronized(lock) {
                if (clear) values.clear()
                for ((k, v) in changes) if (v == null) values.remove(k) else values[k] = v
                runCatching { save() }.onFailure { return false }
            }
            return true
        }
        override fun apply() { commit() }
        private inline fun apply(block: () -> Unit): SharedPreferences.Editor { block(); return this }
    }
}
