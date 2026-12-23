package tv.oboy.app.features.iptv

/**
 * Forgiving search for IPTV names: case, accents, symbols and word order don't matter
 * ("spider man", "Spider-Man", "spiderman" all match), and a close misspelling still matches.
 */
object IptvSearch {
    private val accents = mapOf(
        'á' to 'a', 'à' to 'a', 'â' to 'a', 'ä' to 'a', 'ã' to 'a', 'å' to 'a', 'ç' to 'c', 'é' to 'e', 'è' to 'e',
        'ê' to 'e', 'ë' to 'e', 'í' to 'i', 'ì' to 'i', 'î' to 'i', 'ï' to 'i', 'ñ' to 'n', 'ó' to 'o', 'ò' to 'o',
        'ô' to 'o', 'ö' to 'o', 'õ' to 'o', 'ø' to 'o', 'ú' to 'u', 'ù' to 'u', 'û' to 'u', 'ü' to 'u', 'ý' to 'y',
        'ÿ' to 'y', 'ß' to 's', 'œ' to 'o', 'æ' to 'a',
    )

    /** Lower case, accents folded, everything that isn't a letter or digit turned into a space. */
    fun fold(text: String): String {
        val sb = StringBuilder(text.length)
        var space = true
        for (raw in text.lowercase()) {
            val c = accents[raw] ?: raw
            if (c.isLetterOrDigit()) {
                sb.append(c); space = false
            } else if (!space) {
                sb.append(' '); space = true
            }
        }
        return sb.toString().trim()
    }

    fun words(text: String): List<String> = fold(text).split(' ').filter { it.isNotEmpty() }

    /** 0 = no match; higher is better. */
    fun score(name: String, query: String): Int {
        val q = words(query)
        if (q.isEmpty()) return 0
        val n = fold(name)
        val qJoined = q.joinToString(" ")
        val nCompact = n.replace(" ", "")
        val qCompact = qJoined.replace(" ", "")
        if (n == qJoined || nCompact == qCompact) return 1000
        if (n.startsWith(qJoined) || nCompact.startsWith(qCompact)) return 800 - (n.length - qJoined.length).coerceAtMost(200)
        val nameWords = n.split(' ')
        var total = 0
        for (w in q) {
            val best = when {
                nameWords.any { it == w } -> 100
                nameWords.any { it.startsWith(w) } -> 80
                nCompact.contains(w) -> 60
                w.length >= 4 && nameWords.any { close(it, w) } -> 40
                else -> return 0
            }
            total += best
        }
        return total / q.size * 5 - (n.length / 10)
    }

    /** One edit apart (or two for longer words), comparing [w] against a word or its start. */
    private fun close(word: String, w: String): Boolean {
        val target = if (word.length > w.length + 1) word.take(w.length) else word
        val limit = if (w.length >= 8) 2 else 1
        return distance(target, w, limit) <= limit
    }

    private fun distance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                rowMin = minOf(rowMin, cur[j])
            }
            if (rowMin > limit) return limit + 1
            prev = cur
        }
        return prev[b.length]
    }

    fun <T> rank(items: List<T>, query: String, name: (T) -> String): List<T> =
        items.asSequence()
            .map { it to score(name(it), query) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .toList()
}

internal object IptvNames {
    fun cleanCategory(name: String): String = cleanCategoryName(name)

    private val prefix = Regex("^\\s*([|\\[(]?\\s*[A-Z]{2,4}\\s*[|\\])]|[A-Z]{2,3}\\s*[-:])\\s*")
    private val quality = Regex("\\s*[\\[(]?(4K|UHD|FHD|HD|SD|HEVC|H265|1080P?|720P?)[\\])]?\\s*$", RegexOption.IGNORE_CASE)

    /** "|EN| The Film (2021) [4K]" → "The Film (2021)". Keeps the name if cleaning would empty it. */
    fun cleanTitle(name: String): String {
        var n = name.trim()
        n = prefix.replace(n, "")
        n = quality.replace(n, "")
        return n.trim().ifEmpty { name.trim() }
    }

    /** Key that groups one channel's copies: "UK: BBC One FHD" and "BBC ONE HD" both → "bbcone". */
    fun channelKey(name: String): String {
        var n = prefix.replace(name.trim(), "")
        n = quality.replace(n, "")
        return IptvSearch.fold(n).replace(" ", "")
    }
}

/** "MULTI | 4K HDR | SDR" → "4K HDR · SDR"; "EN| Action" → "Action". Drops language and region tags at the start. */
internal fun cleanCategoryName(name: String): String {
    val parts = name.split('|', '│', '▎', '┃').map { it.trim() }.filter { it.isNotEmpty() }
    val tag = Regex("^[A-Z]{2,5}[+]?$|^MULTI$|^ALL$|^VOD$|^\\W+$")
    var start = 0
    while (start < parts.size - 1 && tag.matches(parts[start])) start++
    val kept = parts.drop(start)
    return kept.joinToString(" · ").ifBlank { name.trim() }
}
