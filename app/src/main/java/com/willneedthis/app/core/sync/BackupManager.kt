package com.willneedthis.app.core.sync

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import com.willneedthis.app.core.database.AppDatabase
import com.willneedthis.app.core.files.FileStore
import com.willneedthis.app.core.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One zip holds everything: the Room database plus saved media, voice recordings and
 * thumbnails. Speech models are left out (re-downloadable and large). The same archive
 * is used for Google Drive and for a local export file.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val files: FileStore,
    private val settings: SettingsRepository,
    private val drive: DriveClient,
    private val auth: DriveAuth,
    private val json: Json,
) {
    private val lock = Mutex()

    data class DriveBackupInfo(val sizeBytes: Long?, val modifiedAt: Long?)

    suspend fun backupToDrive(): Long = lock.withLock {
        // Fails fast (no archive built) when Drive needs reconnecting.
        auth.silentToken()
        val archive = createArchive()
        try {
            val uploaded = withToken { token ->
                val existing = drive.findBackup(token)
                drive.upload(token, archive, existing?.id)
            }
            val size = uploaded.sizeBytes ?: archive.length()
            settings.recordBackup(System.currentTimeMillis(), size)
            size
        } finally {
            archive.delete()
        }
    }

    /** The backup in Drive, if any. [token] skips fetching one (right after connecting). */
    suspend fun driveBackupInfo(token: String? = null): DriveBackupInfo? {
        val file = if (token != null) drive.findBackup(token) else withToken { drive.findBackup(it) }
        return file?.let { DriveBackupInfo(it.sizeBytes, it.modifiedAt) }
    }

    /** Replaces local data with the Drive backup. The app must restart afterwards. */
    suspend fun restoreFromDrive() = lock.withLock {
        val zip = File(context.cacheDir, "restore/download.zip")
        try {
            withToken { token ->
                val remote = drive.findBackup(token) ?: throw IOException("There's no backup in this Google account yet")
                drive.download(token, remote.id, zip)
            }
            restoreArchive(zip)
        } finally {
            zip.delete()
        }
    }

    /**
     * Runs [block] with a Drive token. Google can reject a cached token (expired early or
     * revoked); that one is dropped and [block] runs once more with a fresh token.
     */
    private suspend fun <T> withToken(block: suspend (String) -> T): T {
        val token = auth.silentToken()
        return try {
            block(token)
        } catch (e: DriveTokenRejectedException) {
            auth.clearToken(token)
            block(auth.silentToken())
        }
    }

    suspend fun exportTo(uri: Uri) = lock.withLock {
        val archive = createArchive()
        try {
            withContext(Dispatchers.IO) {
                val out = context.contentResolver.openOutputStream(uri) ?: throw IOException("Couldn't write the file")
                out.use { o -> archive.inputStream().use { it.copyTo(o, 1 shl 16) } }
            }
        } finally {
            archive.delete()
        }
    }

    /** Replaces local data with a backup file. The app must restart afterwards. */
    suspend fun restoreFrom(uri: Uri) = lock.withLock {
        val zip = File(context.cacheDir, "restore/import.zip")
        try {
            withContext(Dispatchers.IO) {
                zip.parentFile?.mkdirs()
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Couldn't open that file")
                input.use { i -> zip.outputStream().use { i.copyTo(it, 1 shl 16) } }
            }
            restoreArchive(zip)
        } finally {
            zip.delete()
        }
    }

    private suspend fun createArchive(): File = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "backup").apply { deleteRecursively(); mkdirs() }
        val dbCopy = File(workDir, AppDatabase.NAME)
        snapshotDatabase(dbCopy)
        val itemCount = runCatching { db.items().count() }.getOrDefault(0)
        val manifest = buildJsonObject {
            put("format", FORMAT)
            put("app", "will-need-this")
            put("createdAt", System.currentTimeMillis())
            put("items", itemCount)
            put("filesDir", context.filesDir.absolutePath)
        }
        val archive = File(workDir, "will-need-this-backup.zip")
        ZipOutputStream(archive.outputStream().buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(json.encodeToString(JsonObject.serializer(), manifest).toByteArray())
            zip.closeEntry()
            addFile(zip, dbCopy, "$DB_DIR/${AppDatabase.NAME}")
            listOf(files.mediaDir, files.recordingsDir, files.thumbsDir).forEach { dir ->
                dir.listFiles()?.filter { it.isFile }?.forEach { addFile(zip, it, "$FILES_DIR/${dir.name}/${it.name}") }
            }
        }
        dbCopy.delete()
        archive
    }

    /** A consistent copy of the live database. */
    private fun snapshotDatabase(dest: File) {
        val sqlite = db.openHelper.writableDatabase
        if (Build.VERSION.SDK_INT >= 30) {
            // VACUUM INTO (SQLite 3.27+) writes a transactionally consistent copy.
            sqlite.execSQL("VACUUM INTO '${dest.absolutePath.replace("'", "''")}'")
        } else {
            sqlite.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            context.getDatabasePath(AppDatabase.NAME).copyTo(dest, overwrite = true)
        }
    }

    private fun addFile(zip: ZipOutputStream, file: File, name: String) {
        zip.putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(zip, 1 shl 16) }
        zip.closeEntry()
    }

    private suspend fun restoreArchive(zip: File) = withContext(Dispatchers.IO) {
        val staging = File(context.cacheDir, "restore/staging").apply { deleteRecursively(); mkdirs() }
        var manifest: JsonObject? = null
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                val name = entry.name
                val safe = !name.contains("..") && !name.startsWith("/") &&
                    (name == MANIFEST || name.startsWith("$DB_DIR/") || name.startsWith("$FILES_DIR/"))
                if (safe && !entry.isDirectory) {
                    if (name == MANIFEST) {
                        manifest = runCatching { json.parseToJsonElement(input.readBytes().decodeToString()) as JsonObject }.getOrNull()
                    } else {
                        val out = File(staging, name)
                        out.parentFile?.mkdirs()
                        out.outputStream().use { input.copyTo(it, 1 shl 16) }
                    }
                }
                entry = input.nextEntry
            }
        }
        val meta = manifest ?: throw IOException("That isn't a Will Need This backup")
        val format = (meta["format"] as? JsonPrimitive)?.intOrNull ?: 0
        if (format > FORMAT) throw IOException("This backup was made by a newer version of the app")
        val stagedDb = File(staging, "$DB_DIR/${AppDatabase.NAME}")
        if (!stagedDb.isFile) throw IOException("The backup has no database")

        // Paths in the database are absolute; rewrite them if this device uses a different data dir.
        val oldFilesDir = (meta["filesDir"] as? JsonPrimitive)?.contentOrNull
        val newFilesDir = context.filesDir.absolutePath
        if (oldFilesDir != null && oldFilesDir != newFilesDir) rewritePaths(stagedDb, oldFilesDir, newFilesDir)

        db.close()
        val live = context.getDatabasePath(AppDatabase.NAME)
        listOf("", "-wal", "-shm", "-journal").forEach { File(live.path + it).delete() }
        stagedDb.copyTo(live, overwrite = true)

        listOf(files.mediaDir, files.recordingsDir, files.thumbsDir).forEach { dir ->
            dir.listFiles()?.forEach { it.delete() }
            File(staging, "$FILES_DIR/${dir.name}").listFiles()?.forEach { staged ->
                staged.copyTo(File(dir, staged.name), overwrite = true)
            }
        }
        staging.deleteRecursively()
    }

    private fun rewritePaths(dbFile: File, from: String, to: String) {
        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { sqlite ->
            sqlite.execSQL(
                "UPDATE saved_items SET media_path = replace(media_path, ?, ?), thumbnail_path = replace(thumbnail_path, ?, ?)",
                arrayOf(from, to, from, to),
            )
            sqlite.execSQL("UPDATE voice_notes SET audio_path = replace(audio_path, ?, ?)", arrayOf(from, to))
        }
    }

    private companion object {
        const val FORMAT = 1
        const val MANIFEST = "manifest.json"
        const val DB_DIR = "db"
        const val FILES_DIR = "files"
    }
}
