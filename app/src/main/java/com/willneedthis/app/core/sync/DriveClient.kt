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

/** Drive refused a request in a way retrying won't fix (storage full, request not allowed). */
class DriveRejectedException(val code: Int, message: String) : Exception(message)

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

    /** Resumable upload (create, or replace [existingId]), streamed from disk. */
    suspend fun upload(token: String, file: File, existingId: String?): DriveFile {
        if (existingId != null) {
            try {
                return resumableUpload(token, file, existingId)
            } catch (e: DriveRejectedException) {
                // The old backup was deleted from Drive in the meantime: make a new one.
                if (e.code != 404) throw e
            }
        }
        return resumableUpload(token, file, null)
    }

    private suspend fun resumableUpload(token: String, file: File, existingId: String?): DriveFile {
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
        if (response.isSuccessful) return response
        val body = withContext(Dispatchers.IO) {
            response.use { r -> runCatching { r.body?.string() }.getOrNull().orEmpty() }
        }
        throw errorFor(response.code, body)
    }

    private suspend fun Response.jsonBody(): JsonObject = withContext(Dispatchers.IO) {
        use { r ->
            val text = r.body?.string().orEmpty()
            runCatching { json.parseToJsonElement(text) as JsonObject }
                .getOrElse { throw IOException("Google Drive sent an unexpected reply") }
        }
    }

    private fun Request.Builder.authorized(token: String) = header("Authorization", "Bearer $token")

    private fun JsonObject.toDriveFile(): DriveFile? {
        val id = (this["id"] as? JsonPrimitive)?.contentOrNull ?: return null
        val size = (this["size"] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
        val modified = (this["modifiedTime"] as? JsonPrimitive)?.contentOrNull
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        return DriveFile(id, size, modified)
    }

    companion object {
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        private const val BACKUP_NAME = "will-need-this-backup.zip"
        private val JSON_MEDIA = "application/json; charset=UTF-8".toMediaType()
        private val ZIP_MEDIA = "application/zip".toMediaType()

        /**
         * Turns a Drive error reply into something the person can act on. A 403 means very
         * different things: the Drive API being off in the Cloud project (setup), a full
         * Drive (their storage), rate limits (try later) or a missing permission (reconnect).
         *
         * Returns an [IOException] for errors worth retrying, [DriveTokenRejectedException]
         * for a stale token, [DriveAuthRequiredException], [DriveSetupException] or
         * [DriveRejectedException] otherwise.
         */
        internal fun errorFor(code: Int, body: String): Exception {
            val error = runCatching { (Json.parseToJsonElement(body) as? JsonObject)?.get("error") }.getOrNull()
            val reasons = mutableSetOf<String>()
            var message: String? = null
            when (error) {
                is JsonObject -> {
                    message = (error["message"] as? JsonPrimitive)?.contentOrNull
                    (error["status"] as? JsonPrimitive)?.contentOrNull?.let(reasons::add)
                    listOf("errors", "details").forEach { key ->
                        (error[key] as? JsonArray)?.forEach { entry ->
                            ((entry as? JsonObject)?.get("reason") as? JsonPrimitive)?.contentOrNull?.let(reasons::add)
                        }
                    }
                }
                is JsonPrimitive -> error.contentOrNull?.let(reasons::add) // OAuth style: {"error":"invalid_token"}
                else -> Unit
            }
            fun has(vararg names: String) = names.any { name -> reasons.any { it.equals(name, ignoreCase = true) } }
            val detail = message?.takeIf { it.isNotBlank() }?.let { ": ${it.take(200)}" }.orEmpty()

            return when {
                code == 401 -> DriveTokenRejectedException()
                has("accessNotConfigured", "SERVICE_DISABLED") -> DriveSetupException(
                    "The Google Drive API is turned off in this app's Google Cloud project. Enable it, wait a minute, then try again.",
                )
                has("storageQuotaExceeded") -> DriveRejectedException(
                    code,
                    "Your Google Drive is full. Free up space or add storage, then back up again.",
                )
                code == 429 || code >= 500 ||
                    has("userRateLimitExceeded", "rateLimitExceeded", "RATE_LIMIT_EXCEEDED", "dailyLimitExceeded", "quotaExceeded", "backendError") ->
                    IOException("Google Drive is busy right now ($code). The backup will try again.")
                has("insufficientPermissions", "ACCESS_TOKEN_SCOPE_INSUFFICIENT", "insufficientScopes") ->
                    DriveAuthRequiredException("Drive access wasn't allowed. Reconnect Google Drive and allow it.")
                has("domainPolicy") -> DriveRejectedException(code, "Your organization doesn't allow apps to use Google Drive on this account.")
                code == 408 -> IOException("Google Drive took too long to answer. The backup will try again.")
                else -> DriveRejectedException(code, "Google Drive refused the request ($code)$detail")
            }
        }
    }
}
