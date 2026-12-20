package com.vibemusic.desktop.net

import java.net.InetAddress
import java.security.SecureRandom
import java.util.Base64

internal data class GoogleOAuthCallbackRoute(
    val path: String,
    val redirectUri: String
)

/**
 * Supabase Auth owns the provider OAuth state and does not promise to echo a custom
 * query parameter supplied to /auth/v1/authorize. Bind each desktop login to a
 * fresh, unguessable loopback callback path instead.
 */
internal fun newGoogleOAuthCallbackRoute(
    random: SecureRandom = SecureRandom()
): GoogleOAuthCallbackRoute {
    val nonceBytes = ByteArray(24).also(random::nextBytes)
    val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes)
    val path = "/auth/callback/$nonce"
    return GoogleOAuthCallbackRoute(
        path = path,
        redirectUri = "http://127.0.0.1:43821$path"
    )
}

/**
 * Only the exact one-time callback path on the local machine may complete sign-in.
 */
internal fun isTrustedGoogleOAuthCallback(
    remoteAddress: InetAddress,
    requestPath: String,
    expectedPath: String
): Boolean = remoteAddress.isLoopbackAddress &&
    expectedPath.startsWith("/auth/callback/") &&
    requestPath == expectedPath
