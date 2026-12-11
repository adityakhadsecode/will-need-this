package com.willneedthis.app.domain.model

/** What a saved item is. Stored by name in Room, so never rename an entry. */
enum class ItemType(val label: String) {
    INSTAGRAM_REEL("Instagram Reel"),
    INSTAGRAM_POST("Instagram Post"),
    INSTAGRAM_PROFILE("Instagram Profile"),
    YOUTUBE_VIDEO("YouTube Video"),
    YOUTUBE_SHORT("YouTube Short"),
    YOUTUBE_CHANNEL("YouTube Channel"),
    X_POST("X Post"),
    LINK("Web Link"),
    IMAGE("Screenshot"),
    VIDEO("Video"),
    AUDIO("Audio"),
    DOCUMENT("Document"),
    NOTE("Note"),
    VOICE_MEMO("Voice Memo");

    /** Profiles/channels render with a round avatar. */
    val isProfile: Boolean get() = this == INSTAGRAM_PROFILE || this == YOUTUBE_CHANNEL

    val isInstagram: Boolean get() = this == INSTAGRAM_REEL || this == INSTAGRAM_POST || this == INSTAGRAM_PROFILE

    val isYouTube: Boolean get() = this == YOUTUBE_VIDEO || this == YOUTUBE_SHORT || this == YOUTUBE_CHANNEL

    /** Label for the primary "open" action on detail and search results. */
    val openLabel: String
        get() = when (this) {
            INSTAGRAM_REEL -> "Open Reel"
            INSTAGRAM_POST -> "Open Post"
            INSTAGRAM_PROFILE -> "Open Profile"
            YOUTUBE_VIDEO, YOUTUBE_SHORT -> "Open Video"
            YOUTUBE_CHANNEL -> "Open Channel"
            X_POST -> "Open Post"
            LINK -> "Open Link"
            IMAGE -> "View Image"
            VIDEO, AUDIO, DOCUMENT -> "Open File"
            NOTE, VOICE_MEMO -> "Open"
        }
}

enum class AiStatus { PENDING, DONE, SKIPPED, FAILED }

enum class TranscriptStatus { PENDING, DONE, NO_MODEL, EMPTY, FAILED }

/** Transcribing the sound of a saved video (an Instagram reel). Stored by name in Room. */
enum class MediaTranscriptStatus {
    /** Asked for; waiting for (or running in) the background pipeline. */
    PENDING,
    DONE,
    /** The video has no speech, or no audio track. */
    EMPTY,
    /** No speech model installed yet; picked up again once one is. */
    NO_MODEL,
    /** The video couldn't be fetched (private reel, or Instagram wanted a login). */
    NO_MEDIA,
    FAILED,
}

/** A chip on the Vault's hashtag row: one the person added ([pinned]) or a popular one. */
data class HashtagChip(val tag: String, val count: Int, val pinned: Boolean) {
    companion object {
        /**
         * The row: the person's hashtags in their order, then the most used ones they haven't
         * removed. [popular] is ordered by use.
         */
        fun row(pinned: List<String>, hidden: Set<String>, popular: List<Pair<String, Int>>): List<HashtagChip> {
            val counts = popular.toMap()
            return pinned.map { HashtagChip(it, counts[it] ?: 0, pinned = true) } +
                popular.filter { (tag, _) -> tag !in hidden && tag !in pinned }.map { (tag, count) -> HashtagChip(tag, count, pinned = false) }
        }
    }
}

/** Tags are stored lowercase without the "#": "#Home Workouts " becomes "home workouts". */
fun cleanHashtag(raw: String): String =
    raw.trim().trimStart('#').trim().replace(Regex("\\s+"), " ").lowercase().take(32)

private val TYPED_HASHTAG = Regex("(?<![\\p{L}\\p{N}_/&#])#([\\p{L}][\\p{L}\\p{N}_-]{0,31})")

/** Hashtags the person typed themselves, like "#health" in a note. Skips URL fragments. */
fun typedHashtags(text: String?): Set<String> {
    if (text.isNullOrBlank()) return emptySet()
    return TYPED_HASHTAG.findAll(text).map { cleanHashtag(it.groupValues[1]) }.filter { it.isNotEmpty() }.toSet()
}

/** Human-readable label for the background step currently running on an item. */
object ProcessingStep {
    const val PREVIEW = "Fetching preview"
    const val TRANSCRIBING = "Transcribing voice note"
    const val TRANSCRIBING_MEDIA = "Transcribing the reel's audio"
    const val READING_TEXT = "Reading text in image"
    const val ORGANIZING = "Organizing with AI"
    const val INDEXING = "Indexing for search"
}
