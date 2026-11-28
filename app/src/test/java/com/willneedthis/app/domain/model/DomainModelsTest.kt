package com.willneedthis.app.domain.model

import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelsTest {

    @Test
    fun `ItemType helpers identify profiles, platforms, and open labels`() {
        assertTrue(ItemType.INSTAGRAM_PROFILE.isProfile)
        assertTrue(ItemType.YOUTUBE_CHANNEL.isProfile)
        assertFalse(ItemType.INSTAGRAM_REEL.isProfile)

        assertTrue(ItemType.INSTAGRAM_REEL.isInstagram)
        assertTrue(ItemType.YOUTUBE_SHORT.isYouTube)

        assertEquals("Open Reel", ItemType.INSTAGRAM_REEL.openLabel)
        assertEquals("Open Channel", ItemType.YOUTUBE_CHANNEL.openLabel)
        assertEquals("View Image", ItemType.IMAGE.openLabel)
    }

    @Test
    fun `VaultFilter maps overlapping platform and media groups`() {
        assertTrue(VaultFilter.REELS.types!!.contains(ItemType.INSTAGRAM_REEL))
        assertTrue(VaultFilter.REELS.types!!.contains(ItemType.YOUTUBE_SHORT))
        assertTrue(VaultFilter.YOUTUBE.types!!.contains(ItemType.YOUTUBE_SHORT))
        assertEquals(ItemType.entries.size, VaultFilter.ALL.typeNames.size)
    }

    @Test
    fun `VoiceNoteEntity parses waveform bars safely`() {
        val note = VoiceNoteEntity(
            id = "v1",
            itemId = "i1",
            audioPath = "/tmp/v.wav",
            durationMs = 4000L,
            waveform = "10, 50, bad, 100",
            createdAt = 1L,
        )
        assertEquals(listOf(0.1f, 0.5f, 1.0f), note.waveformLevels)
        assertEquals(emptyList<Float>(), note.copy(waveform = "").waveformLevels)
    }
}
