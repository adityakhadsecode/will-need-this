package com.willneedthis.app.domain.usecase

import android.net.Uri
import com.willneedthis.app.core.audio.AudioRecorder
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.core.files.FileStore
import com.willneedthis.app.core.metadata.LinkClassifier
import com.willneedthis.app.core.metadata.LinkMetadata
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.MediaTranscriptStatus
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.work.WorkScheduler
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What another app handed us through the share sheet (or what the person added in-app). */
data class SharedPayload(
    val text: String? = null,
    val subject: String? = null,
    val uris: List<Uri> = emptyList(),
    val mimeType: String? = null,
)

/** How the capture sheet describes the payload before anything is saved. */
data class CapturePreview(
    val type: ItemType,
    val url: String? = null,
    val normalizedUrl: String? = null,
    val handle: String? = null,
    val title: String? = null,
    val sharedText: String? = null,
    val fileCount: Int = 0,
    val firstUri: Uri? = null,
    val mimeType: String? = null,
) {
    val isEmpty: Boolean get() = url == null && sharedText.isNullOrBlank() && fileCount == 0
}

/** A voice note recorded in the sheet, optionally already transcribed on-device. */
data class CapturedVoice(
    val recording: AudioRecorder.Recording,
    val transcript: String?,
    val language: String?,
    val model: String?,
    val status: TranscriptStatus,
)

