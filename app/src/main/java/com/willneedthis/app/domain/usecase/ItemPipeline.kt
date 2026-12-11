package com.willneedthis.app.domain.usecase

import android.util.Log
import com.willneedthis.app.core.ai.AiException
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.ai.OrganizeInput
import com.willneedthis.app.core.audio.AudioExtractor
import com.willneedthis.app.core.audio.NoAudioTrackException
import com.willneedthis.app.core.files.FileStore
import com.willneedthis.app.core.metadata.InstagramVideoFetcher
import com.willneedthis.app.core.metadata.MetadataFetcher
import com.willneedthis.app.core.metadata.ReelUnavailableException
import com.willneedthis.app.core.ocr.OcrEngine
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.vector.VectorStore
import com.willneedthis.app.core.whisper.NoWhisperModelException
import com.willneedthis.app.core.whisper.WhisperEngine
import com.willneedthis.app.data.repository.FolderRepository
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.data.repository.SearchText
import com.willneedthis.app.domain.model.AiStatus
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.domain.model.MediaTranscriptStatus
import com.willneedthis.app.domain.model.ProcessingStep
import com.willneedthis.app.domain.model.TranscriptStatus
import com.willneedthis.app.work.WorkScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.File
import java.io.IOException
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything that happens to an item after it's saved, in order: link preview, text in
 * images, voice-note transcription, AI filing, search indexing. Every step is idempotent,
 * so a retried run only redoes what didn't finish.
 */
