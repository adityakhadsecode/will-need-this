package com.willneedthis.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FtsQueryTest {

    @Test
    fun `terms removes stopwords, keeps numbers, deduplicates, and caps at 8`() {
        val q = "Can you please find that 4k desk lighting reel I saved earlier for my tour?"
        assertEquals(listOf("4k", "desk", "lighting", "reel", "tour"), FtsQuery.terms(q))

        val many = "oneword twoword threeword fourword fiveword sixword sevenword eightword nineword tenword"
        assertEquals(8, FtsQuery.terms(many).size)
    }

    @Test
    fun `build joins with spaces for matchAll and OR for natural language retrieval`() {
        assertEquals("desk* lighting*", FtsQuery.build("the desk lighting", matchAll = true))
        assertEquals("desk* OR lighting*", FtsQuery.build("the desk lighting", matchAll = false))
    }

    @Test
    fun `build falls back to stopwords when only stopwords appear, and returns null when empty`() {
        assertEquals("this* OR that*", FtsQuery.build("this that", matchAll = false))
        assertNull(FtsQuery.build("   ... !!!   ", matchAll = true))
    }
}
