package com.willneedthis.app.core.sync

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** The person must (re)grant Drive access in the UI before backups can run. */
class DriveAuthRequiredException : Exception("Reconnect Google Drive in Settings")

/** Drive access is limited to the app's hidden appDataFolder - the app can't see other files. */
@Singleton
class DriveAuth @Inject constructor(@ApplicationContext private val context: Context) {

    val request: AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_APPDATA)))
        .build()

    /** First step of connecting; the result may carry a consent screen to launch. */
    suspend fun authorize(uiContext: Context): AuthorizationResult = try {
        Identity.getAuthorizationClient(uiContext).authorize(request).await()
    } catch (e: ApiException) {
        throw DriveSetupException(describe(e))
    }

    fun resultFromIntent(data: Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)

    /** Token for background work; throws [DriveAuthRequiredException] when consent is needed. */
    suspend fun silentToken(): String {
        val result = try {
            Identity.getAuthorizationClient(context).authorize(request).await()
        } catch (e: ApiException) {
            throw DriveAuthRequiredException()
        }
        if (result.hasResolution()) throw DriveAuthRequiredException()
        return result.accessToken ?: throw DriveAuthRequiredException()
    }

    private fun describe(e: ApiException): String = when (e.statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR ->
            "Google Drive isn't set up for this build yet. Register the app's package name and signing SHA-1 as an Android OAuth client (see docs/SETUP.md)."
        CommonStatusCodes.NETWORK_ERROR -> "No connection. Try again when you're online."
        CommonStatusCodes.CANCELED -> "Drive connection was cancelled."
        CommonStatusCodes.SIGN_IN_REQUIRED -> "Add a Google account to this phone first."
        else -> "Couldn't connect to Google Drive (${e.statusCode})."
    }

    companion object {
        const val DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    }
}

class DriveSetupException(message: String) : Exception(message)
