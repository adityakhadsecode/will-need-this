package com.willneedthis.app.core.metadata

import com.willneedthis.app.domain.model.ItemType
import java.net.URI
import java.net.URLDecoder

/**
 * Pure URL understanding: what kind of thing a link points at, a canonical form for
 * duplicate detection, and the handle/video id when there is one. No network.
 */
object LinkClassifier {

    data class Classified(
        val type: ItemType,
        val normalizedUrl: String,
        val handle: String? = null,
        val contentId: String? = null,
    )

    private val URL_REGEX = Regex("""(?i)\bhttps?://[^\s<>"'`]+""")
    private val BARE_DOMAIN_REGEX = Regex("""(?i)\b((?:www\.)?(?:instagram\.com|youtu\.be|youtube\.com|x\.com|twitter\.com)/[^\s<>"'`]+)""")
    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ')', ']', '}', '!', '?', ';', ':', '"', '\'', '>')
    private val TRACKING_PARAMS = setOf(
        "si", "igsh", "igshid", "fbclid", "gclid", "feature", "ref", "ref_src", "ref_url", "s", "t_s",
        "pp", "mibextid", "share_id", "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
    )
    private val INSTAGRAM_RESERVED = setOf(
        "explore", "accounts", "direct", "about", "developer", "legal", "web", "challenge", "emails", "graphql",
    )

    /** All http(s) URLs in [text], plus bare instagram/youtube/x links people paste without a scheme. */
    fun extractUrls(text: String): List<String> {
        val found = URL_REGEX.findAll(text).map { it.value.trimEnd(*TRAILING_PUNCTUATION) }.toMutableList()
        if (found.isEmpty()) {
            BARE_DOMAIN_REGEX.findAll(text).forEach { found += "https://" + it.value.trimEnd(*TRAILING_PUNCTUATION) }
        }
        return found.distinct()
    }

    fun classify(rawUrl: String): Classified {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return Classified(ItemType.LINK, trimmed)
        val host = (uri.host ?: return Classified(ItemType.LINK, trimmed)).lowercase()
            .removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
        val segments = (uri.rawPath ?: "").split('/').filter { it.isNotBlank() }.map(::decode)
        val query = parseQuery(uri.rawQuery)

        return when {
            host == "instagram.com" || host.endsWith(".instagram.com") || host == "instagr.am" ->
                instagram(segments) ?: generic(uri, host, query)

            host == "youtu.be" -> segments.firstOrNull()?.let { id ->
                Classified(ItemType.YOUTUBE_VIDEO, "https://www.youtube.com/watch?v=$id", contentId = id)
            } ?: generic(uri, host, query)

            host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtube-nocookie.com" ->
                youtube(segments, query) ?: generic(uri, host, query)

            host == "x.com" || host == "twitter.com" -> x(segments) ?: generic(uri, host, query)

            else -> generic(uri, host, query)
        }
    }

    private fun instagram(segments: List<String>): Classified? {
        val first = segments.firstOrNull()?.lowercase() ?: return null
        fun reel(id: String) = Classified(ItemType.INSTAGRAM_REEL, "https://www.instagram.com/reel/$id/", contentId = id)
        fun post(id: String) = Classified(ItemType.INSTAGRAM_POST, "https://www.instagram.com/p/$id/", contentId = id)
        return when (first) {
            "reel", "reels", "tv" -> segments.getOrNull(1)?.let(::reel)
            "p" -> segments.getOrNull(1)?.let(::post)
            "stories" -> segments.getOrNull(1)?.let(::profile)
            in INSTAGRAM_RESERVED -> null
            else -> when (segments.getOrNull(1)?.lowercase()) {
                // instagram.com/<user>/reel/<id>/ and /<user>/p/<id>/ share formats
                "reel", "reels", "tv" -> segments.getOrNull(2)?.let(::reel)
                "p" -> segments.getOrNull(2)?.let(::post)
                else -> profile(segments.first())
            }
        }
    }

    private fun profile(username: String): Classified {
        val clean = username.trim().removePrefix("@")
        return Classified(ItemType.INSTAGRAM_PROFILE, "https://www.instagram.com/$clean/", handle = "@$clean")
    }

    private fun youtube(segments: List<String>, query: Map<String, String>): Classified? {
        val first = segments.firstOrNull() ?: return null
        return when {
            first == "watch" -> query["v"]?.let { id ->
                Classified(ItemType.YOUTUBE_VIDEO, "https://www.youtube.com/watch?v=$id", contentId = id)
            }
            first == "shorts" -> segments.getOrNull(1)?.let { id ->
                Classified(ItemType.YOUTUBE_SHORT, "https://www.youtube.com/shorts/$id", contentId = id)
            }
            first == "live" || first == "embed" || first == "v" -> segments.getOrNull(1)?.let { id ->
                Classified(ItemType.YOUTUBE_VIDEO, "https://www.youtube.com/watch?v=$id", contentId = id)
            }
            first.startsWith("@") -> Classified(
                ItemType.YOUTUBE_CHANNEL,
                "https://www.youtube.com/$first",
                handle = first,
            )
            first == "channel" || first == "c" || first == "user" -> segments.getOrNull(1)?.let { id ->
                Classified(
                    ItemType.YOUTUBE_CHANNEL,
                    "https://www.youtube.com/$first/$id",
                    handle = if (first == "channel") null else "@$id",
                )
            }
            else -> null
        }
    }

    private fun x(segments: List<String>): Classified? {
        val user = segments.getOrNull(0) ?: return null
        val status = segments.getOrNull(1)
        val id = segments.getOrNull(2)
        return if (status == "status" && id != null) {
            Classified(ItemType.X_POST, "https://x.com/$user/status/$id", handle = "@$user", contentId = id)
        } else {
            null
        }
    }

    private fun generic(uri: URI, host: String, query: Map<String, String>): Classified {
        val kept = query.filterKeys { key -> key.lowercase() !in TRACKING_PARAMS && !key.lowercase().startsWith("utm_") }
        val path = (uri.rawPath ?: "").trimEnd('/')
        val queryPart = if (kept.isEmpty()) "" else "?" + kept.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        val scheme = (uri.scheme ?: "https").lowercase()
        return Classified(ItemType.LINK, "$scheme://$host$path$queryPart")
    }

    private fun parseQuery(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else part.substring(0, idx) to decode(part.substring(idx + 1))
        }.toMap()
    }

    private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
