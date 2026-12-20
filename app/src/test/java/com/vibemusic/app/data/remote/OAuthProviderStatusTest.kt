package com.vibemusic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class OAuthProviderStatusTest {
    @Test
    fun successfulResponseReportsEnabledProvider() {
        assertEquals(
            OAuthProviderStatusResult.Available(true),
            interpretOAuthProviderStatus(200, true, null)
        )
    }

    @Test
    fun successfulResponseReportsExplicitlyDisabledProvider() {
        assertEquals(
            OAuthProviderStatusResult.Available(false),
            interpretOAuthProviderStatus(200, false, null)
        )
    }

    @Test
    fun unauthorizedSettingsRequestIsNotMisreportedAsDisabledProvider() {
        assertEquals(
            OAuthProviderStatusResult.Failed("Invalid API key"),
            interpretOAuthProviderStatus(401, null, "Invalid API key")
        )
    }

    @Test
    fun serverFailurePreservesUsefulResponseMessage() {
        assertEquals(
            OAuthProviderStatusResult.Failed("Service unavailable"),
            interpretOAuthProviderStatus(503, null, "Service unavailable")
        )
    }

    @Test
    fun successfulResponseWithoutProviderFlagIsAConfigurationResponseError() {
        assertEquals(
            OAuthProviderStatusResult.Failed("Supabase не вернул статус внешнего OAuth-провайдера."),
            interpretOAuthProviderStatus(200, null, null)
        )
    }

    @Test
    fun emptyHttpErrorFallsBackToStatusCode() {
        assertEquals(
            OAuthProviderStatusResult.Failed("HTTP 429"),
            interpretOAuthProviderStatus(429, null, " ")
        )
    }
    @Test
    fun unknownHostErrorExplainsThatSupabaseAddressCouldNotBeResolved() {
        val message = formatOAuthProviderProbeError("Google", java.net.UnknownHostException("raw host"))
        assertEquals(
            "Не удалось проверить Google OAuth в Supabase: не удалось найти сервер Supabase. Проверьте интернет и сохранённый адрес сервера.",
            message
        )
    }

    @Test
    fun timeoutErrorSuggestsRetryingTheConnection() {
        val message = formatOAuthProviderProbeError("Apple", java.net.SocketTimeoutException("timeout"))
        assertEquals(
            "Не удалось проверить Apple OAuth в Supabase: сервер Supabase не ответил вовремя. Проверьте подключение и повторите попытку.",
            message
        )
    }

    @Test
    fun otherProviderErrorsKeepTheirUsefulDetail() {
        val message = formatOAuthProviderProbeError("Google", IllegalStateException("Invalid API key"))
        assertEquals(
            "Не удалось проверить Google OAuth в Supabase: Invalid API key",
            message
        )
    }

}
