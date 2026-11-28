package com.willneedthis.app.core.metadata

import com.willneedthis.app.domain.model.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkClassifierTest {

    @Test
    fun `extractUrls extracts full URLs, trims trailing punctuation, and deduplicates`() {
        val text = "Look at https://www.instagram.com/reel/C8xK99/?igsh=abc, and https://youtu.be/dQw4w9WgXcQ). Also https://www.instagram.com/reel/C8xK99/?igsh=abc."
        assertEquals(
            listOf(
                "https://www.instagram.com/reel/C8xK99/?igsh=abc",
                "https://youtu.be/dQw4w9WgXcQ",
            ),
            LinkClassifier.extractUrls(text),
        )
    }

    @Test
    fun `extractUrls picks up bare supported social links without scheme`() {
        val text = "Check instagram.com/reel/ABC123/ when free"
        assertEquals(listOf("https://instagram.com/reel/ABC123/"), LinkClassifier.extractUrls(text))
    }

    @Test
    fun `classify handles instagram reels, posts, and profiles`() {
        val reel = LinkClassifier.classify("https://www.instagram.com/reel/C8xK/?igsh=123")
        assertEquals(ItemType.INSTAGRAM_REEL, reel.type)
        assertEquals("https://www.instagram.com/reel/C8xK/", reel.normalizedUrl)
        assertEquals("C8xK", reel.contentId)

        val userReel = LinkClassifier.classify("https://instagram.com/studio.kieran/reels/XYZ98/")
        assertEquals(ItemType.INSTAGRAM_REEL, userReel.type)
        assertEquals("https://www.instagram.com/reel/XYZ98/", userReel.normalizedUrl)

        val post = LinkClassifier.classify("https://m.instagram.com/p/PostId123/")
        assertEquals(ItemType.INSTAGRAM_POST, post.type)
        assertEquals("https://www.instagram.com/p/PostId123/", post.normalizedUrl)

        val profile = LinkClassifier.classify("https://www.instagram.com/studio.kieran/?utm_source=ig_web")
        assertEquals(ItemType.INSTAGRAM_PROFILE, profile.type)
        assertEquals("https://www.instagram.com/studio.kieran/", profile.normalizedUrl)
        assertEquals("@studio.kieran", profile.handle)
    }

    @Test
    fun `classify skips instagram reserved routes back to generic link`() {
        val explore = LinkClassifier.classify("https://www.instagram.com/explore/?utm_medium=copy_link")
        assertEquals(ItemType.LINK, explore.type)
        assertEquals("https://instagram.com/explore", explore.normalizedUrl)
    }

    @Test
    fun `classify handles youtube videos, shorts, and channels`() {
        val watch = LinkClassifier.classify("https://www.youtube.com/watch?v=abc123&si=track&t=42")
        assertEquals(ItemType.YOUTUBE_VIDEO, watch.type)
        assertEquals("https://www.youtube.com/watch?v=abc123", watch.normalizedUrl)
        assertEquals("abc123", watch.contentId)

        val shortUrl = LinkClassifier.classify("https://youtu.be/abc123?si=xyz")
        assertEquals(ItemType.YOUTUBE_VIDEO, shortUrl.type)
        assertEquals("https://www.youtube.com/watch?v=abc123", shortUrl.normalizedUrl)

        val shorts = LinkClassifier.classify("https://youtube.com/shorts/sh0rtId?feature=share")
        assertEquals(ItemType.YOUTUBE_SHORT, shorts.type)
        assertEquals("https://www.youtube.com/shorts/sh0rtId", shorts.normalizedUrl)

        val handleChannel = LinkClassifier.classify("https://www.youtube.com/@PhilippLackner/videos")
        assertEquals(ItemType.YOUTUBE_CHANNEL, handleChannel.type)
        assertEquals("https://www.youtube.com/@PhilippLackner", handleChannel.normalizedUrl)
        assertEquals("@PhilippLackner", handleChannel.handle)

        val idChannel = LinkClassifier.classify("https://youtube.com/channel/UC12345")
        assertEquals(ItemType.YOUTUBE_CHANNEL, idChannel.type)
        assertNull(idChannel.handle)
    }

    @Test
    fun `classify handles x posts and strips tracking params on generic links`() {
        val post = LinkClassifier.classify("https://twitter.com/kotlin/status/998877?s=20")
        assertEquals(ItemType.X_POST, post.type)
        assertEquals("https://x.com/kotlin/status/998877", post.normalizedUrl)
        assertEquals("@kotlin", post.handle)
        assertEquals("998877", post.contentId)

        val generic = LinkClassifier.classify("https://www.example.com/docs/guide/?b=2&utm_source=x&fbclid=y&a=1")
        assertEquals(ItemType.LINK, generic.type)
        assertEquals("https://example.com/docs/guide?a=1&b=2", generic.normalizedUrl)
    }
}
