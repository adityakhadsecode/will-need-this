package com.willneedthis.app.core.sync

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** The person must (re)grant Drive access in the UI before backups can run. */
open class DriveAuthRequiredException(message: String = "Reconnect Google Drive in Settings") : Exception(message)

/** Google rejected the access token (expired or revoked). A fresh one may work. */
class DriveTokenRejectedException : DriveAuthRequiredException()

/** The person backed out of Google's consent screen. */
class DriveConnectCancelledException : Exception("Google Drive wasn't connected")

/**
 * Drive can't be used until something is fixed outside the app: the build has no OAuth
 * client in Google Cloud ([oauthClientMissing]), or the Drive API is turned off in that
 * project. Retrying won't help.
 */
class DriveSetupException(message: String, val oauthClientMissing: Boolean = false) : Exception(message)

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
        throw failureFor(e)
    }

    /** Reads what Google's consent screen returned. */
    fun resultFromIntent(data: Intent?): AuthorizationResult {
        if (data == null) throw DriveConnectCancelledException()
        return try {
            Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        } catch (e: ApiException) {
            throw failureFor(e)
        }
    }

    /** False when the person declined the Drive permission on the consent screen. */
    fun grantsDrive(result: AuthorizationResult): Boolean =
        result.grantedScopes.isEmpty() || DRIVE_APPDATA in result.grantedScopes

    /** Token for background work; throws [DriveAuthRequiredException] when consent is needed. */
    suspend fun silentToken(): String {
        val result = try {
            Identity.getAuthorizationClient(context).authorize(request).await()
        } catch (e: ApiException) {
            when (e.statusCode) {
                CommonStatusCodes.DEVELOPER_ERROR -> throw DriveSetupException(describe(e), oauthClientMissing = true)
                CommonStatusCodes.NETWORK_ERROR -> throw IOException(describe(e))
                else -> throw DriveAuthRequiredException()
            }
        }
        if (result.hasResolution()) throw DriveAuthRequiredException()
        return result.accessToken ?: throw DriveAuthRequiredException()
    }

    /** Drops a token Google rejected, so the next [silentToken] fetches a fresh one. */
    suspend fun clearToken(token: String) {
        runCatching {
            Identity.getAuthorizationClient(context)
                .clearToken(ClearTokenRequest.builder().setToken(token).build())
                .await()
        }
    }

    val packageName: String get() = context.packageName

    /**
     * SHA-1 of the certificate this build is signed with, written the way Google Cloud asks
     * for it ("AB:CD:..."). Debug and release builds are signed differently and each needs
     * its own OAuth client.
     */
    fun signingSha1(): String? = runCatching {
        val pm = context.packageManager
        val certificate = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.let { si ->
                // A rotated key's history runs oldest to newest; the app is signed with the last one.
                if (si.hasMultipleSigners()) si.apkContentsSigners.firstOrNull() else si.signingCertificateHistory.lastOrNull()
            }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }
        certificate?.toByteArray()?.let(::fingerprint)
    }.getOrNull()

    private fun failureFor(e: ApiException): Exception = when (e.statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR -> DriveSetupException(describe(e), oauthClientMissing = true)
        CommonStatusCodes.CANCELED, SIGN_IN_CANCELLED -> DriveConnectCancelledException()
        CommonStatusCodes.NETWORK_ERROR -> IOException(describe(e))
        else -> Exception(describe(e))
    }

    private fun describe(e: ApiException): String = when (e.statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR ->
            "Google sign-in isn't set up for this build of the app. Register it as an Android OAuth client in Google Cloud."
        CommonStatusCodes.NETWORK_ERROR -> "No connection. Try again when you're online."
        CommonStatusCodes.SIGN_IN_REQUIRED -> "Add a Google account to this phone first."
        else -> "Couldn't connect to Google Drive (error ${e.statusCode})."
    }

    companion object {
        const val DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"

        /** GoogleSignInStatusCodes.SIGN_IN_CANCELLED, which the consent screen can return. */
        private const val SIGN_IN_CANCELLED = 12501

        /** "AB:CD:EF:..." - the colon-separated upper-case hex Google Cloud shows. */
        fun fingerprint(certificate: ByteArray): String =
            MessageDigest.getInstance("SHA-1").digest(certificate).joinToString(":") { "%02X".format(it) }
    }
}
