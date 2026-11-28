package com.willneedthis.app.core.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstagramVideoFetcherTest {

    @Test
    fun `videoUrlIn reads the og video tag and decodes entities`() {
        val html = """<html><head><meta property="og:video" content="https://cdn.example.com/reel.mp4?a=1&amp;b=2"></head></html>"""
        assertEquals("https://cdn.example.com/reel.mp4?a=1&b=2", InstagramVideoFetcher.videoUrlIn(html))
    }

    @Test
    fun `videoUrlIn finds escaped video URLs inside embedded JSON`() {
        val api = """{"items":[{"video_url":"https:\/\/scontent.cdninstagram.com\/v\/t50.mp4?efg=x&oh=y"}]}"""
        assertEquals("https://scontent.cdninstagram.com/v/t50.mp4?efg=x&oh=y", InstagramVideoFetcher.videoUrlIn(api))

        val embed = """<script>s.handle("{\"video_versions\":[{\"type\":101,\"url\":\"https:\\/\\/cdn.example.com\\/v.mp4\"}]}")</script>"""
        assertEquals("https://cdn.example.com/v.mp4", InstagramVideoFetcher.videoUrlIn(embed))
    }

    @Test
    fun `videoUrlIn returns null when the page has no video`() {
        assertNull(InstagramVideoFetcher.videoUrlIn("<html><body>Log in to see this reel</body></html>"))
        assertNull(InstagramVideoFetcher.videoUrlIn("   "))
    }

    @Test
    fun `unescape peels JSON string escapes`() {
        assertEquals("""a/b&c"d""", InstagramVideoFetcher.unescape("""a\/b&c\"d"""))
    }
}
