package com.vibemusic.app.data.remote

import java.io.File

/**
 * Small pure-JVM policies shared by the stream downloader and its offline unit tests.
 */
internal data class ByteRange(val start: Long, val endInclusive: Long)

internal data class ParsedContentRange(
    val start: Long,
    val endInclusive: Long,
    val totalLength: Long
)

internal object StreamDownloadPolicy {
    private val contentRangePattern = Regex("^bytes (\\d+)-(\\d+)/(\\d+)$", RegexOption.IGNORE_CASE)
    private val illegalFilenameChars = Regex("[\\\\/:*?\"<>|]")
    private val multiSpace = Regex("\\s+")

    fun cleanTrackBaseName(
        artist: String,
        title: String,
        fallbackId: String,
        maxLen: Int = 80
    ): String {
        val cleanArtist = artist.trim()
        val cleanTitle = title.trim()
        val raw = when {
            cleanArtist.isNotEmpty() && cleanTitle.isNotEmpty() -> "$cleanArtist - $cleanTitle"
            cleanTitle.isNotEmpty() -> cleanTitle
            cleanArtist.isNotEmpty() -> cleanArtist
            else -> fallbackId
        }
        val cleaned = raw
            .replace(illegalFilenameChars, " ")
            .replace(multiSpace, " ")
            .trim()
            .trimEnd('.', ' ')
            .take(maxLen)
            .trim()
            .trimEnd('.', ' ')
        return cleaned.ifEmpty { fallbackId.trim().ifEmpty { "track" } }
    }

    fun uniqueCleanFile(dir: File, baseName: String, ext: String): File {
        val cleanExt = ext.trim().trimStart('.').lowercase().ifEmpty { "m4a" }
        val cleanBase = baseName
            .replace(illegalFilenameChars, " ")
            .replace(multiSpace, " ")
            .trim()
            .trimEnd('.', ' ')
            .ifEmpty { "track" }
        val primary = File(dir, "$cleanBase.$cleanExt")
        if (!primary.exists()) return primary
        for (index in 2..999) {
            val candidate = File(dir, "$cleanBase ($index).$cleanExt")
            if (!candidate.exists()) return candidate
        }
        return File(dir, "$cleanBase (${System.currentTimeMillis() % 10000}).$cleanExt")
    }

    fun planRanges(
        contentLength: Long,
        chunkSize: Long = 4L * 1024L * 1024L,
        maxChunks: Int = 4
    ): List<ByteRange> {
        if (contentLength <= chunkSize || chunkSize <= 0L || maxChunks < 2) return emptyList()
        val count = minOf(maxChunks.toLong(), (contentLength + chunkSize - 1L) / chunkSize).toInt()
        val balancedSize = (contentLength + count - 1L) / count
        return buildList {
            var start = 0L
            while (start < contentLength) {
                val end = minOf(contentLength - 1L, start + balancedSize - 1L)
                add(ByteRange(start, end))
                start = end + 1L
            }
        }
    }

    fun parseContentRange(header: String?): ParsedContentRange? {
        val match = contentRangePattern.matchEntire(header?.trim().orEmpty()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        if (start > end || total <= end) return null
        return ParsedContentRange(start, end, total)
    }

    fun isValidPartialResponse(
        statusCode: Int,
        contentRange: String?,
        requested: ByteRange,
        totalLength: Long
    ): Boolean {
        if (statusCode != 206) return false
        val parsed = parseContentRange(contentRange) ?: return false
        return parsed.start == requested.start &&
            parsed.endInclusive == requested.endInclusive &&
            parsed.totalLength == totalLength
    }
}

/** Thread-safe bounded TTL cache; the clock is injectable for deterministic tests. */
internal class StreamUrlCache<T>(
    private val ttlMs: Long = 180_000L,
    private val maxEntries: Int = 64,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    private data class Entry<T>(val value: T, val expiresAt: Long)
    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry<T>>(16, 0.75f, true)

    fun get(key: String): T? = synchronized(lock) {
        val entry = entries[key] ?: return@synchronized null
        if (nowMs() >= entry.expiresAt) {
            entries.remove(key)
            null
        } else entry.value
    }

    fun put(key: String, value: T) = synchronized(lock) {
        if (key.isBlank() || ttlMs <= 0L) return@synchronized
        entries[key] = Entry(value, nowMs() + ttlMs)
        while (entries.size > maxEntries.coerceAtLeast(1)) {
            entries.entries.iterator().run { next(); remove() }
        }
    }

    fun remove(key: String) = synchronized(lock) { entries.remove(key); Unit }
    fun clear() = synchronized(lock) { entries.clear() }
}
