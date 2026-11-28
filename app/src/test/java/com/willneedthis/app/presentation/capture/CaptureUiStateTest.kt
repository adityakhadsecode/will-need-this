package com.willneedthis.app.presentation.capture

import com.willneedthis.app.core.audio.AudioRecorder
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.domain.usecase.CapturePreview
import com.willneedthis.app.domain.usecase.CapturedVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CaptureUiStateTest {

    private val fPicked = FolderEntity("1", "Picked", "picked", createdAt = 1L)
    private val fVoice = FolderEntity("2", "Voice", "voice", createdAt = 2L)
    private val fNote = FolderEntity("3", "Note", "note", createdAt = 3L)

    @Test
    fun `folder selection precedence is picked, pickedAuto, voice, note, then Auto`() {
        val base = CaptureUiState(
            pickedFolder = fPicked,
            pickedAuto = true,
            voiceFolder = fVoice,
            noteFolder = fNote,
        )
        assertEquals(FolderChoice.Picked(fPicked), base.folder)
        assertEquals(FolderChoice.Auto, base.copy(pickedFolder = null).folder)
        assertEquals(FolderChoice.FromVoice(fVoice), base.copy(pickedFolder = null, pickedAuto = false).folder)
        assertEquals(FolderChoice.FromNote(fNote), base.copy(pickedFolder = null, pickedAuto = false, voiceFolder = null).folder)
        assertEquals(FolderChoice.Auto, CaptureUiState().folder)
    }

    @Test
    fun `hasContent and hasUnsavedWork distinguish SHARE, NOTE, and saved states`() {
        val emptyNote = CaptureUiState(mode = CaptureMode.NOTE)
        assertFalse(emptyNote.hasContent)
        assertFalse(emptyNote.hasUnsavedWork)

        val typedNote = emptyNote.copy(body = "Buy tripod")
        assertTrue(typedNote.hasContent)
        assertTrue(typedNote.hasUnsavedWork)
        assertFalse(typedNote.copy(savedIds = listOf("id1")).hasUnsavedWork)

        val sharePreviewOnly = CaptureUiState(
            mode = CaptureMode.SHARE,
            preview = CapturePreview(ItemType.INSTAGRAM_REEL, url = "https://instagram.com/reel/abc/"),
        )
        assertTrue(sharePreviewOnly.hasContent)
        assertFalse(sharePreviewOnly.hasUnsavedWork)

        val voiceOnly = CaptureUiState(
            mode = CaptureMode.RECORD,
            captured = CapturedVoice(
                AudioRecorder.Recording(File("rec.wav"), 1200L, listOf(50)),
                transcript = "Remember this",
                language = "en",
                model = "Base",
                status = TranscriptStatus.DONE,
            ),
        )
        assertTrue(voiceOnly.hasContent)
        assertTrue(voiceOnly.hasUnsavedWork)
    }
}
