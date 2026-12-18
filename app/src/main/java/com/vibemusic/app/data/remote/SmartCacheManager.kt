package com.vibemusic.app.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class SmartCacheManager(private val context: Context) {

    private val cacheDir = File(context.filesDir, "smart_cache").apply { mkdirs() }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getCachedUri(remoteId: String?): String? {
        if (remoteId.isNullOrBlank()) return null
        val safe = remoteId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = cacheDir.listFiles()?.firstOrNull { it.nameWithoutExtension == safe && it.length() > 1024 }
        return file?.let {
            if (it.extension.equals("m4a", ignoreCase = true)) {
                Mp4SidxMerger.repairIfNeeded(it)
            }
            it.setLastModified(System.currentTimeMillis())
            it.toURI().toString()
        }
    }

    suspend fun cacheStreamIfEligible(
        remoteId: String?,
        streamUrl: String,
        limitMb: Int
    ): File? = withContext(Dispatchers.IO) {
        if (remoteId.isNullOrBlank() || !streamUrl.startsWith("http")) return@withContext null
        val safe = remoteId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val existing = cacheDir.listFiles()?.firstOrNull { it.nameWithoutExtension == safe && it.length() > 1024 }
        if (existing != null) {
            existing.setLastModified(System.currentTimeMillis())
            return@withContext existing
        }

        val isHls = streamUrl.contains(".m3u8") || streamUrl.contains("/playlist")
        val ext = if (isHls || streamUrl.contains("aac")) "m4a" else "mp3"
        val dest = File(cacheDir, "$safe.$ext")

        val ok = runCatching {
            if (isHls) {
                val m3u8 = httpClient.newCall(Request.Builder().url(streamUrl).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching false
                    resp.body?.string().orEmpty()
                }
                val segments = mutableListOf<String>()
                Regex("""#EXT-X-MAP:URI="([^"]+)"""").find(m3u8)?.groupValues?.getOrNull(1)?.let { segments.add(it) }
                m3u8.lines().forEach { line ->
                    val t = line.trim()
                    if (t.isNotEmpty() && !t.startsWith("#")) segments.add(t)
                }
                if (segments.isEmpty()) return@runCatching false
                FileOutputStream(dest).use { out ->
                    for (seg in segments) {
                        httpClient.newCall(Request.Builder().url(seg).build()).execute().use { r ->
                            if (!r.isSuccessful) return@runCatching false
                            r.body?.byteStream()?.copyTo(out)
                        }
                    }
                }
            } else {
                httpClient.newCall(Request.Builder().url(streamUrl).build()).execute().use { r ->
                    if (!r.isSuccessful) return@runCatching false
                    FileOutputStream(dest).use { out -> r.body?.byteStream()?.copyTo(out) }
                }
            }
            dest.exists() && dest.length() > 4096
        }.getOrDefault(false)

        if (!ok) {
            runCatching { dest.delete() }
            return@withContext null
        }
        if (dest.extension.equals("m4a", ignoreCase = true)) {
            Mp4SidxMerger.repairIfNeeded(dest)
        }

        evictIfNeeded(limitMb.toLong() * 1024L * 1024L)
        dest
    }

    private fun evictIfNeeded(maxBytes: Long) {
        val files = cacheDir.listFiles()?.toMutableList() ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        files.sortBy { it.lastModified() }
        for (f in files) {
            if (total <= maxBytes) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    fun getCacheSizeMb(): Float {
        val bytes = cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
        return bytes / (1024f * 1024f)
    }

    fun getCachedCount(): Int = cacheDir.listFiles()?.size ?: 0

    fun clearCache() {
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }
}