@Singleton
class ItemPipeline @Inject constructor(
    private val repo: ItemRepository,
    private val folders: FolderRepository,
    private val metadata: MetadataFetcher,
    private val files: FileStore,
    private val ocr: OcrEngine,
    private val whisper: WhisperEngine,
    private val ai: AiGateway,
    private val vectors: VectorStore,
    private val settings: SettingsRepository,
    private val scheduler: WorkScheduler,
    private val reels: InstagramVideoFetcher,
) {

    enum class Outcome { DONE, RETRY }

    suspend fun process(itemId: String, attempt: Int = 0): Outcome {
        var retry = false
        try {
            val item = repo.get(itemId) ?: return Outcome.DONE
            if (!item.metadataDone && item.url != null) retry = fetchPreview(itemId, item.url, item.type) or retry
            if (item.type == ItemType.IMAGE && !item.ocrDone && item.mediaPath != null) {
                retry = readImageText(itemId, item.mediaPath, giveUp = attempt >= MAX_ATTEMPTS) or retry
            }
            val newTranscript = transcribe(itemId)
            val media = transcribeMedia(itemId, giveUp = attempt >= MAX_MEDIA_ATTEMPTS)
            retry = media.retry or retry
            repo.refreshSearchText(itemId)
            retry = organize(itemId, force = newTranscript || media.produced) or retry
            repo.refreshSearchText(itemId)
            index(itemId)
        } finally {
            repo.setStep(itemId, null)
        }
        return if (retry) Outcome.RETRY else Outcome.DONE
    }

    /** Catch-up run; returns true when something should be retried later. */
    suspend fun sweep(): Boolean {
        var retry = false
        repo.clearStaleSteps()

        // Voice notes recorded before a speech model was installed.
        if (whisper.hasModel() && settings.current().autoTranscribe) {
            for (id in repo.itemsAwaitingTranscript()) {
                val fresh = transcribe(id)
                if (fresh) {
                    repo.refreshSearchText(id)
                    retry = organize(id, force = true) or retry
                    repo.refreshSearchText(id)
                }
                repo.setStep(id, null)
            }
        }

        // "Don't keep recordings" also applies to notes transcribed before it was switched off.
        if (!settings.current().keepVoiceRecordings) repo.dropTranscribedRecordings()

        // Reels whose audio was waiting for a speech model (or a connection).
        if (whisper.isSupported && whisper.hasModel()) {
            for (id in repo.idsAwaitingMediaTranscript()) {
                val media = transcribeMedia(id, giveUp = false)
                retry = media.retry or retry
                if (media.produced) {
                    repo.refreshSearchText(id)
                    retry = organize(id, force = true) or retry
                    repo.refreshSearchText(id)
                }
                repo.setStep(id, null)
            }
        }

        // Items saved before a provider was configured, or that failed transiently.
        if (ai.chatTarget() != null) {
            for (id in repo.idsNeedingAi()) {
                retry = organize(id, force = false) or retry
                repo.refreshSearchText(id)
                repo.setStep(id, null)
                delay(AI_SPACING_MS)
            }
        }

        retry = reindexAll() or retry
        return retry
    }

    /** Re-files one item on request (e.g. after editing its note). */
    suspend fun reorganize(itemId: String) {
        try {
            organize(itemId, force = true)
            repo.refreshSearchText(itemId)
            index(itemId)
        } finally {
            repo.setStep(itemId, null)
        }
    }

    /** Transcribes one voice note now (detail screen "Transcribe" action). */
    suspend fun transcribeNow(itemId: String) {
        try {
            if (transcribe(itemId, ignoreSetting = true)) {
                repo.refreshSearchText(itemId)
                organize(itemId, force = true)
                repo.refreshSearchText(itemId)
                index(itemId)
            }
        } finally {
            repo.setStep(itemId, null)
        }
    }

    private suspend fun fetchPreview(itemId: String, url: String, type: ItemType): Boolean {
        repo.setStep(itemId, ProcessingStep.PREVIEW)
        return try {
            val meta = metadata.fetch(url, type)
            var thumbPath: String? = null
            meta.thumbnailUrl?.let { thumbUrl ->
                val dest = files.thumbFileFor(itemId)
                if (runCatching { metadata.downloadImage(thumbUrl, dest) }.getOrDefault(false)) thumbPath = dest.absolutePath
            }
            repo.update(itemId) { current ->
                current.copy(
                    title = current.title ?: meta.title,
                    author = current.author ?: meta.author,
                    description = current.description ?: meta.description,
                    siteName = current.siteName ?: meta.siteName,
                    thumbnailUrl = meta.thumbnailUrl ?: current.thumbnailUrl,
                    thumbnailPath = thumbPath ?: current.thumbnailPath,
                    metadataDone = true,
                )
            }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.i(TAG, "Preview fetch failed for $itemId; will retry", e)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Preview parse failed for $itemId", e)
            repo.update(itemId) { it.copy(metadataDone = true) }
            false
        }
    }

    private suspend fun readImageText(itemId: String, path: String, giveUp: Boolean): Boolean {
        repo.setStep(itemId, ProcessingStep.READING_TEXT)
        return try {
            val text = ocr.read(path)
            repo.update(itemId) { it.copy(ocrText = text, ocrDone = true) }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Usually ML Kit's model still downloading through Play services.
            Log.w(TAG, "Text recognition failed for $itemId", e)
            if (giveUp) repo.update(itemId) { it.copy(ocrDone = true) }
            !giveUp
        }
    }

    /** Returns true when at least one new transcript with words was produced. */
    private suspend fun transcribe(itemId: String, ignoreSetting: Boolean = false): Boolean {
        val pending = repo.voiceNotesFor(itemId).filter {
            it.transcriptStatus == TranscriptStatus.PENDING || it.transcriptStatus == TranscriptStatus.NO_MODEL ||
                (ignoreSetting && it.transcriptStatus == TranscriptStatus.FAILED)
        }
        if (pending.isEmpty()) return false
        val current = settings.current()
        if (!current.autoTranscribe && !ignoreSetting) return false
        repo.setStep(itemId, ProcessingStep.TRANSCRIBING)
        val keepAudio = current.keepVoiceRecordings
        var produced = false
        for (note in pending) {
            val updated = try {
                val transcript = whisper.transcribe(File(note.audioPath), current.whisperLanguage)
                if (transcript.text.isNotEmpty()) produced = true
                note.copy(
                    transcript = transcript.text.ifEmpty { null },
                    language = transcript.language,
                    transcribedWith = transcript.model,
                    transcriptStatus = if (transcript.text.isEmpty()) TranscriptStatus.EMPTY else TranscriptStatus.DONE,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoWhisperModelException) {
                note.copy(transcriptStatus = TranscriptStatus.NO_MODEL)
            } catch (e: Exception) {
                Log.w(TAG, "Transcription failed for ${note.id}", e)
                note.copy(transcriptStatus = TranscriptStatus.FAILED)
            }
            repo.updateVoiceNote(updated)
            if (!keepAudio && updated.transcriptStatus == TranscriptStatus.DONE) repo.dropRecording(updated)
        }
        return produced
    }

    private data class MediaOutcome(val produced: Boolean = false, val retry: Boolean = false)

    /**
     * Transcribes what is said in the item's video, when that was asked for: a file the person
     * picked, the item's own media, or the reel downloaded from Instagram. The transcript is
     * kept on the item (shown with its notes, searchable, and read by the organizer).
     */
    private suspend fun transcribeMedia(itemId: String, giveUp: Boolean): MediaOutcome {
        val item = repo.get(itemId) ?: return MediaOutcome()
        val status = item.mediaTranscriptStatus
        if (status != MediaTranscriptStatus.PENDING && status != MediaTranscriptStatus.NO_MODEL) return MediaOutcome()

        suspend fun mark(next: MediaTranscriptStatus, text: String? = item.mediaTranscript) {
            repo.update(itemId) { it.copy(mediaTranscriptStatus = next, mediaTranscript = text) }
        }

        if (!whisper.isSupported) {
            mark(MediaTranscriptStatus.FAILED)
            return MediaOutcome()
        }
        if (!whisper.hasModel()) {
            mark(MediaTranscriptStatus.NO_MODEL)
            return MediaOutcome()
        }
        repo.setStep(itemId, ProcessingStep.TRANSCRIBING_MEDIA)
        val picked = files.mediaSourceFile(itemId)
        val wav = files.mediaWavFile(itemId)
        try {
            val source = when {
                picked.isFile && picked.length() > 0 -> picked
                item.mediaPath != null && File(item.mediaPath).isFile -> File(item.mediaPath)
                item.url != null && item.type.isInstagram -> {
                    try {
                        reels.download(item.url, picked)
                    } catch (e: ReelUnavailableException) {
                        mark(MediaTranscriptStatus.NO_MEDIA)
                        return MediaOutcome()
                    } catch (e: IOException) {
                        Log.i(TAG, "Reel download failed for $itemId", e)
                        picked.delete()
                        if (giveUp) mark(MediaTranscriptStatus.NO_MEDIA)
                        return MediaOutcome(retry = !giveUp)
                    }
                    picked
                }
                else -> {
                    mark(MediaTranscriptStatus.NO_MEDIA)
                    return MediaOutcome()
                }
            }
            AudioExtractor.toWhisperWav(source, wav, MAX_MEDIA_MS)
            val transcript = whisper.transcribe(wav, settings.current().whisperLanguage)
            val text = transcript.text.trim()
            mark(if (text.isEmpty()) MediaTranscriptStatus.EMPTY else MediaTranscriptStatus.DONE, text.ifEmpty { null })
            picked.delete()
            return MediaOutcome(produced = text.isNotEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoWhisperModelException) {
            mark(MediaTranscriptStatus.NO_MODEL)
        } catch (e: NoAudioTrackException) {
            mark(MediaTranscriptStatus.EMPTY, null)
            picked.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Media transcription failed for $itemId", e)
            mark(MediaTranscriptStatus.FAILED)
        } finally {
            wav.delete()
        }
        return MediaOutcome()
    }

    /** Returns true when the failure is transient and worth retrying. */
    private suspend fun organize(itemId: String, force: Boolean): Boolean {
        val full = repo.getWithRelations(itemId) ?: return false
        val item = full.item
        if (item.aiStatus == AiStatus.DONE && !force) return false
        if (ai.chatTarget() == null) {
            repo.update(itemId) { it.copy(aiStatus = AiStatus.SKIPPED, aiError = null) }
            return false
        }
        repo.setStep(itemId, ProcessingStep.ORGANIZING)
        val folderList = folders.all()
        val input = OrganizeInput(
            type = item.type,
            url = item.url,
            title = item.title,
            author = item.author,
            siteName = item.siteName,
            description = item.description,
            ocrText = item.ocrText,
            fileName = item.fileName,
            sharedText = item.sharedText,
            userNote = item.userNote,
            voiceTranscript = full.voiceNotes.mapNotNull { it.transcript }.joinToString(" ").ifEmpty { null },
            mediaTranscript = item.mediaTranscript,
            existingFolders = folderList.map { it.name },
            preferredTags = settings.current().pinnedTags,
            lockedFolder = if (item.folderLocked) full.folder?.name else null,
            now = ZonedDateTime.now(),
        )
        return try {
            val result = ai.organize(input)
            val folderId = when {
                item.folderLocked -> item.folderId
                result.folder != null -> folders.findOrCreate(result.folder, aiGenerated = true).id
                else -> item.folderId
            }
            repo.update(itemId) { current ->
                val newTitle = if (current.titleLocked) current.title else result.title ?: current.title
                current.copy(
                    title = newTitle,
                    description = current.description ?: current.title?.takeIf { it != newTitle },
                    folderId = if (current.folderLocked) current.folderId else folderId,
                    aiIntent = result.intent,
                    aiSummary = result.summary,
                    aiAction = result.action,
                    aiModel = result.model,
                    aiStatus = AiStatus.DONE,
                    aiError = null,
                    reminderAt = current.reminderAt ?: result.remindAt,
                )
            }
            if (result.tags.isNotEmpty()) {
                val merged = (full.tagNames + result.tags).distinct().take(MAX_TAGS)
                repo.setTags(itemId, merged)
            }
            if (result.remindAt != null && item.reminderAt == null) scheduler.scheduleReminder(itemId, result.remindAt)
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            Log.w(TAG, "Organize failed for $itemId: ${e.kind} ${e.message}")
            val status = if (e.kind == AiException.Kind.NOT_CONFIGURED) AiStatus.SKIPPED else AiStatus.FAILED
            repo.update(itemId) { it.copy(aiStatus = status, aiError = e.userMessage) }
            e.retryable
        }
    }

    private suspend fun index(itemId: String) {
        val target = ai.embeddingTarget() ?: return
        val full = repo.getWithRelations(itemId) ?: return
        val text = SearchText.forEmbedding(full)
        val hash = text.hashCode()
        if (vectors.isCurrent(itemId, target.modelKey, hash)) return
        repo.setStep(itemId, ProcessingStep.INDEXING)
        try {
            val vector = ai.embed(target, listOf(text), isQuery = false).firstOrNull() ?: return
            vectors.put(itemId, target.modelKey, vector, hash)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Embedding failed for $itemId; the next sweep will retry", e)
        }
    }

    /** Embeds every item that lacks a current vector, in batches. Returns true on transient failure. */
    private suspend fun reindexAll(): Boolean {
        val target = ai.embeddingTarget() ?: return false
        vectors.dropOtherModels(target.modelKey)
        val ids = repo.allIds()
        for (chunk in ids.chunked(EMBED_BATCH)) {
            val pending = repo.getManyOrdered(chunk).mapNotNull { full ->
                val text = SearchText.forEmbedding(full)
                val hash = text.hashCode()
                if (vectors.isCurrent(full.item.id, target.modelKey, hash)) null else Triple(full.item.id, text, hash)
            }
            if (pending.isEmpty()) continue
            try {
                val vectorsOut = ai.embed(target, pending.map { it.second }, isQuery = false)
                pending.zip(vectorsOut).forEach { (entry, vector) -> vectors.put(entry.first, target.modelKey, vector, entry.third) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                Log.w(TAG, "Batch embedding failed: ${e.kind}", e)
                return e.retryable
            }
        }
        return false
    }

    private companion object {
        const val TAG = "ItemPipeline"
        const val MAX_ATTEMPTS = 3
        const val MAX_TAGS = 10
        const val EMBED_BATCH = 32
        const val AI_SPACING_MS = 400L
        const val MAX_MEDIA_ATTEMPTS = 3
        /** Reels run up to a few minutes; anything longer is transcribed from the start. */
        const val MAX_MEDIA_MS = 10L * 60 * 1000
    }
}
