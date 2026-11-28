package com.willneedthis.app.core.metadata

import com.willneedthis.app.domain.model.ItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class LinkMetadata(
    val title: String? = null,
    val author: String? = null,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val siteName: String? = null,
)

/**
 * Best-effort preview data for shared links without any login: YouTube oEmbed, and
 * OpenGraph tags elsewhere (Instagram serves them to link-preview crawlers).
 * Throws [IOException] only for network failures, so callers know a retry can help.
 */
@Singleton
class MetadataFetcher @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
) {

    suspend fun fetch(url: String, type: ItemType): LinkMetadata = withContext(Dispatchers.IO) {
        when (type) {
            ItemType.YOUTUBE_VIDEO, ItemType.YOUTUBE_SHORT -> youtubeOEmbed(url, type) ?: openGraph(url, BROWSER_UA)
            ItemType.YOUTUBE_CHANNEL -> openGraph(url, BROWSER_UA, consentCookie = true)
            ItemType.INSTAGRAM_REEL, ItemType.INSTAGRAM_POST, ItemType.INSTAGRAM_PROFILE -> instagram(url, type)
            else -> openGraph(url, BROWSER_UA)
        }
    }

    /** Saves an image locally so previews survive expiring CDN links and work offline. */
    suspend fun downloadImage(url: String, dest: File): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", BROWSER_UA).build()
        http.newCall(request).execute().use { response ->
            val body = response.body ?: return@use false
            val type = body.contentType()?.toString().orEmpty()
            if (!response.isSuccessful || !type.startsWith("image/")) return@use false
            if (body.contentLength() > MAX_IMAGE_BYTES) return@use false
            dest.parentFile?.mkdirs()
            body.byteStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
            dest.length() > 0
        }
    }

    private fun youtubeOEmbed(url: String, type: ItemType): LinkMetadata? {
        val endpoint = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json")
            .addQueryParameter("url", url)
            .build()
        http.newCall(Request.Builder().url(endpoint).header("User-Agent", BROWSER_UA).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val obj = runCatching { json.parseToJsonElement(response.body?.string().orEmpty()) as JsonObject }.getOrNull()
                ?: return null
            fun field(name: String) = obj[name]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            return LinkMetadata(
                title = field("title"),
                author = field("author_name"),
                thumbnailUrl = field("thumbnail_url")?.let { fullFrameThumbnail(it, type) },
                siteName = "YouTube",
            )
        }
    }

    /**
     * oEmbed always hands out hqdefault.jpg: 4:3 with black bars around the 16:9 frame. Prefer
     * the full-frame HD image (or the upright one for Shorts); mqdefault is small but always
     * exists and has no bars.
     */
    private fun fullFrameThumbnail(thumbnail: String, type: ItemType): String {
        val id = YOUTUBE_THUMBNAIL.find(thumbnail)?.groupValues?.get(1) ?: return thumbnail
        val base = "https://i.ytimg.com/vi/$id/"
        val candidates = if (type == ItemType.YOUTUBE_SHORT) listOf("oardefault.jpg") else listOf("maxresdefault.jpg", "hq720.jpg")
        candidates.firstOrNull { exists(base + it) }?.let { return base + it }
        return if (type == ItemType.YOUTUBE_SHORT) thumbnail else base + "mqdefault.jpg"
    }

    private fun exists(url: String): Boolean = try {
        http.newCall(Request.Builder().url(url).head().header("User-Agent", BROWSER_UA).build()).execute().use { it.isSuccessful }
    } catch (e: IOException) {
        false
    }

    private fun instagram(url: String, type: ItemType): LinkMetadata {
        val og = openGraph(url, CRAWLER_UA)
        val handleFromUrl = LinkClassifier.classify(url).handle
        val handle = handleFromUrl
            ?: og.description?.let { HANDLE_IN_DESCRIPTION.find(it)?.groupValues?.get(1) }?.let { "@$it" }
            ?: og.title?.let { HANDLE_IN_TITLE.find(it)?.groupValues?.get(1) }?.let { "@$it" }

        val caption = og.title?.let { CAPTION_IN_TITLE.find(it)?.groupValues?.get(1) }
            ?: og.description?.let { CAPTION_IN_DESCRIPTION.find(it)?.groupValues?.get(1) }

        val title = when (type) {
            ItemType.INSTAGRAM_PROFILE -> og.title?.substringBefore(" • ")?.substringBefore(" (@")?.trim()
                ?: handle
            else -> caption?.let(::firstSentence) ?: handle?.let { "${type.label} by $it" }
        }
        return og.copy(title = title?.take(140), author = handle, siteName = "Instagram")
    }

    private fun openGraph(url: String, userAgent: String, consentCookie: Boolean = false): LinkMetadata {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.8")
            .apply { if (consentCookie) header("Cookie", "CONSENT=YES+cb; SOCS=CAI") }
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return LinkMetadata()
            val type = response.body?.contentType()?.subtype.orEmpty()
            if (type.isNotEmpty() && !type.contains("html")) return LinkMetadata()
            val source = response.body?.source() ?: return LinkMetadata()
            source.request(MAX_HTML_BYTES)
            val html = source.buffer.snapshot().utf8().take(MAX_HTML_BYTES.toInt())
            val doc = Jsoup.parse(html, response.request.url.toString())
            return parseDocument(doc)
        }
    }

    private fun parseDocument(doc: Document): LinkMetadata {
        fun meta(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
            doc.selectFirst("meta[property=$key], meta[name=$key]")?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }
        }
        val image = doc.selectFirst("meta[property=og:image], meta[name=twitter:image]")?.absUrl("content")
            ?.takeIf { it.isNotBlank() }
        return LinkMetadata(
            title = meta("og:title", "twitter:title") ?: doc.title().trim().takeIf { it.isNotEmpty() },
            author = meta("author", "article:author", "twitter:creator"),
            description = meta("og:description", "twitter:description", "description")?.take(600),
            thumbnailUrl = image,
            siteName = meta("og:site_name"),
        )
    }

    private fun firstSentence(text: String): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        val cut = clean.indexOfAny(charArrayOf('.', '!', '?', '\n'))
        return if (cut in 20..120) clean.substring(0, cut + 1) else clean.take(110)
    }

    private companion object {
        const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
        const val CRAWLER_UA = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
        const val MAX_HTML_BYTES = 1_500_000L
        const val MAX_IMAGE_BYTES = 8_000_000L

        // https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg
        val YOUTUBE_THUMBNAIL = Regex("""/vi(?:_webp)?/([A-Za-z0-9_-]{6,})/hqdefault\.(?:jpg|webp)""")

        // "1,234 likes, 56 comments - studio.kieran on November 26, 2026: "caption""
        val HANDLE_IN_DESCRIPTION = Regex("""-\s+([A-Za-z0-9._]{2,30})\s+on\s+""")
        // "Name (@handle) • Instagram photos and videos"
        val HANDLE_IN_TITLE = Regex("""\(@([A-Za-z0-9._]{2,30})\)""")
        val CAPTION_IN_TITLE = Regex("""on Instagram:\s*["“](.+?)["”]\s*$""", RegexOption.DOT_MATCHES_ALL)
        val CAPTION_IN_DESCRIPTION = Regex(""":\s*["“](.+?)["”]\.?\s*$""", RegexOption.DOT_MATCHES_ALL)
    }
}
