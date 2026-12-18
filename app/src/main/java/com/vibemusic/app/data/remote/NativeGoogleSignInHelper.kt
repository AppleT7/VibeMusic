package com.vibemusic.app.data.remote

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.util.UUID

object NativeGoogleSignInHelper {
    /**
     * Launches the native Android Google Sign-In bottom sheet and returns Pair(idToken, rawNonce).
     */
    suspend fun getGoogleIdToken(activityContext: Context, webClientId: String): Result<Pair<String, String>> = runCatching {
        require(webClientId.isNotBlank()) { "Google Web Client ID не настроен" }
        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = sha256Hex(rawNonce)

        val cm = CredentialManager.create(activityContext)
        val googleOption = GetSignInWithGoogleOption.Builder(webClientId.trim())
            .setNonce(hashedNonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()
        val result = cm.getCredential(
            context = activityContext,
            request = request
        )
        val cred = result.credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleIdTokenCredential.createFrom(cred.data).idToken to rawNonce
        } else {
            error("Не удалось получить токен Google")
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isCancellation(error: Throwable?): Boolean {
        if (error == null) return false
        return error is GetCredentialCancellationException ||
            error.message?.contains("cancel", ignoreCase = true) == true
    }
}
