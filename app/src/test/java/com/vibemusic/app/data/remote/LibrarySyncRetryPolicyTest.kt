package com.vibemusic.app.data.remote

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySyncRetryPolicyTest {
    @Test
    fun transportFailuresRemainPending() {
        assertEquals("pending", librarySyncFailureStatus(IOException("connection reset")))
        assertEquals("pending", librarySyncFailureStatus(SocketTimeoutException("timed out")))
        assertEquals("pending", librarySyncFailureStatus(UnknownHostException("DNS failed")))
    }

    @Test
    fun transientHttpResponsesRemainPending() {
        listOf(401, 404, 408, 425, 429, 500, 502, 503).forEach { status ->
            assertEquals("HTTP $status", "pending", librarySyncFailureStatus(Exception(), status))
        }
    }

    @Test
    fun permanentClientAndConflictErrorsAreBlockedForReconciliation() {
        listOf(400, 403, 409, 422).forEach { status ->
            assertEquals("HTTP $status", "blocked", librarySyncFailureStatus(Exception(), status))
        }
        assertEquals("blocked", librarySyncFailureStatus(IllegalStateException("invalid payload")))
    }
}
