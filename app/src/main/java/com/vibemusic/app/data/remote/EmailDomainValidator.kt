package com.vibemusic.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class EmailValidationResult(
    val isValid: Boolean,
    val errorMessage: String = ""
)

object EmailDomainValidator {
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val EMAIL_REGEX = Regex(
        """^[A-Za-z0-9][A-Za-z0-9._%+\-]{0,62}[A-Za-z0-9_%+\-]?@[A-Za-z0-9][A-Za-z0-9.\-]{0,250}\.[A-Za-z]{2,24}$"""
    )

    private val DISPOSABLE_ROOTS = setOf(
        "tempmail", "temp-mail", "10minutemail", "guerrillamail", "mailinator",
        "yopmail", "sharklasers", "trashmail", "dispostable", "fakeinbox",
        "getnada", "maildrop", "mohmal", "emailondeck", "throwawaymail",
        "mintemail", "dropmail", "tempr", "spambox", "mailnesia"
    )

    internal fun validateSyntaxAndPolicy(rawEmail: String): EmailValidationResult? {
        val email = rawEmail.trim()
        if (email.isBlank() || !EMAIL_REGEX.matches(email) || email.contains("..")) {
            return EmailValidationResult(
                false,
                "Введите корректный адрес почты (например, name@gmail.com)."
            )
        }
        val domain = email.substringAfter("@").lowercase()
        val parts = domain.split(".")
        if (parts.size < 2 || parts.any { it.isBlank() }) {
            return EmailValidationResult(false, "Некорректный домен почты «$domain».")
        }
        val firstLabel = parts.first()
        val tld = parts.last()
        val typoSuggestion = detectProviderTypo(domain, firstLabel, tld, parts)
        if (typoSuggestion != null) {
            return EmailValidationResult(
                false,
                "Неверный домен «$domain» — похоже на опечатку (возможно, вы имели в виду $typoSuggestion?)."
            )
        }
        if (DISPOSABLE_ROOTS.any { root -> firstLabel == root || domain.contains(".$root.") || domain.startsWith("$root.") }) {
            return EmailValidationResult(
                false,
                "Временные почтовые сервисы («$domain») запрещены. Используйте постоянную почту."
            )
        }
        return null
    }

    suspend fun validate(rawEmail: String): EmailValidationResult = withContext(Dispatchers.IO) {
        validateSyntaxAndPolicy(rawEmail)?.let { return@withContext it }
        val domain = rawEmail.trim().substringAfter("@").lowercase()

        // 3. Live DNS MX Record check via Google DoH / Cloudflare DoH
        val mxStatus = checkDomainHasMx(domain)
        if (mxStatus == MxCheckStatus.INVALID_OR_MISSING) {
            return@withContext EmailValidationResult(
                false,
                "Домен «$domain» не существует или не принимает письма (нет MX-записи). Проверьте адрес."
            )
        }

        EmailValidationResult(true)
    }

    private fun detectProviderTypo(domain: String, firstLabel: String, tld: String, parts: List<String>): String? {
        if (parts.size == 2) {
            when (firstLabel) {
                "gmail" -> if (domain != "gmail.com") return "gmail.com"
                "gamil", "gmial", "gmai", "gnail", "gmaill", "gimail", "gmsil", "gmal", "gmaiil" -> return "gmail.com"
                "googlemail" -> if (domain != "googlemail.com") return "googlemail.com"
                "yandex" -> if (domain !in setOf("yandex.ru", "yandex.com", "yandex.by", "yandex.kz", "yandex.ua")) return "yandex.ru"
                "yande", "yadnex", "yndex", "yamdex" -> return "yandex.ru"
                "ya" -> if (domain != "ya.ru") return "ya.ru"
                "mail" -> if (domain !in setOf("mail.ru", "mail.com")) return "mail.ru"
                "maill", "mial", "mal" -> if (tld == "ru") return "mail.ru"
                "bk" -> if (domain != "bk.ru") return "bk.ru"
                "list" -> if (domain != "list.ru") return "list.ru"
                "inbox" -> if (domain != "inbox.ru") return "inbox.ru"
                "rambler" -> if (domain != "rambler.ru") return "rambler.ru"
                "icloud" -> if (domain != "icloud.com") return "icloud.com"
                "outlook" -> if (domain != "outlook.com") return "outlook.com"
                "hotmail" -> if (domain != "hotmail.com") return "hotmail.com"
                "proton" -> if (domain != "proton.me") return "proton.me"
                "protonmail" -> if (domain != "protonmail.com") return "protonmail.com"
                "vk" -> if (domain != "vk.com") return "vk.com"
            }
        }
        return null
    }

    private enum class MxCheckStatus { VALID, INVALID_OR_MISSING, NETWORK_UNAVAILABLE }

    private fun checkDomainHasMx(domain: String): MxCheckStatus {
        val enc = URLEncoder.encode(domain, "UTF-8")
        val googleRes = queryDoh("https://dns.google/resolve?name=$enc&type=MX", sendJsonHeader = false)
        if (googleRes != MxCheckStatus.NETWORK_UNAVAILABLE) return googleRes
        return queryDoh("https://cloudflare-dns.com/dns-query?name=$enc&type=MX", sendJsonHeader = true)
    }

    private fun queryDoh(url: String, sendJsonHeader: Boolean): MxCheckStatus {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .apply { if (sendJsonHeader) header("Accept", "application/dns-json") }
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use MxCheckStatus.NETWORK_UNAVAILABLE
                val obj = JSONObject(resp.body?.string().orEmpty())
                val status = obj.optInt("Status", -1)
                if (status == 3) return@use MxCheckStatus.INVALID_OR_MISSING // NXDOMAIN
                if (status != 0) return@use MxCheckStatus.INVALID_OR_MISSING
                val answers = obj.optJSONArray("Answer") ?: return@use MxCheckStatus.INVALID_OR_MISSING
                for (i in 0 until answers.length()) {
                    val ans = answers.optJSONObject(i) ?: continue
                    val type = ans.optInt("type", 0)
                    val data = ans.optString("data").trim()
                    // RFC 7505 Null MX ("0 .") means domain explicitly does NOT accept email
                    if (type == 15 && data.isNotBlank() && data != "0 .") {
                        return@use MxCheckStatus.VALID
                    }
                }
                MxCheckStatus.INVALID_OR_MISSING
            }
        }.getOrDefault(MxCheckStatus.NETWORK_UNAVAILABLE)
    }
}
