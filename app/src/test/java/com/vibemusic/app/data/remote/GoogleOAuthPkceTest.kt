package com.vibemusic.app.data.remote

import java.security.MessageDigest
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleOAuthPkceTest {
    @Test
    fun verifierAndChallengeUseRfc7636S256Encoding() {
        val pair = createGoogleOAuthPkcePair()
        assertTrue(pair.verifier.matches(Regex("^[A-Za-z0-9_-]{43}$")))
        assertTrue(pair.challenge.matches(Regex("^[A-Za-z0-9_-]{43}$")))

        val expected = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256")
                .digest(pair.verifier.toByteArray(Charsets.US_ASCII))
        )
        assertEquals(expected, pair.challenge)
        assertNotEquals(pair.verifier, pair.challenge)
    }

    @Test
    fun everyLoginAttemptGetsANewVerifierAndChallenge() {
        val first = createGoogleOAuthPkcePair()
        val second = createGoogleOAuthPkcePair()
        assertNotEquals(first.verifier, second.verifier)
        assertNotEquals(first.challenge, second.challenge)
    }

    @Test
    fun onlyTheExactAndroidAuthCallbackIsAccepted() {
        assertTrue(isGoogleOAuthCallback(
            "android.intent.action.VIEW", "vibemusic", "auth", "/callback"
        ))
        assertFalse(isGoogleOAuthCallback(
            "android.intent.action.VIEW", "vibemusic", "auth", "/"
        ))
        assertFalse(isGoogleOAuthCallback(
            "android.intent.action.VIEW", "vibemusic", "auth", "/callback/extra"
        ))
        assertFalse(isGoogleOAuthCallback(
            "android.intent.action.VIEW", "https", "auth", "/callback"
        ))
        assertFalse(isGoogleOAuthCallback(
            "android.intent.action.SEND", "vibemusic", "auth", "/callback"
        ))
    }

    @Test
    fun googleAuthorizeUrlContainsOnlyThePkceChallenge() {
        val pair = createGoogleOAuthPkcePair()
        val url = SupabaseSocialClient().buildGoogleOAuthUrl(
            "https://example.supabase.co/",
            pair.challenge
        )
        assertTrue(url.contains("provider=google"))
        assertTrue(url.contains("code_challenge=${pair.challenge}"))
        assertTrue(url.contains("code_challenge_method=s256"))
        assertFalse(url.contains("code_verifier"))
        assertFalse(url.contains(pair.verifier))
        assertTrue(url.contains("redirect_to=vibemusic%3A%2F%2Fauth%2Fcallback"))
    }
}
