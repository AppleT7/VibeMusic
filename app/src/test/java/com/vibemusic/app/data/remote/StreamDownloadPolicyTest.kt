package com.vibemusic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class StreamDownloadPolicyTest {
    @Test
    fun rangePlannerCreatesContiguousNonOverlappingChunks() {
        val total = 11L * 1024L * 1024L + 17L
        val ranges = StreamDownloadPolicy.planRanges(total, chunkSize = 4L * 1024L * 1024L, maxChunks = 4)

        assertTrue(ranges.size in 2..4)
        assertEquals(0L, ranges.first().start)
        assertEquals(total - 1L, ranges.last().endInclusive)
        ranges.zipWithNext().forEach { (left, right) ->
            assertEquals(left.endInclusive + 1L, right.start)
        }
        assertEquals(total, ranges.sumOf { it.endInclusive - it.start + 1L })
    }

    @Test
    fun rangePlannerSkipsSmallOrInvalidFiles() {
        assertTrue(StreamDownloadPolicy.planRanges(4L * 1024L * 1024L).isEmpty())
        assertTrue(StreamDownloadPolicy.planRanges(0L).isEmpty())
        assertTrue(StreamDownloadPolicy.planRanges(9L * 1024L * 1024L, maxChunks = 1).isEmpty())
    }

    @Test
    fun urlCacheExpiresAtTtlBoundary() {
        var now = 100L
        val cache = StreamUrlCache<String>(ttlMs = 500L, nowMs = { now })
        cache.put("video", "https://r1.googlevideo.com/audio")

        assertEquals("https://r1.googlevideo.com/audio", cache.get("video"))
        now = 599L
        assertEquals("https://r1.googlevideo.com/audio", cache.get("video"))
        now = 600L
        assertNull(cache.get("video"))
    }

    @Test
    fun urlCacheReplacesAndEvictsOldestEntry() {
        var now = 0L
        val cache = StreamUrlCache<String>(ttlMs = 1000L, maxEntries = 2, nowMs = { now })
        cache.put("a", "one")
        cache.put("b", "two")
        cache.get("a") // make a most recently used
        cache.put("c", "three")

        assertNull(cache.get("b"))
        assertEquals("one", cache.get("a"))
        assertEquals("three", cache.get("c"))
    }

    @Test
    fun unsupportedOrMismatchedRangeResponsesRequireSingleStreamFallback() {
        val requested = ByteRange(0L, 1023L)
        assertFalse(StreamDownloadPolicy.isValidPartialResponse(200, null, requested, 4096L))
        assertFalse(StreamDownloadPolicy.isValidPartialResponse(206, "bytes 0-1022/4096", requested, 4096L))
        assertFalse(StreamDownloadPolicy.isValidPartialResponse(206, "bytes 0-1023/8192", requested, 4096L))
        assertFalse(StreamDownloadPolicy.isValidPartialResponse(206, "invalid", requested, 4096L))
        assertTrue(StreamDownloadPolicy.isValidPartialResponse(206, "bytes 0-1023/4096", requested, 4096L))
        assertNull(StreamDownloadPolicy.parseContentRange("bytes */4096"))
    }

    @Test
    fun cleanTrackBaseNameAndUniqueFileAvoidVideoIds() {
        assertEquals(
            "5opka - Косарь",
            StreamDownloadPolicy.cleanTrackBaseName("5opka", "Косарь", "hbf1NKnQQlc")
        )
        assertEquals(
            "Artist Name - Song",
            StreamDownloadPolicy.cleanTrackBaseName("Artist: Name", "Song?...", "abc123")
        )
        val dir = Files.createTempDirectory("vm-clean-dl").toFile()
        try {
            val first = StreamDownloadPolicy.uniqueCleanFile(dir, "5opka - Косарь", "m4a")
            assertEquals("5opka - Косарь.m4a", first.name)
            first.writeBytes(byteArrayOf(1))
            val second = StreamDownloadPolicy.uniqueCleanFile(dir, "5opka - Косарь", "m4a")
            assertEquals("5opka - Косарь (2).m4a", second.name)
        } finally {
            dir.deleteRecursively()
        }
    }
}
