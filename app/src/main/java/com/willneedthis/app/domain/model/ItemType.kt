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

/** Vault filter chips. Filters overlap on purpose (a Short is both a Reel-style clip and YouTube). */
enum class VaultFilter(val label: String, val types: Set<ItemType>?) {
    ALL("All", null),
    REELS("Reels", setOf(ItemType.INSTAGRAM_REEL, ItemType.INSTAGRAM_POST, ItemType.YOUTUBE_SHORT)),
    YOUTUBE("YouTube", setOf(ItemType.YOUTUBE_VIDEO, ItemType.YOUTUBE_SHORT, ItemType.YOUTUBE_CHANNEL)),
    CHANNELS("Channels", setOf(ItemType.INSTAGRAM_PROFILE, ItemType.YOUTUBE_CHANNEL)),
    AUDIO("Audio", setOf(ItemType.AUDIO, ItemType.VOICE_MEMO)),
    SCREENSHOTS("Screenshots", setOf(ItemType.IMAGE)),
    LINKS("Links", setOf(ItemType.LINK, ItemType.X_POST)),
    FILES("Files", setOf(ItemType.DOCUMENT, ItemType.VIDEO)),
    NOTES("Notes", setOf(ItemType.NOTE));

    val typeNames: List<String> get() = (types ?: ItemType.entries.toSet()).map { it.name }
}

enum class AiStatus { PENDING, DONE, SKIPPED, FAILED }

enum class TranscriptStatus { PENDING, DONE, NO_MODEL, EMPTY, FAILED }

/** Human-readable label for the background step currently running on an item. */
object ProcessingStep {
    const val PREVIEW = "Fetching preview"
    const val TRANSCRIBING = "Transcribing voice note"
    const val READING_TEXT = "Reading text in image"
    const val ORGANIZING = "Organizing with AI"
    const val INDEXING = "Indexing for search"
}
