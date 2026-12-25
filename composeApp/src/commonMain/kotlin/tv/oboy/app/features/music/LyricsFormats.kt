package tv.oboy.app.features.music

/** Reads the ways lyrics are written down: LRC, LRCLIB's Lyricsfile and TTML. */
internal object LyricsFormats {
    private val stamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordStamp = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""^\s*\[offset:\s*([+-]?\d+)\s*]""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

    private fun millis(match: MatchResult): Long {
        val (minutes, seconds, fraction) = match.destructured
        return minutes.toLong() * 60_000 + seconds.toLong() * 1000 + if (fraction.isEmpty()) 0 else fraction.padEnd(3, '0').toLong()
    }

    /** Lines such as `[00:12.30]Words`, also with a time in front of each word: `<00:12.30>Words <00:12.80>here`. */
    fun lrc(text: String): List<LyricLine> {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0
        val timed = text.lines().flatMap { raw ->
            val line = raw.trim()
            val times = mutableListOf<Long>()
            var at = 0
            while (true) {
                val match = stamp.matchAt(line, at) ?: break
                times += millis(match)
                at = match.range.last + 1
                while (at < line.length && line[at] == ' ') at++
            }
            val rest = line.substring(at)
            val words = lrcWords(rest)
            val plain = wordStamp.replace(rest, "").trim().replace(spaces, " ")
            times.map { time ->
                // A chorus written once with several times moves its words along.
                val shift = time - times.first()
                LyricLine(
                    if (words.isEmpty()) plain else words.joinToString("") { it.text },
                    time - offset,
                    words = words.map { it.copy(startMs = it.startMs + shift - offset, endMs = it.endMs?.plus(shift - offset)) },
                )
            }
        }
        return tidy(timed)
    }

    private val spaces = Regex("""\s+""")

    private fun lrcWords(text: String): List<LyricWord> {
        val stamps = wordStamp.findAll(text).toList()
        if (stamps.isEmpty()) return emptyList()
        val words = stamps.mapIndexedNotNull { i, match ->
            val next = stamps.getOrNull(i + 1)
            val word = text.substring(match.range.last + 1, next?.range?.first ?: text.length).replace(spaces, " ")
            if (word.isBlank()) null else LyricWord(word, millis(match), next?.let(::millis))
        }
        return trimmed(words)
    }

    /** No space before the first word or after the last. A space in front of a word moves behind the one before it. */
    private fun trimmed(words: List<LyricWord>): List<LyricWord> = words.mapIndexed { i, word ->
        val spaceAfter = word.text.endsWith(' ') || words.getOrNull(i + 1)?.text?.startsWith(' ') == true
        word.copy(text = word.text.trim() + if (spaceAfter && i < words.lastIndex) " " else "")
    }

    /** In order, and with an empty line taken for the end of the one before it. */
    private fun tidy(lines: List<LyricLine>): List<LyricLine> {
        val sorted = lines.sortedBy { it.startMs }
        return sorted.mapIndexedNotNull { i, line ->
            val next = sorted.getOrNull(i + 1)
            when {
                line.text.isBlank() -> null
                line.endMs == null && next != null && next.text.isBlank() -> line.copy(endMs = next.startMs)
                else -> line
            }
        }
    }

    /** LRCLIB's own format, a small YAML file: the only place where it keeps the time of each word. */
    fun lyricsfile(text: String): SongLyrics {
        val root = SmallYaml.parse(text) as? Map<*, *> ?: return SongLyrics()
        val metadata = root["metadata"] as? Map<*, *>
        val offset = metadata.long("offset_ms") ?: 0
        val lines = (root["lines"] as? List<*>).orEmpty().mapNotNull { entry ->
            val line = entry as? Map<*, *> ?: return@mapNotNull null
            val words = trimmed(
                (line["words"] as? List<*>).orEmpty().mapNotNull { w ->
                    val word = w as? Map<*, *> ?: return@mapNotNull null
                    val start = word.long("start_ms") ?: return@mapNotNull null
                    (word["text"] as? String)?.takeIf { it.isNotBlank() }?.let { LyricWord(it, start + offset, word.long("end_ms")?.plus(offset)) }
                },
            )
            val start = line.long("start_ms") ?: words.firstOrNull()?.startMs?.minus(offset) ?: return@mapNotNull null
            LyricLine(
                if (words.isEmpty()) (line["text"] as? String).orEmpty().trim() else words.joinToString("") { it.text },
                start + offset, line.long("end_ms")?.plus(offset), words,
            )
        }
        return SongLyrics(tidy(lines), (root["plain"] as? String).orEmpty().trim(), metadata?.get("instrumental") == "true")
    }

    private fun Map<*, *>?.long(key: String): Long? = (this?.get(key) as? String)?.toDoubleOrNull()?.toLong()

