package com.vibemusic.app.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val version: String,
    val apkUrl: String,
    val sha256: String,
    val releaseNotes: String
)

sealed class UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdateManager {
    const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    private const val RELEASE_API = "https://api.github.com/repos/AppleT7/VibeMusic/releases/latest"
    private val sha256Pattern = Regex("^sha256:([0-9a-fA-F]{64})$")

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(currentVersion: String): AppUpdateInfo? {
        return (checkForUpdateDetailed(currentVersion) as? UpdateCheckResult.Available)?.info
    }

    suspend fun checkForUpdateDetailed(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "VibeMusic-Android")
                .build()

            val release = http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("Не удалось проверить обновления (${response.code})")
                }
                JSONObject(response.body?.string().orEmpty())
            }

            if (release.optBoolean("draft") || release.optBoolean("prerelease")) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val version = release.optString("tag_name").removePrefix("v").trim()
            if (version.isBlank() || !isNewerVersion(version, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val assets = release.optJSONArray("assets")
                ?: return@withContext UpdateCheckResult.Error("Обновление ещё собирается")
            var apkUrl = ""
            var expectedSha256 = ""
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.optString("name") != "VibeMusic-Android.apk") continue
                apkUrl = asset.optString("browser_download_url")
                val digestMatch = sha256Pattern.matchEntire(asset.optString("digest"))
                expectedSha256 = digestMatch?.groupValues?.getOrNull(1).orEmpty().lowercase()
                break
            }

            if (!apkUrl.startsWith("https://") || expectedSha256.length != 64) {
                return@withContext UpdateCheckResult.Error("Файл обновления пока недоступен")
            }

            UpdateCheckResult.Available(
                AppUpdateInfo(
                    version = version,
                    apkUrl = apkUrl,
                    sha256 = expectedSha256,
                    releaseNotes = release.optString("body").trim().take(1200)
                )
            )
        } catch (_: Exception) {
            UpdateCheckResult.Error("Не удалось проверить обновления")
        }
    }

    fun enqueueDownload(context: Context, update: AppUpdateInfo): Long {
        val request = DownloadManager.Request(Uri.parse(update.apkUrl))
            .setTitle("VibeMusic ${update.version}")
            .setDescription("Загрузка обновления приложения")
            .setMimeType(APK_MIME_TYPE)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                "VibeMusic-${update.version}.apk"
            )

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return manager.enqueue(request)
    }

    fun verifyDownloadedFile(context: Context, uri: Uri, expectedSha256: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(uri) ?: return false
        input.use { stream ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual.equals(expectedSha256, ignoreCase = true)
    }

    private val STRICT_SEMVER = Regex("^v?(\\d+(?:\\.\\d+){1,3})$", RegexOption.IGNORE_CASE)

    internal fun isNewerVersion(candidate: String, current: String): Boolean =
        compareSemver(candidate, current)

    fun compareSemver(candidate: String?, current: String?): Boolean {
        val nextMatch = STRICT_SEMVER.matchEntire(candidate?.trim().orEmpty()) ?: return false
        val curMatch = STRICT_SEMVER.matchEntire(current?.trim().orEmpty()) ?: return false
        val candidateParts = nextMatch.groupValues[1].split('.').mapNotNull { it.toLongOrNull() }
        val currentParts = curMatch.groupValues[1].split('.').mapNotNull { it.toLongOrNull() }
        if (candidateParts.size !in 2..4 || currentParts.size !in 2..4) return false

        for (index in 0 until maxOf(candidateParts.size, currentParts.size)) {
            val next = candidateParts.getOrElse(index) { 0L }
            val installed = currentParts.getOrElse(index) { 0L }
            if (next != installed) return next > installed
        }
        return false
    }
}
