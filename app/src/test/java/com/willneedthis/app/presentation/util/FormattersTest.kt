package com.willneedthis.app.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattersTest {

    @Test
    fun `duration and timer format milliseconds accurately`() {
        assertEquals("0:09", Formatters.duration(9_400))
        assertEquals("12:05", Formatters.duration((12 * 60 + 5) * 1000L))
        assertEquals("1:02:03", Formatters.duration((3600 + 120 + 3) * 1000L))
        assertEquals("00:08", Formatters.timer(8_900))
        assertEquals("01:05", Formatters.timer(65_000))
    }

    @Test
    fun `bytes trims trailing zero and scales cleanly`() {
        assertEquals("512 B", Formatters.bytes(512))
        assertEquals("1 KB", Formatters.bytes(1024))
        assertEquals("38.4 MB", Formatters.bytes((38.4 * 1024 * 1024).toLong()))
        assertEquals("1.5 GB", Formatters.bytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun `modelName and shortUrl format display labels`() {
        assertEquals("Claude Opus 5.5", Formatters.modelName("claude-opus-5-5"))
        assertEquals("Gemini 2.5 Flash", Formatters.modelName("models/gemini-2.5-flash"))
        assertEquals("GPT-5 mini", Formatters.modelName("gpt-5-mini"))

        assertEquals("youtu.be/dQw4w9WgXcQ", Formatters.shortUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=123"))
        assertEquals("instagram.com/reel/C8xK", Formatters.shortUrl("https://www.instagram.com/reel/C8xK/"))
        assertNull(Formatters.shortUrl(null))
    }

    @Test
    fun `relative covers seconds, minutes, hours, and count handles singular and plural`() {
        val now = 1_700_000_000_000L
        assertEquals("Just now", Formatters.relative(now - 20_000L, now))
        assertEquals("5m ago", Formatters.relative(now - 5 * 60_000L, now))
        assertEquals("1 item", Formatters.count(1, "item"))
        assertEquals("4 items", Formatters.count(4, "item"))
    }
}

class TypedHashtagsTest {
    @Test
    fun `finds typed hashtags and skips url fragments and numbers`() {
        assertEquals(
            setOf("health", "dentist"),
            com.willneedthis.app.domain.model.typedHashtags("Dentist Tuesday at 10 #health #Dentist https://x.com/a#frag #10"),
        )
        assertEquals(emptySet<String>(), com.willneedthis.app.domain.model.typedHashtags(null))
    }
}
