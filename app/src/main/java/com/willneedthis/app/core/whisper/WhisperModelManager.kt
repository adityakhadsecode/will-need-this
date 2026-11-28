package com.willneedthis.app.core.whisper

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.getSystemService
import com.willneedthis.app.core.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whisper models (ggml .bin files) live in app-specific external storage: they are large,
 * need no storage permission there, and are deliberately left out of backups.
 */
@Singleton
class WhisperModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {

    data class CatalogModel(
        val fileName: String,
        val label: String,
        val sizeMb: Int,
        val multilingual: Boolean,
        val note: String,
    ) {
        val url: String get() = "$HF_BASE/$fileName"
    }

    data class InstalledModel(
        val file: File,
        val label: String,
        val sizeBytes: Long,
        val isActive: Boolean,
    )

    data class DownloadState(
        val id: Long,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val status: Status,
    ) {
        enum class Status { RUNNING, PAUSED, FAILED, SUCCESSFUL }

        val progress: Float get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }

    val catalog: List<CatalogModel> = listOf(
        CatalogModel("ggml-base-q5_1.bin", "Base", 57, true, "Recommended. Good accuracy, fast on most phones."),
        CatalogModel("ggml-tiny-q5_1.bin", "Tiny", 31, true, "Fastest and smallest. Less accurate."),
        CatalogModel("ggml-base.en-q5_1.bin", "Base (English)", 57, false, "English only, slightly more accurate."),
        CatalogModel("ggml-small-q5_1.bin", "Small", 181, true, "More accurate, about 3x slower than Base."),
        CatalogModel("ggml-large-v3-turbo-q5_0.bin", "Large v3 Turbo", 547, true, "Best accuracy. Needs a recent flagship phone."),
    )

    val modelsDir: File
        get() = (context.getExternalFilesDir("models") ?: File(context.filesDir, "models")).also { it.mkdirs() }

    private val downloads: DownloadManager? get() = context.getSystemService()

    fun installed(activeName: String?): List<InstalledModel> {
        val files = modelsDir.listFiles { f -> f.isFile && f.name.endsWith(".bin") }.orEmpty()
            .filter { isValidModel(it) }
            .sortedBy { it.length() }
        val active = resolveActive(files, activeName)
        return files.map { InstalledModel(it, displayName(it), it.length(), it == active) }
    }

    /** The model to transcribe with: the chosen one, else any valid installed model. */
    suspend fun activeModelFile(): File? = withContext(Dispatchers.IO) {
        val files = modelsDir.listFiles { f -> f.isFile && f.name.endsWith(".bin") }.orEmpty().filter { isValidModel(it) }
        resolveActive(files, settings.current().whisperModel)
    }

    fun displayName(file: File): String =
        catalog.firstOrNull { it.fileName == file.name }?.label
            ?: file.nameWithoutExtension.removePrefix("ggml-").replace('-', ' ').replace('_', ' ')

    suspend fun startDownload(model: CatalogModel): Long {
        val manager = downloads ?: throw IOException("Downloads aren't available on this device")
        cancelDownload()
        File(modelsDir, model.fileName).delete()
        val request = DownloadManager.Request(Uri.parse(model.url))
            .setTitle("Speech model: ${model.label}")
            .setDescription("Will Need This · ${model.sizeMb} MB")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(File(modelsDir, model.fileName)))
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        val id = manager.enqueue(request)
        settings.setPendingModelDownload(id)
        return id
    }

    /** Current download, if any. When it finished, validates and activates the model. */
    suspend fun reconcileDownload(): DownloadState? = withContext(Dispatchers.IO) {
        val id = settings.current().pendingModelDownloadId ?: return@withContext null
        val manager = downloads ?: return@withContext null
        val state = manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val local = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
            val name = local?.let { Uri.parse(it).lastPathSegment } ?: ""
            DownloadState(
                id = id,
                fileName = name,
                downloadedBytes = done,
                totalBytes = total,
                status = when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> DownloadState.Status.SUCCESSFUL
                    DownloadManager.STATUS_FAILED -> DownloadState.Status.FAILED
                    DownloadManager.STATUS_PAUSED -> DownloadState.Status.PAUSED
                    else -> DownloadState.Status.RUNNING
                },
            )
        }
        when (state?.status) {
            null -> {
                settings.setPendingModelDownload(null)
                null
            }
            DownloadState.Status.SUCCESSFUL -> {
                settings.setPendingModelDownload(null)
                val file = File(modelsDir, state.fileName)
                if (isValidModel(file)) {
                    settings.setWhisperModel(file.name)
                    state
                } else {
                    file.delete()
                    state.copy(status = DownloadState.Status.FAILED)
                }
            }
            DownloadState.Status.FAILED -> {
                settings.setPendingModelDownload(null)
                state
            }
            else -> state
        }
    }

    suspend fun cancelDownload() {
        val id = settings.current().pendingModelDownloadId ?: return
        runCatching { downloads?.remove(id) }
        settings.setPendingModelDownload(null)
    }

    /** Copies a model the person already has (e.g. from another whisper app) into app storage. */
    suspend fun import(uri: Uri): InstalledModel = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rawName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "imported-model.bin"
        val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").let { if (it.endsWith(".bin")) it else "$it.bin" }
        val dest = File(modelsDir, safeName)
        val temp = File(modelsDir, "$safeName.part")
        val input = resolver.openInputStream(uri) ?: throw IOException("Couldn't open that file")
        input.use { source -> temp.outputStream().use { source.copyTo(it, 1 shl 16) } }
        if (!isValidModel(temp)) {
            temp.delete()
            throw IOException("That isn't a whisper.cpp model. Pick a ggml .bin file.")
        }
        dest.delete()
        if (!temp.renameTo(dest)) {
            temp.copyTo(dest, overwrite = true)
            temp.delete()
        }
        settings.setWhisperModel(dest.name)
        InstalledModel(dest, displayName(dest), dest.length(), isActive = true)
    }

    suspend fun delete(file: File) = withContext(Dispatchers.IO) {
        file.delete()
        if (settings.current().whisperModel == file.name) settings.setWhisperModel(null)
    }

    /** whisper.cpp models start with the ggml magic 0x67676d6c (little-endian "lmgg"). */
    fun isValidModel(file: File): Boolean {
        if (!file.isFile || file.length() < MIN_MODEL_BYTES) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                raf.readFully(magic)
                magic.contentEquals(byteArrayOf(0x6c, 0x6d, 0x67, 0x67))
            }
        }.getOrDefault(false)
    }

    private fun resolveActive(files: List<File>, activeName: String?): File? =
        files.firstOrNull { it.name == activeName }
            ?: files.firstOrNull { it.name == catalog.first().fileName }
            ?: files.minByOrNull { it.length() }

    private companion object {
        const val HF_BASE = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main"
        const val MIN_MODEL_BYTES = 10L * 1024 * 1024
    }
}