    private val markup = Regex("""<(/?)([\w:.-]+)((?:"[^"]*"|'[^']*'|[^>"'])*)>|([^<]+)""")
    private val attribute = Regex("""([\w:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

    /** Timed text as `<p begin end>` lines, with a `<span begin end>` around each word when words are timed. */
    fun ttml(text: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        var line: Map<String, String>? = null
        var words = mutableListOf<LyricWord>()
        val loose = StringBuilder()
        // The spans around the text being read; null stands for one whose text is left out.
        val spans = mutableListOf<Map<String, String>?>()
        for (match in markup.findAll(text)) {
            val closing = match.groupValues[1] == "/"
            val name = match.groupValues[2].substringAfter(':')
            val attributes = attribute.findAll(match.groupValues[3]).associate { it.groupValues[1].substringAfter(':') to it.groupValues[2] + it.groupValues[3] }
            val content = match.groupValues[4]
            when {
                name == "p" && !closing -> { line = attributes; words = mutableListOf(); loose.clear(); spans.clear() }
                line == null -> Unit
                name == "p" -> {
                    val start = time(line["begin"]) ?: words.firstOrNull()?.startMs
                    val timed = trimmed(words)
                    val plain = loose.toString().trim().replace(spaces, " ")
                    if (start != null) lines += LyricLine(if (timed.isEmpty()) plain else timed.joinToString("") { it.text }, start, time(line["end"]), timed)
                    line = null
                }
                name == "br" -> loose.append(' ')
                name == "span" && closing -> spans.removeLastOrNull()
                // Translations and spellings in other letters come as extra spans; the song itself is what is shown.
                name == "span" && !match.value.endsWith("/>") -> spans += attributes.takeUnless { it["role"] in setOf("x-translation", "x-roman") }
                content.isNotEmpty() && null !in spans -> {
                    val shown = unescape(content).replace(spaces, " ")
                    loose.append(shown)
                    val span = spans.lastOrNull()
                    val start = time(span?.get("begin"))
                    if (shown.isBlank()) words.lastOrNull()?.let { words[words.lastIndex] = it.copy(text = it.text.trimEnd() + " ") }
                    else if (start != null) words += LyricWord(shown, start, time(span?.get("end")))
                }
            }
        }
        return tidy(lines)
    }

    /** `83.4s`, `1:23.4` or `00:01:23.400`. */
    private fun time(value: String?): Long? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (text.endsWith("ms")) return text.dropLast(2).toDoubleOrNull()?.toLong()
        val parts = text.removeSuffix("s").split(':').map { it.toDoubleOrNull() ?: return null }
        return (parts.fold(0.0) { total, part -> total * 60 + part } * 1000 + 0.5).toLong()
    }

    private val entity = Regex("""&(#x?[0-9a-fA-F]+|\w+);""")

    private fun unescape(text: String): String = entity.replace(text) { match ->
        when (val name = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                val code = if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else if (name.startsWith("#")) name.drop(1).toIntOrNull() else null
                code?.let(::codePoint) ?: match.value
            }
        }
    }
}

internal fun codePoint(code: Int): String? = when (code) {
    in 1..0xFFFF -> code.toChar().toString()
    in 0x10000..0x10FFFF -> (code - 0x10000).let { charArrayOf((0xD800 + (it shr 10)).toChar(), (0xDC00 + (it and 0x3FF)).toChar()).concatToString() }
    else -> null
}

/**
 * The part of YAML that Lyricsfiles use: maps, lists, quoted and unquoted text and `|` blocks.
 * Every value stays text. Anything else in a file throws, and the plain LRC lyrics are used instead.
 */
internal object SmallYaml {
    fun parse(text: String): Any? = Reader(text.removePrefix("\uFEFF").lines()).document()

    private class Reader(private val lines: List<String>) {
        private var at = 0

        private fun indent(line: String) = line.length - line.trimStart(' ').length

        /** The next line with something on it, without moving past it. */
        private fun peek(): String? {
            while (at < lines.size) {
                val line = lines[at]
                val content = line.trim()
                if (content.isEmpty() || content.startsWith("#") || content == "---") at++ else return line
            }
            return null
        }

        fun document(): Any? = peek()?.let { node(indent(it)) }

        private fun node(indent: Int): Any? = if (isItem(peek().orEmpty())) list(indent) else map(indent)

        private fun isItem(line: String) = line.trimStart().let { it == "-" || it.startsWith("- ") }

        private fun list(indent: Int): List<Any?> = buildList {
            while (true) {
                val line = peek() ?: break
                if (indent(line) != indent || !isItem(line)) break
                val rest = line.substring(indent + 1)
                val inner = indent + 1 + indent(rest)
                val content = rest.trim()
                if (content.isEmpty()) {
                    at++
                    val next = peek()
                    add(if (next != null && indent(next) > indent) node(indent(next)) else null)
                } else if (split(content) != null) {
                    add(map(inner, line.replaceRange(indent, indent + 1, " ")))
                } else {
                    at++
                    add(scalar(content, indent))
                }
            }
        }

