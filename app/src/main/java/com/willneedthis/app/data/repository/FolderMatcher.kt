package com.willneedthis.app.data.repository

/** Name rules for folders: the uniqueness key, and forgiving matching for spoken names. */
object FolderMatcher {

    private val FILLER = setOf("my", "the", "a", "folder", "folders", "collection", "list")

    /** Stored as FolderEntity.nameKey; enforces case-insensitive uniqueness. */
    fun key(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

    /** Loose form for matching: "my video-ideas folder" and "Video Idea" both become "videoidea". */
    fun loose(name: String): String {
        val words = name.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }
        val kept = words.filterNot { it in FILLER }.ifEmpty { words }
        return kept.joinToString("") { singular(it) }
    }

    /** Best existing folder for a name the AI or the person produced, or null for a new one. */
    fun <T> match(name: String, folders: List<T>, nameOf: (T) -> String): T? {
        val wanted = loose(name)
        if (wanted.isEmpty()) return null
        folders.firstOrNull { key(nameOf(it)) == key(name) }?.let { return it }
        folders.firstOrNull { loose(nameOf(it)) == wanted }?.let { return it }
        val tolerance = when {
            wanted.length >= 9 -> 2
            wanted.length >= 5 -> 1
            else -> 0
        }
        if (tolerance == 0) return null
        return folders
            .map { it to levenshtein(loose(nameOf(it)), wanted) }
            .filter { it.second <= tolerance }
            .minByOrNull { it.second }
            ?.first
    }

    /**
     * The existing folder a sentence names, e.g. "add this to my video ideas" -> Video Ideas.
     * Matches whole word runs only, and prefers the longest name when several appear.
     */
    fun <T> mentionedIn(text: String, folders: List<T>, nameOf: (T) -> String): T? {
        val words = text.lowercase().split(WORD_SPLIT).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        var best: T? = null
        var bestLength = 0
        for (folder in folders) {
            val name = nameOf(folder)
            val target = loose(name)
            if (target.length < 3 || target.length <= bestLength) continue
            val size = name.lowercase().split(WORD_SPLIT).count { it.isNotEmpty() }
            val found = (maxOf(1, size - 1)..size + 1).any { window ->
                words.windowed(window).any { loose(it.joinToString(" ")) == target }
            }
            if (found) {
                best = folder
                bestLength = target.length
            }
        }
        return best
    }

    private val WORD_SPLIT = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    private fun singular(word: String): String = when {
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }

    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}
