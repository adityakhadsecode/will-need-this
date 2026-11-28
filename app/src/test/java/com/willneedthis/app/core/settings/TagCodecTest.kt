package com.willneedthis.app.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class TagCodecTest {

    @Test
    fun `hashtags survive a round trip and blank or repeated entries are dropped`() {
        val tags = listOf("home workouts", "recipes", "c++")
        assertEquals(tags, decodeTags(encodeTags(tags)))
        assertEquals(listOf("a", "b"), decodeTags("a\n\n b \na"))
        assertEquals(emptyList<String>(), decodeTags(null))
        assertEquals(emptyList<String>(), decodeTags(""))
    }
}
