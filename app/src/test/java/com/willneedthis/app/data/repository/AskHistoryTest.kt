package com.willneedthis.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AskHistoryTest {

    @Test
    fun `titleFor collapses whitespace and shortens long questions`() {
        assertEquals("where is the desk lamp reel?", AskHistoryRepository.titleFor("  where is   the\ndesk lamp reel? "))
        val long = AskHistoryRepository.titleFor("word ".repeat(40))
        assertTrue(long.endsWith("…"))
        assertTrue(long.length <= 80)
    }

    @Test
    fun `matches round trip as id and kind pairs`() {
        val matches = listOf("3f2a-1" to "SEMANTIC", "77b0-2" to "KEYWORD")
        assertEquals(matches, AskHistoryRepository.decodeMatches(AskHistoryRepository.encodeMatches(matches)))
        assertEquals(emptyList<Pair<String, String>>(), AskHistoryRepository.decodeMatches(""))
        assertEquals(listOf("id1" to ""), AskHistoryRepository.decodeMatches("id1, :X"))
    }
}
