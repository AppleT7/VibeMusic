package com.vibemusic.app.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class SmartCacheManager(private val context: Context) {

    private val cacheDir = File(context.filesDir, "smart_cache").apply { mkdirs() }
    private val cacheMutex = Mutex()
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
        cacheMutex.withLock {
            val existing = cacheDir.listFiles()?.firstOrNull { it.nameWithoutExtension == safe && it.length() > 1024 }
            if (existing != null) {
                existing.setLastModified(System.currentTimeMillis())
                return@withLock existing
            }

            val isHls = StreamCandidatePolicy.isHlsUrl(streamUrl)
            val isM4a = isHls ||
                streamUrl.contains("aac", ignoreCase = true) ||
                streamUrl.contains("mime=audio%2fmp4", ignoreCase = true) ||
                streamUrl.contains("mime=audio/mp4", ignoreCase = true) ||
                streamUrl.contains("googlevideo.com", ignoreCase = true)
            val ext = if (isM4a) "m4a" else "mp3"
            val dest = File(cacheDir, "$safe.$ext")
            val part = File(cacheDir, "$safe.$ext.part")

            val streamUa = StreamHttpConfig.userAgentForUrl(streamUrl)
            val ok = runCatching {
                part.delete()
                if (isHls) {
                    val m3u8 = httpClient.newCall(
                        Request.Builder()
                            .url(streamUrl)
                            .header("User-Agent", streamUa)
                            .build()
                    ).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching false
                        resp.body?.string().orEmpty()
                    }
                    val baseUrl = streamUrl.toHttpUrlOrNull()
                    fun resolveSegment(raw: String): String {
                        val trimmed = raw.trim()
                        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
                        return baseUrl?.resolve(trimmed)?.toString() ?: trimmed
                    }
                    val segments = mutableListOf<String>()
                    Regex("""#EXT-X-MAP:URI="([^"]+)"""").find(m3u8)?.groupValues?.getOrNull(1)?.let { segments.add(resolveSegment(it)) }
                    m3u8.lines().forEach { line ->
                        val t = line.trim()
                        if (t.isNotEmpty() && !t.startsWith("#")) segments.add(resolveSegment(t))
                    }
                    if (segments.isEmpty()) return@runCatching false
                    FileOutputStream(part).use { out ->
                        for (seg in segments) {
                            httpClient.newCall(
                                Request.Builder()
                                    .url(seg)
                                    .header("User-Agent", streamUa)
                                    .build()
                            ).execute().use { r ->
                                if (!r.isSuccessful) return@runCatching false
                                val bytes = r.body?.bytes() ?: return@runCatching false
                                if (bytes.isEmpty()) return@runCatching false
                                out.write(bytes)
                            }
                        }
                    }
                    part.length() > 4096L
                } else {
                    httpClient.newCall(
                        Request.Builder()
                            .url(streamUrl)
                            .header("User-Agent", streamUa)
                            .build()
                    ).execute().use { r ->
                        if (!r.isSuccessful) return@runCatching false
                        val body = r.body ?: return@runCatching false
                        val expectedLen = body.contentLength()
                        var readTotal = 0L
                        FileOutputStream(part).use { out ->
                            body.byteStream().use { input ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                    readTotal += n
                                }
                            }
                        }
                        readTotal > 4096L && (expectedLen <= 0L || readTotal >= expectedLen * 95L / 100L)
                    }
                }
            }.getOrDefault(false)

            if (!ok) {
                runCatching { part.delete() }
                return@withLock null
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
            if (dest.extension.equals("m4a", ignoreCase = true)) {
                Mp4SidxMerger.repairIfNeeded(dest)
            }

            evictIfNeeded(limitMb.toLong() * 1024L * 1024L)
            dest
        }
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