        private fun map(indent: Int, firstLine: String? = null): Map<String, Any?> = buildMap {
            var first = firstLine
            while (true) {
                val line = first ?: peek() ?: break
                if (indent(line) != indent || (first == null && isItem(line))) break
                first = null
                val (key, value) = requireNotNull(split(line.trim())) { "Not a key: $line" }
                at++
                put(key, if (value.isNotEmpty()) scalar(value, indent) else {
                    val next = peek()
                    when {
                        next == null -> null
                        indent(next) > indent || (indent(next) == indent && isItem(next)) -> node(indent(next))
                        else -> null
                    }
                })
            }
            val left = peek()
            require(left == null || indent(left) < indent || isItem(left)) { "Unexpected: $left" }
        }

        private val key = Regex("""^([\w-]+|"[^"]*"|'[^']*')\s*:(?:\s+(.*))?$""")

        private fun split(content: String): Pair<String, String>? =
            key.find(content)?.let { it.groupValues[1].trim('"', '\'') to it.groupValues[2] }

        private fun scalar(value: String, indent: Int): Any? = when {
            value[0] == '|' || value[0] == '>' -> block(value, indent)
            value[0] == '"' -> doubleQuoted(continued(value) { closes(it, '"') })
            value[0] == '\'' -> continued(value) { closes(it, '\'') }.let { it.substring(1, it.lastIndexOf('\'')).replace("''", "'") }
            value == "[]" -> emptyList<Any?>()
            value == "{}" -> emptyMap<String, Any?>()
            value[0] in "[{&*!" -> error("Not supported: $value")
            else -> {
                val text = StringBuilder(value.substringBefore(" #").trim())
                // Long text may go on in the lines below, further to the right.
                while (at < lines.size && lines[at].isNotBlank() && indent(lines[at]) > indent) text.append(' ').append(lines[at++].trim())
                text.toString().takeUnless { it == "null" || it == "~" }
            }
        }

        private fun closes(text: String, quote: Char): Boolean {
            var i = 1
            while (i < text.length) {
                when {
                    quote == '"' && text[i] == '\\' -> i++
                    text[i] != quote -> Unit
                    quote == '\'' && text.getOrNull(i + 1) == '\'' -> i++
                    else -> return true
                }
                i++
            }
            return false
        }

        /** Quoted text that runs over several lines: a line break is a space, an empty line is a line break. */
        private fun continued(value: String, done: (String) -> Boolean): String {
            var text = value
            while (!done(text)) {
                require(at < lines.size) { "The quotes don't close" }
                var breaks = 0
                while (at < lines.size && lines[at].isBlank()) { breaks++; at++ }
                val next = lines.getOrNull(at++)?.trim() ?: error("The quotes don't close")
                text = when {
                    breaks > 0 -> text.trimEnd() + "\n".repeat(breaks) + next
                    text.endsWith("\\") -> text.dropLast(1) + next
                    else -> text.trimEnd() + " " + next
                }
            }
            return text
        }

        private fun doubleQuoted(value: String): String = buildString {
            var i = 1
            while (i < value.length && value[i] != '"') {
                val c = value[i++]
                if (c != '\\') { append(c); continue }
                when (val escaped = value[i++]) {
                    'n' -> append('\n')
                    't' -> append('\t')
                    'r' -> append('\r')
                    '0' -> Unit
                    'e' -> append('\u001B')
                    'N' -> append('\u0085')
                    '_' -> append('\u00A0')
                    'L', 'P' -> append('\n')
                    'x', 'u', 'U' -> {
                        val length = when (escaped) { 'x' -> 2; 'u' -> 4; else -> 8 }
                        append(codePoint(value.substring(i, i + length).toInt(16)).orEmpty())
                        i += length
                    }
                    else -> append(escaped)
                }
            }
        }

        private fun block(header: String, parent: Int): String {
            val given = header.firstOrNull { it.isDigit() }?.digitToInt()
            val body = mutableListOf<String>()
            var indent = given?.let { parent + it }
            while (at < lines.size) {
                val line = lines[at]
                if (line.isNotBlank()) {
                    val own = indent ?: indent(line).also { if (it > parent) indent = it }
                    if (own <= parent || indent(line) < own) break
                }
                body += line.drop(indent ?: line.length)
                at++
            }
            while (body.lastOrNull()?.isBlank() == true) body.removeLast()
            if (header[0] == '|') return body.joinToString("\n") + if ('-' in header) "" else "\n"
            return body.joinToString("\n").replace(Regex("""(?<!\n)\n(?!\n)"""), " ").replace("\n\n", "\n")
        }
    }
}
