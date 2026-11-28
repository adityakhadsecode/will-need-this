package com.willneedthis.app.core.files

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Owns every file the app keeps: shared media, voice recordings and cached thumbnails. */
@Singleton
class FileStore @Inject constructor(@ApplicationContext private val context: Context) {

    val mediaDir: File get() = File(context.filesDir, "media").also { it.mkdirs() }
    val recordingsDir: File get() = File(context.filesDir, "recordings").also { it.mkdirs() }
    val thumbsDir: File get() = File(context.filesDir, "thumbs").also { it.mkdirs() }
    private val scratchDir: File get() = File(context.cacheDir, "capture").also { it.mkdirs() }

    data class ImportedFile(
        val path: String,
        val name: String?,
        val size: Long,
        val mime: String?,
        val durationMs: Long?,
    )

    /** Temporary WAV for an in-progress recording (capture sheet or voice search). */
    fun newScratchRecording(prefix: String = "rec"): File =
        File(scratchDir, "${prefix}_${System.currentTimeMillis()}.wav")

    /** Moves a finished recording into permanent storage, owned by [itemId]. */
    fun adoptRecording(scratch: File, itemId: String): File {
        val dest = File(recordingsDir, "${itemId}_${shortId()}.wav")
        if (!scratch.renameTo(dest)) {
            scratch.copyTo(dest, overwrite = true)
            scratch.delete()
        }
        return dest
    }

    fun thumbFileFor(itemId: String): File = File(thumbsDir, "$itemId.img")

    /** Working files for transcribing a saved video's sound; never backed up, cleared when done. */
    private val mediaScratchDir: File get() = File(context.cacheDir, "media-audio").also { it.mkdirs() }

    /** The downloaded (or hand-picked) video whose audio gets transcribed. */
    fun mediaSourceFile(itemId: String): File = File(mediaScratchDir, "$itemId.src")

    /** The decoded 16 kHz mono WAV handed to whisper.cpp. */
    fun mediaWavFile(itemId: String): File = File(mediaScratchDir, "$itemId.wav")

    fun clearMediaScratch(itemId: String) {
        runCatching {
            mediaSourceFile(itemId).delete()
            mediaWavFile(itemId).delete()
        }
    }

    /** Copies a picked video into [dest] while the picker's read grant is alive. */
    suspend fun copyUriTo(uri: Uri, dest: File) = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Couldn't read that file")
        input.use { source -> dest.outputStream().use { source.copyTo(it, 1 shl 16) } }
        if (dest.length() == 0L) throw IOException("That file is empty")
    }

    /** Copies shared content into app storage; must run while the share grant is alive. */
    suspend fun importUri(uri: Uri, itemId: String, mimeHint: String?): ImportedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = displayName(uri)
        val mime = mimeHint?.takeUnless { it == "*/*" || it.isBlank() } ?: resolver.getType(uri)
        val dest = File(mediaDir, "$itemId-${shortId()}.${extensionFor(name, mime)}")
        val input = resolver.openInputStream(uri) ?: throw IOException("Couldn't read the shared file")
        input.use { source -> dest.outputStream().use { source.copyTo(it) } }
        val duration = if (mime != null && (mime.startsWith("audio/") || mime.startsWith("video/"))) {
            mediaDurationMs(dest)
        } else {
            null
        }
        ImportedFile(dest.absolutePath, name, dest.length(), mime, duration)
    }

    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    fun contentUri(path: String): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))

    fun deleteQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun clearScratch() {
        runCatching { scratchDir.listFiles()?.forEach { it.delete() } }
    }

    private fun mediaDurationMs(file: File): Long? = runCatching {
        MediaMetadataRetriever().run {
            try {
                setDataSource(file.absolutePath)
                extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            } finally {
                release()
            }
        }
    }.getOrNull()

    private fun extensionFor(name: String?, mime: String?): String {
        val fromName = name?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.length in 1..5 && it.all(Char::isLetterOrDigit) }
        if (fromName != null) return fromName
        return mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "bin"
    }

    private fun shortId() = UUID.randomUUID().toString().take(8)
}
