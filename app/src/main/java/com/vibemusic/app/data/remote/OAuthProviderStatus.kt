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
internal fun formatOAuthProviderProbeError(provider: String, error: Throwable): String {
    val detail = when (error) {
        is java.net.UnknownHostException ->
            "не удалось найти сервер Supabase. Проверьте интернет и сохранённый адрес сервера."
        is java.net.SocketTimeoutException ->
            "сервер Supabase не ответил вовремя. Проверьте подключение и повторите попытку."
        is java.net.ConnectException ->
            "не удалось подключиться к Supabase. Проверьте интернет."
        else -> error.message?.trim()?.takeIf { it.isNotEmpty() } ?: "неизвестная ошибка"
    }
    return "Не удалось проверить $provider OAuth в Supabase: $detail"
}
