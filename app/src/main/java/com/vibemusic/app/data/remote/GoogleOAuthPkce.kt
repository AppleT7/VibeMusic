package com.vibemusic.app.data.remote

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

internal data class GoogleOAuthPkcePair(
    val verifier: String,
    val challenge: String
)

/**
 * Creates the RFC 7636 S256 verifier/challenge pair used by the browser fallback.
 * The verifier is stored locally for one callback and is never placed in the URL.
 */
internal fun createGoogleOAuthPkcePair(
    random: SecureRandom = SecureRandom()
): GoogleOAuthPkcePair {
    val bytes = ByteArray(32).also(random::nextBytes)
    val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(verifier.toByteArray(Charsets.US_ASCII))
    val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    return GoogleOAuthPkcePair(verifier = verifier, challenge = challenge)
}

internal fun isGoogleOAuthCallback(
    action: String?,
    scheme: String?,
    host: String?,
    path: String?
): Boolean =
    action == "android.intent.action.VIEW" &&
        scheme == "vibemusic" &&
        host == "auth" &&
        path == "/callback"
