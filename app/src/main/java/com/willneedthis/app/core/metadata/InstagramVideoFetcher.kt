package com.willneedthis.app.core.metadata

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The reel's video couldn't be located: private, removed, or Instagram wanted a login. */
class ReelUnavailableException : Exception("Instagram didn't share this reel's video without a login")

/**
 * Finds and downloads the video file behind a public Instagram reel, without a login,
 * so its audio can be transcribed on the phone. Instagram changes its pages often, so
 * several public sources are tried in turn: the embed page, the link-preview page and
 * the public post query. Throws [IOException] for network trouble (worth retrying) and
 * [ReelUnavailableException] when every source answered but none had the video.
 */
@Singleton
class InstagramVideoFetcher @Inject constructor(baseClient: OkHttpClient) {

    private val http = baseClient.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun download(reelUrl: String, dest: File) = withContext(Dispatchers.IO) {
        val video = findVideoUrl(reelUrl)
        val request = Request.Builder()
            .url(video)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", "https://www.instagram.com/")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code in 400..499) throw ReelUnavailableException()
                throw IOException("Video download failed (${response.code})")
            }
            val body = response.body ?: throw IOException("Empty video download")
            if (body.contentLength() > MAX_VIDEO_BYTES) throw IOException("The reel is too large to transcribe")
            dest.parentFile?.mkdirs()
            body.byteStream().use { input ->
                dest.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_VIDEO_BYTES) throw IOException("The reel is too large to transcribe")
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (dest.length() == 0L) throw IOException("Empty video download")
        }
    }

    /** The direct video URL for a reel, post or IGTV link. */
    suspend fun findVideoUrl(reelUrl: String): String = withContext(Dispatchers.IO) {
        val code = LinkClassifier.classify(reelUrl).contentId ?: throw ReelUnavailableException()
        val sources: List<() -> String?> = listOf(
            { fromPage("https://www.instagram.com/reel/$code/embed/captioned/", DESKTOP_UA) },
            { fromPage("https://www.instagram.com/p/$code/embed/", DESKTOP_UA) },
            { fromPage("https://www.instagram.com/reel/$code/", CRAWLER_UA) },
            { fromGraphQl(code) },
        )
        var networkError: IOException? = null
        var anyAnswered = false
        for (source in sources) {
            try {
                val url = source()
                anyAnswered = true
                if (url != null) return@withContext url
            } catch (e: IOException) {
                networkError = e
            }
        }
        if (!anyAnswered && networkError != null) throw networkError
        throw ReelUnavailableException()
    }

    private fun fromPage(url: String, userAgent: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.8")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val html = response.body?.string().orEmpty()
            return videoUrlIn(html)
        }
    }

    /** The public "load post" query the web app itself uses for logged-out visitors. */
    private fun fromGraphQl(code: String): String? {
        val variables = """{"shortcode":"$code","fetch_tagged_user_count":null,"hoisted_comment_id":null,"hoisted_reply_id":null}"""
        val body = FormBody.Builder()
            .add("variables", variables)
            .add("doc_id", GRAPHQL_DOC_ID)
            .add("lsd", LSD_TOKEN)
            .build()
        val request = Request.Builder()
            .url("https://www.instagram.com/api/graphql")
            .header("User-Agent", DESKTOP_UA)
            .header("X-IG-App-ID", IG_APP_ID)
            .header("X-FB-LSD", LSD_TOKEN)
            .header("X-ASBD-ID", "129477")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Referer", "https://www.instagram.com/reel/${URLEncoder.encode(code, "UTF-8")}/")
            .post(body)
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return videoUrlIn(response.body?.string().orEmpty())
        }
    }

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
        private const val CRAWLER_UA = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
        private const val IG_APP_ID = "936619743392459"
        private const val GRAPHQL_DOC_ID = "8845758582119845"
        private const val LSD_TOKEN = "AVqbxe3J_YA"
        private const val MAX_VIDEO_BYTES = 200L * 1024 * 1024

        private val JSON_VIDEO_URL = Regex(""""video_url"\s*:\s*"(https://[^"]+)"""")
        private val VIDEO_VERSIONS = Regex(""""video_versions"\s*:\s*\[\s*\{[^\]]*?"url"\s*:\s*"(https://[^"]+)"""")
        private val CONTENT_URL = Regex(""""contentUrl"\s*:\s*"(https://[^"]+)"""")
        private val VIDEO_TAG = Regex("""<video[^>]+src="(https://[^"]+)"""")

        /**
         * Finds a video URL in an Instagram page or API reply. Embed pages carry the post as
         * JSON inside a JavaScript string, so escapes are peeled off before matching.
         */
        fun videoUrlIn(raw: String): String? {
            if (raw.isBlank()) return null
            runCatching {
                val doc = Jsoup.parse(raw)
                doc.selectFirst("meta[property=og:video:secure_url], meta[property=og:video], meta[name=twitter:player:stream]")
                    ?.attr("content")?.takeIf { it.startsWith("https://") }
            }.getOrNull()?.let { return clean(it) }

            val text = unescape(raw)
            for (pattern in listOf(JSON_VIDEO_URL, VIDEO_VERSIONS, CONTENT_URL, VIDEO_TAG)) {
                pattern.find(text)?.groupValues?.get(1)?.let { return clean(it) }
            }
            return null
        }

        internal fun unescape(raw: String): String {
            var text = raw
            repeat(3) {
                text = text
                    .replace("\\\\/", "/")
                    .replace("\\/", "/")
                    .replace("\\\\u0026", "&")
                    .replace("\\u0026", "&")
                    .replace("\\\\\"", "\"")
                    .replace("\\\"", "\"")
            }
            return text
        }

        private fun clean(url: String): String = url.replace("&amp;", "&").trim()
    }
}
