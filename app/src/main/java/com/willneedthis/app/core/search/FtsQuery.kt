package com.willneedthis.app.core.search

/** Turns free text into a safe FTS4 MATCH expression. */
object FtsQuery {

    private val TOKEN = Regex("[\\p{L}\\p{M}\\p{N}]+")
    private const val MAX_TERMS = 8

    /** Words that describe the act of saving or asking rather than the thing itself. */
    private val STOPWORDS = setOf(
        "a", "an", "the", "and", "or", "but", "if", "of", "to", "in", "on", "at", "by", "for", "with", "from",
        "about", "into", "over", "is", "are", "was", "were", "be", "been", "am", "do", "does", "did", "done",
        "have", "has", "had", "i", "me", "my", "mine", "we", "our", "you", "your", "it", "its", "this", "that",
        "these", "those", "there", "here", "what", "which", "who", "whom", "where", "when", "why", "how",
        "can", "could", "would", "should", "will", "shall", "may", "might", "must", "please", "pls",
        "any", "some", "something", "anything", "thing", "things", "stuff", "one", "ones", "all",
        "saved", "save", "saving", "stored", "store", "storing", "kept", "keep", "added", "add",
        "find", "show", "bring", "get", "give", "fetch", "open", "look", "looking", "search", "remember",
        "told", "tell", "said", "say", "app", "vault", "again", "earlier", "before", "ago", "last", "like",
        "so", "just", "also", "very", "really", "not", "no", "yes", "then", "than", "too", "up", "out",
    )

    /** Content words of [text], lower-cased and de-duplicated, at most [MAX_TERMS]. */
    fun terms(text: String, dropStopwords: Boolean = true): List<String> =
        TOKEN.findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 2 || it.any(Char::isDigit) }
            .filterNot { dropStopwords && it in STOPWORDS }
            .distinct()
            .take(MAX_TERMS)
            .toList()

    /**
     * [matchAll] = every term must appear (search box); otherwise any term may (AI retrieval,
     * which re-ranks afterwards). Terms get a prefix wildcard so "recreat" finds "recreate".
     * Returns null when nothing searchable is left.
     */
    fun build(text: String, matchAll: Boolean): String? {
        var words = terms(text)
        if (words.isEmpty()) words = terms(text, dropStopwords = false)
        if (words.isEmpty()) return null
        val separator = if (matchAll) " " else " OR "
        return words.joinToString(separator) { "$it*" }
    }
}
