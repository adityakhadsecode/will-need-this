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
    fun `HashtagChip row puts the person's hashtags first and skips removed ones`() {
        val row = HashtagChip.row(
            pinned = listOf("recipes", "travel"),
            hidden = setOf("random"),
            popular = listOf("ideas" to 9, "random" to 7, "recipes" to 4, "gear" to 2),
        )
        assertEquals(
            listOf(
                HashtagChip("recipes", 4, pinned = true),
                HashtagChip("travel", 0, pinned = true),
                HashtagChip("ideas", 9, pinned = false),
                HashtagChip("gear", 2, pinned = false),
            ),
            row,
        )
        assertEquals(emptyList<HashtagChip>(), HashtagChip.row(emptyList(), emptySet(), emptyList()))
    }

    @Test
    fun `cleanHashtag strips the hash, extra spaces and case`() {
        assertEquals("home workouts", cleanHashtag("  #Home   Workouts "))
        assertEquals("", cleanHashtag(" # "))
        assertEquals(32, cleanHashtag("x".repeat(50)).length)
    }

    @Test
    fun `VoiceNoteEntity knows when its recording was deleted`() {
        val note = VoiceNoteEntity(id = "v1", itemId = "i1", audioPath = "/data/v.wav", durationMs = 1L, waveform = "", createdAt = 1L)
        assertTrue(note.hasAudio)
        assertFalse(note.copy(audioPath = "").hasAudio)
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
