package com.willneedthis.app.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DriveErrorsTest {

    @Test
    fun `401 asks for a fresh token`() {
        val error = DriveClient.errorFor(401, """{"error":{"code":401,"message":"Invalid Credentials","status":"UNAUTHENTICATED"}}""")
        assertTrue(error is DriveTokenRejectedException)
    }

    @Test
    fun `a disabled Drive API is a setup problem, not a reconnect`() {
        val body = """{"error":{"code":403,"message":"Google Drive API has not been used in project 123 before or it is disabled.",
            "errors":[{"reason":"accessNotConfigured"}],"status":"PERMISSION_DENIED",
            "details":[{"@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"SERVICE_DISABLED"}]}}"""
        assertTrue(DriveClient.errorFor(403, body) is DriveSetupException)
    }

    @Test
    fun `a full Drive is final while rate limits and outages are retried`() {
        val full = DriveClient.errorFor(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}],"code":403,"message":"Quota exceeded"}}""")
        assertTrue(full is DriveRejectedException)
        assertTrue(full.message!!.contains("full"))

        assertTrue(DriveClient.errorFor(403, """{"error":{"errors":[{"reason":"userRateLimitExceeded"}],"code":403}}""") is IOException)
        assertTrue(DriveClient.errorFor(503, "<html>Service Unavailable</html>") is IOException)
        assertTrue(DriveClient.errorFor(429, "") is IOException)
    }

    @Test
    fun `a missing scope means reconnect and unknown errors keep Google's message`() {
        val scope = DriveClient.errorFor(403, """{"error":{"code":403,"status":"PERMISSION_DENIED","details":[{"reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}""")
        assertTrue(scope is DriveAuthRequiredException)
        assertFalse(scope is DriveTokenRejectedException)

        val other = DriveClient.errorFor(400, """{"error":{"code":400,"message":"Invalid field selection"}}""")
        assertTrue(other is DriveRejectedException)
        assertEquals("Google Drive refused the request (400): Invalid field selection", other.message)
        assertEquals(400, (other as DriveRejectedException).code)
    }

    @Test
    fun `signing certificate fingerprints are colon separated upper-case hex`() {
        assertEquals("A9:99:3E:36:47:06:81:6A:BA:3E:25:71:78:50:C2:6C:9C:D0:D8:9D", DriveAuth.fingerprint("abc".toByteArray()))
    }
}
