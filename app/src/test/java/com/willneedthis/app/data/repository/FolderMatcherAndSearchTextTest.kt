package com.willneedthis.app.data.repository

import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.TagEntity
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.domain.model.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderMatcherAndSearchTextTest {

    private val folders = listOf(
        FolderEntity("f1", "Video Ideas", "video ideas", createdAt = 1L),
        FolderEntity("f2", "Design Refs", "design refs", createdAt = 2L),
        FolderEntity("f3", "Fitness", "fitness", createdAt = 3L),
        FolderEntity("f4", "Dev", "dev", createdAt = 4L),
    )

    @Test
    fun `key and loose normalize case, filler words, and plurals while preserving double s`() {
        assertEquals("video ideas", FolderMatcher.key("  Video   Ideas "))
        assertEquals("videoidea", FolderMatcher.loose("My Video-Ideas Folder"))
        assertEquals("fitness", FolderMatcher.loose("Fitness"))
        assertEquals("story", FolderMatcher.loose("Stories"))
    }

    @Test
    fun `match resolves exact, loose, and small typos without false positives on short names`() {
        assertEquals("f1", FolderMatcher.match("video ideas", folders) { it.name }?.id)
        assertEquals("f1", FolderMatcher.match("the video idea list", folders) { it.name }?.id)
        assertEquals("f2", FolderMatcher.match("Desgin Refs", folders) { it.name }?.id)
        assertNull(FolderMatcher.match("Dav", folders) { it.name })
    }

    @Test
    fun `mentionedIn detects folder phrases inside natural voice transcripts`() {
        val transcript = "Put this under my video ideas folder so I recreate it next month"
        assertEquals("f1", FolderMatcher.mentionedIn(transcript, folders) { it.name }?.id)

        assertNull(FolderMatcher.mentionedIn("Remember to pay the water bill tomorrow", folders) { it.name })
    }

    @Test
    fun `SearchText builds deduplicated index and embedding text without echoing raw url`() {
        val full = ItemWithRelations(
            item = SavedItemEntity(
                id = "id1",
                type = ItemType.INSTAGRAM_REEL,
                url = "https://www.instagram.com/reel/C8xK/",
                title = "Desk lighting setup",
                author = "@studio.kieran",
                sharedText = "https://www.instagram.com/reel/C8xK/",
                userNote = "Try warm key light",
                aiIntent = "Recreate desk lighting",
                ocrText = "KEY LIGHT 2700K",
                createdAt = 100L,
                updatedAt = 100L,
            ),
            folder = folders.first(),
            voiceNotes = listOf(
                VoiceNoteEntity("v1", "id1", "/tmp/a.wav", 5000L, transcript = "Add to Video Ideas", createdAt = 100L),
            ),
            tags = listOf(TagEntity("id1", "lighting"), TagEntity("id1", "desk")),
        )

        val index = SearchText.forIndex(full)
        assertTrue(index.contains("Desk lighting setup"))
        assertTrue(index.contains("instagram.com"))
        assertTrue(index.contains("Add to Video Ideas"))
        assertTrue(index.contains("KEY LIGHT 2700K"))
        assertFalse(index.contains("https://www.instagram.com/reel/C8xK/"))

        val embed = SearchText.forEmbedding(full)
        assertTrue(embed.startsWith("Instagram Reel: Desk lighting setup"))
        assertTrue(embed.contains("Voice note: Add to Video Ideas"))
        assertTrue(embed.contains("Tags: desk, lighting"))
    }
}