@Singleton
class SaveCaptureUseCase @Inject constructor(
    private val repo: ItemRepository,
    private val files: FileStore,
    private val scheduler: WorkScheduler,
    private val settings: SettingsRepository,
) {

    fun preview(payload: SharedPayload, displayName: (Uri) -> String?): CapturePreview {
        if (payload.uris.isNotEmpty()) {
            val first = payload.uris.first()
            return CapturePreview(
                type = typeForMime(payload.mimeType),
                title = payload.subject?.takeIf { it.isNotBlank() } ?: displayName(first),
                sharedText = payload.text?.takeIf { it.isNotBlank() },
                fileCount = payload.uris.size,
                firstUri = first,
                mimeType = payload.mimeType,
            )
        }
        val text = payload.text?.trim().orEmpty()
        val url = LinkClassifier.extractUrls(text).firstOrNull()
        if (url != null) {
            val classified = LinkClassifier.classify(url)
            return CapturePreview(
                type = classified.type,
                url = url,
                normalizedUrl = classified.normalizedUrl,
                handle = classified.handle,
                title = payload.subject?.takeIf { it.isNotBlank() && !it.contains("http") },
                sharedText = text,
            )
        }
        return CapturePreview(
            type = ItemType.NOTE,
            title = payload.subject?.takeIf { it.isNotBlank() },
            sharedText = text.ifEmpty { null },
        )
    }

    suspend fun findDuplicate(preview: CapturePreview): SavedItemEntity? =
        preview.normalizedUrl?.let { repo.findDuplicate(it) }

    /**
     * Copies shared files (the share grant ends when the sheet closes), stores the items
     * and queues background processing. [transcribeAudio] asks for a reel's sound to be
     * transcribed into its notes. Returns the new item ids.
     */
    suspend fun save(
        payload: SharedPayload,
        preview: CapturePreview,
        note: String?,
        folderId: String?,
        voice: CapturedVoice?,
        metadata: LinkMetadata?,
        transcribeAudio: Boolean = false,
    ): List<String> {
        val now = System.currentTimeMillis()
        val cleanNote = note?.trim()?.ifEmpty { null }
        val ids = mutableListOf<String>()
        val keepAudio = settings.current().keepVoiceRecordings

        if (payload.uris.isEmpty()) {
            val id = newId()
            val type = if (preview.type == ItemType.NOTE && preview.sharedText.isNullOrBlank() && voice != null) {
                ItemType.VOICE_MEMO
            } else {
                preview.type
            }
            val item = SavedItemEntity(
                id = id,
                type = type,
                url = preview.url,
                normalizedUrl = preview.normalizedUrl,
                title = metadata?.title ?: preview.title,
                author = metadata?.author ?: preview.handle,
                description = metadata?.description,
                siteName = metadata?.siteName,
                thumbnailUrl = metadata?.thumbnailUrl,
                sharedText = preview.sharedText,
                folderId = folderId,
                folderLocked = folderId != null,
                userNote = cleanNote,
                metadataDone = preview.url == null,
                mediaTranscriptStatus = if (transcribeAudio && canTranscribeAudio(type)) MediaTranscriptStatus.PENDING else null,
                createdAt = now,
                updatedAt = now,
            )
            repo.insert(item, voice?.let { voiceNoteFor(id, it.recording.file, it, now, keepAudio) })
            ids += id
        } else {
            payload.uris.forEachIndexed { index, uri ->
                val id = newId()
                val imported = files.importUri(uri, id, payload.mimeType.takeIf { payload.uris.size == 1 })
                val type = typeForMime(imported.mime ?: payload.mimeType)
                // Each item gets its own copy of the voice note so deleting one never breaks another.
                val voiceFile = voice?.let { v ->
                    if (index == payload.uris.lastIndex) v.recording.file else copyOf(v.recording.file)
                }
                val item = SavedItemEntity(
                    id = id,
                    type = type,
                    title = if (payload.uris.size == 1) preview.title?.takeUnless { it == imported.name } else null,
                    mediaPath = imported.path,
                    mediaMime = imported.mime,
                    mediaDurationMs = imported.durationMs,
                    fileName = imported.name,
                    fileSize = imported.size,
                    sharedText = preview.sharedText,
                    folderId = folderId,
                    folderLocked = folderId != null,
                    userNote = cleanNote,
                    metadataDone = true,
                    createdAt = now + index,
                    updatedAt = now + index,
                )
                repo.insert(item, voice?.let { v -> voiceFile?.let { voiceNoteFor(id, it, v, now, keepAudio) } })
                ids += id
            }
        }
        ids.forEach { scheduler.process(it) }
        return ids
    }

    /** Saves [text] as a note of its own (e.g. what was said in a reel), filed next to its source. */
    suspend fun saveNote(title: String?, text: String, folderId: String?): String {
        val now = System.currentTimeMillis()
        val id = newId()
        repo.insert(
            SavedItemEntity(
                id = id,
                type = ItemType.NOTE,
                title = title,
                sharedText = text,
                folderId = folderId,
                folderLocked = folderId != null,
                metadataDone = true,
                createdAt = now,
                updatedAt = now,
            ),
        )
        scheduler.process(id)
        return id
    }

    /** Adds a voice note to an existing item (detail screen "Record a note"). */
    suspend fun addVoiceNote(itemId: String, voice: CapturedVoice) {
        val note = voiceNoteFor(itemId, voice.recording.file, voice, System.currentTimeMillis(), settings.current().keepVoiceRecordings)
        repo.addVoiceNote(note)
        scheduler.process(itemId, rerun = true)
    }

    private fun voiceNoteFor(itemId: String, scratch: File, voice: CapturedVoice, now: Long, keepAudio: Boolean): VoiceNoteEntity {
        // Already transcribed and the person doesn't keep recordings: only the words are stored.
        val dropAudio = !keepAudio && voice.status == TranscriptStatus.DONE && !voice.transcript.isNullOrBlank()
        val audioPath = if (dropAudio) {
            scratch.delete()
            ""
        } else {
            files.adoptRecording(scratch, itemId).absolutePath
        }
        return VoiceNoteEntity(
            id = newId(),
            itemId = itemId,
            audioPath = audioPath,
            durationMs = voice.recording.durationMs,
            transcript = voice.transcript?.ifBlank { null },
            language = voice.language,
            transcribedWith = voice.model,
            transcriptStatus = voice.status,
            waveform = voice.recording.waveform.joinToString(","),
            createdAt = now,
        )
    }

    private fun copyOf(file: File): File {
        val copy = File(file.parentFile, "${file.nameWithoutExtension}_${newId().take(6)}.wav")
        file.copyTo(copy, overwrite = true)
        return copy
    }

    private fun newId() = UUID.randomUUID().toString()

    companion object {
        /** Saves whose sound can be transcribed into their notes (the video is fetched later). */
        fun canTranscribeAudio(type: ItemType): Boolean = type == ItemType.INSTAGRAM_REEL

        fun typeForMime(mime: String?): ItemType = when {
            mime == null -> ItemType.DOCUMENT
            mime.startsWith("image/") -> ItemType.IMAGE
            mime.startsWith("video/") -> ItemType.VIDEO
            mime.startsWith("audio/") -> ItemType.AUDIO
            else -> ItemType.DOCUMENT
        }
    }
}
