package com.vibemusic.app.data.remote

import java.io.IOException

/**
 * Chooses whether a failed push remains eligible for retry on the next manual sync.
 *
 * Socket timeouts, DNS failures and other transport I/O errors have no authoritative
 * server response, so they must not permanently block a durable outbox operation.
 */
internal fun librarySyncFailureStatus(
    failure: Throwable,
    httpStatusCode: Int? = null
): String {
    if (failure is IOException) return "pending"

    return when {
        httpStatusCode != null && httpStatusCode in setOf(401, 404, 408, 425, 429) -> "pending"
        httpStatusCode != null && httpStatusCode >= 500 -> "pending"
        else -> "blocked"
    }
}
