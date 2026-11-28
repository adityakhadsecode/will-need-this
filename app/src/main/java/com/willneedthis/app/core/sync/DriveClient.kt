package com.willneedthis.app.core.sync

import com.willneedthis.app.core.ai.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Minimal Drive REST v3 client for one backup file in appDataFolder. */
@Singleton
class DriveClient @Inject constructor(baseClient: OkHttpClient, private val json: Json) {

    data class DriveFile(val id: String, val sizeBytes: Long?, val modifiedAt: Long?)

    /** Uploads can be hundreds of MB: no overall call timeout, generous socket timeouts. */
    private val http = baseClient.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(5, TimeUnit.MINUTES)
        .build()

    suspend fun accountEmail(token: String): String? {
        val response = call(
            Request.Builder().url("$API/about?fields=user(emailAddress)").authorized(token).build(),
        )
        val obj = response.jsonBody()
        return ((obj["user"] as? JsonObject)?.get("emailAddress") as? JsonPrimitive)?.contentOrNull
    }

    suspend fun findBackup(token: String): DriveFile? {
        val url = "$API/files".toHttpUrl().newBuilder()
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("q", "name = '$BACKUP_NAME' and trashed = false")
            .addQueryParameter("fields", "files(id,size,modifiedTime)")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .build()
        val obj = call(Request.Builder().url(url).authorized(token).build()).jsonBody()
        val first = (obj["files"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        return first.toDriveFile()
    }

    /** Resumable upload (create or replace), streamed from disk. */
    suspend fun upload(token: String, file: File, existingId: String?): DriveFile {
        val metadata = if (existingId == null) {
            """{"name":"$BACKUP_NAME","parents":["appDataFolder"]}"""
        } else {
            """{"name":"$BACKUP_NAME"}"""
        }
        val initUrl = if (existingId == null) {
            "$UPLOAD/files?uploadType=resumable&fields=id,size,modifiedTime"
        } else {
            "$UPLOAD/files/$existingId?uploadType=resumable&fields=id,size,modifiedTime"
        }
        val body = metadata.toRequestBody(JSON_MEDIA)
        val init = Request.Builder()
            .url(initUrl)
            .authorized(token)
            .header("X-Upload-Content-Type", ZIP_MEDIA.toString())
            .header("X-Upload-Content-Length", file.length().toString())
            .apply { if (existingId == null) post(body) else patch(body) }
            .build()
        val session = call(init).use { it.header("Location") } ?: throw IOException("Drive didn't start the upload")
        val put = Request.Builder().url(session).put(file.asRequestBody(ZIP_MEDIA)).build()
        return call(put).jsonBody().toDriveFile() ?: throw IOException("Drive returned no file id")
    }

    suspend fun download(token: String, fileId: String, dest: File) {
        val response = call(Request.Builder().url("$API/files/$fileId?alt=media").authorized(token).build())
        withContext(Dispatchers.IO) {
            response.use { r ->
                val source = r.body ?: throw IOException("Empty download")
                dest.parentFile?.mkdirs()
                source.byteStream().use { input -> dest.outputStream().use { input.copyTo(it, 1 shl 16) } }
            }
        }
    }

    private suspend fun call(request: Request): Response {
        val response = http.newCall(request).await()
        if (response.code == 401 || response.code == 403) {
            response.close()
            throw DriveAuthRequiredException()
        }
        if (!response.isSuccessful) {
            val detail = withContext(Dispatchers.IO) { response.use { it.body?.string()?.take(300) } }
            throw IOException("Drive error ${response.code}: $detail")
        }
        return response
    }

    private suspend fun Response.jsonBody(): JsonObject = withContext(Dispatchers.IO) {
        use { r -> json.parseToJsonElement(r.body?.string().orEmpty()) as JsonObject }
    }

    private fun Request.Builder.authorized(token: String) = header("Authorization", "Bearer $token")

    private fun JsonObject.toDriveFile(): DriveFile? {
        val id = (this["id"] as? JsonPrimitive)?.contentOrNull ?: return null
        val size = (this["size"] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
        val modified = (this["modifiedTime"] as? JsonPrimitive)?.contentOrNull
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        return DriveFile(id, size, modified)
    }

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        const val BACKUP_NAME = "will-need-this-backup.zip"
        val JSON_MEDIA = "application/json; charset=UTF-8".toMediaType()
        val ZIP_MEDIA = "application/zip".toMediaType()
    }
}
