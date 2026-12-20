package com.vibemusic.app.data.remote

/** Distinguishes a disabled OAuth provider from a failed settings request. */
internal sealed interface OAuthProviderStatusResult {
    data class Available(val enabled: Boolean) : OAuthProviderStatusResult
    data class Failed(val reason: String) : OAuthProviderStatusResult
}

internal fun interpretOAuthProviderStatus(
    httpCode: Int,
    providerEnabled: Boolean?,
    responseError: String?
): OAuthProviderStatusResult {
    if (httpCode !in 200..299) {
        return OAuthProviderStatusResult.Failed(
            responseError?.trim()?.takeIf { it.isNotEmpty() } ?: "HTTP $httpCode"
        )
    }

    return providerEnabled?.let { OAuthProviderStatusResult.Available(it) }
        ?: OAuthProviderStatusResult.Failed(
            "Supabase не вернул статус внешнего OAuth-провайдера."
        )
}
