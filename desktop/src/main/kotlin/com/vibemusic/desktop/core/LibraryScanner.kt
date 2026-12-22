package com.vibemusic.desktop.core

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.logging.Level
import java.util.logging.Logger

object LibraryScanner {
    private val extensions = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "webm", "wma", "aiff", "aif")
    private const val UNKNOWN_DURATION_MIN_BYTES = 300_000L
    private const val UNKNOWN_PCM_MIN_BYTES = 2_000_000L
    private val dawProjectExtensions = setOf("flp", "als", "aup", "aup3", "rpp", "cpr", "ptx", "fst", "fsc")
    private val productionFolderExactNames = setOf(
        "fl studio", "ableton", "audacity", "reaper", "cubase", "logic pro",
        "edison", "slicex", "directwave", "newtime", "newtone", "vocodex",
        "gross beat", "harmor", "maximus", "sytrus", "soundgoodizer", "fpc",
        "flex", "ogun", "peaks", "zgameeditor visualizer", "mobile rack fx",
        "биты", "beats", "звуки", "sfx", "fx", "soundpack", "sample pack",
        "samplepack", "samples", "сэмплы", "loops", "лупы", "stems", "стемы",
        "дорожки", "drumkit", "drum kit", "drumkits", "one-shot", "oneshot",
        "foley", "openhats", "hihats", "kicks", "snares", "808", "808s",
        "claps", "perc", "percs", "crash", "risers", "project", "проекты",
        "sliced audio", "recorded", "temp", "cache", "backups", "backup"
    )
    private val productionFolderSubstrings = listOf(
        " kit", "kit ", " кит", "кит ", "soundpack", "sample pack",
        "drumkit", "fruity ", "cymatics"
    )

    fun isProductionOrKitDirectory(dir: File): Boolean {
        val name = dir.name.trim().lowercase()
        if (name in productionFolderExactNames) return true
        if (productionFolderSubstrings.any { name.contains(it) }) return true
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return false
        return children.any { child ->
            child.isFile && child.extension.lowercase() in dawProjectExtensions
        }
    }

    init {
        // Silence noisy org.jaudiotagger JUL logs on unusual/DAW-exported audio chunks.
        runCatching { Logger.getLogger("org.jaudiotagger").level = Level.OFF }
    }

    fun scan(
        folders: List<String>,
        minDurationMs: Long = 35_000L,
        hiddenPaths: Set<String> = emptySet(),
        excludeProductionFolders: Boolean = true,
        excludedFolders: Set<String> = emptySet()
    ): List<LocalTrack> {
        val out = mutableListOf<LocalTrack>()
        val cacheDir = File(System.getProperty("user.home"), ".vibemusic/artwork").apply { mkdirs() }
        val normalizedHidden = hiddenPaths.flatMap { path ->
            buildList {
                add(path)
                runCatching { File(path).canonicalPath }.getOrNull()?.let(::add)
                runCatching { File(path).absolutePath }.getOrNull()?.let(::add)
            }
        }.toSet()
        val normalizedExcludedFolders = excludedFolders.flatMap { path ->
            buildList {
                add(path)
                runCatching { File(path).canonicalPath }.getOrNull()?.let(::add)
                runCatching { File(path).absolutePath }.getOrNull()?.let(::add)
            }
        }.toSet()
        folders.map { File(it) }.filter { it.exists() }.forEach { root ->
            val rootCanon = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
            root.walkTopDown()
                .onEnter { dir ->
                    if (dir.name.startsWith(".")) return@onEnter false
                    val dirAbs = dir.absolutePath
                    val dirCanon = runCatching { dir.canonicalPath }.getOrDefault(dirAbs)
                    if (dirAbs in normalizedExcludedFolders || dirCanon in normalizedExcludedFolders) return@onEnter false
                    val isRoot = dirCanon == rootCanon
                    if (!isRoot && excludeProductionFolders && isProductionOrKitDirectory(dir)) return@onEnter false
                    true
                }
                .filter { it.isFile && it.extension.lowercase() in extensions }
                .take(5000)
                .forEach { file ->
                    val abs = file.absolutePath
                    val canon = runCatching { file.canonicalPath }.getOrDefault(abs)
                    if (abs in normalizedHidden || canon in normalizedHidden) return@forEach
                    if (minDurationMs > 0L && file.extension.equals("wav", ignoreCase = true)) {
                        val wavDur = readWavDurationMs(file)
                        if (wavDur in 1L until minDurationMs) return@forEach
                        if (wavDur <= 0L && file.length() < UNKNOWN_PCM_MIN_BYTES) return@forEach
                    }
                    val track = readTrack(file, cacheDir)
                    if (minDurationMs > 0L) {
                        val dur = track.durationMs
                        val minBytes = if (file.extension.lowercase() in setOf("wav", "aiff", "aif")) {
                            UNKNOWN_PCM_MIN_BYTES
                        } else {
                            UNKNOWN_DURATION_MIN_BYTES
                        }
                        if (dur in 1L until minDurationMs) return@forEach
                        if (dur <= 0L && file.length() < minBytes) return@forEach
                    }
                    out += track
                }
        }
        return out.distinctBy { it.path }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist + " " + it.title })
    }

    private val legacyIdSuffixPatterns = listOf(
        Regex("""\s*\[[A-Za-z0-9_-]{6,}\]\s*$"""),
        Regex("""_(?:sc|itunes|rt)_[A-Za-z0-9_-]+\s*$"""),
        Regex("""_[A-Za-z0-9_-]{11}\s*$""")
    )

    fun cleanFallbackFileName(rawName: String): String {
        var cleaned = rawName.trim()
        for (pattern in legacyIdSuffixPatterns) {
            cleaned = cleaned.replace(pattern, "").trim()
        }
        return cleaned.ifBlank { rawName.trim() }
    }

    private fun readTrack(file: File, cacheDir: File): LocalTrack {
        val fallback = cleanFallbackFileName(file.nameWithoutExtension)
        val dash = fallback.indexOf(" - ")
        val fallbackArtist = if (dash > 0) fallback.substring(0, dash).trim() else "Неизвестный исполнитель"
        val fallbackTitle = if (dash > 0) fallback.substring(dash + 3).trim() else fallback.trim()
        var title = fallbackTitle
        var artist = fallbackArtist
        var album = ""
        var durationMs = 0L
        var artworkPath: String? = null
        if (file.extension.equals("wav", ignoreCase = true)) {
            // Avoid jaudiotagger WavTagReader hangs/spam on FL Studio sample chunks (smpl/inst/acid/adtl).
            durationMs = readWavDurationMs(file)
        } else {
            runCatching {
                val af = AudioFileIO.read(file)
                val tag = af.tag
                if (tag != null) {
                    tag.getFirst(FieldKey.TITLE).takeIf { it.isNotBlank() }?.let { title = it.trim() }
                    tag.getFirst(FieldKey.ARTIST).takeIf { it.isNotBlank() }?.let { artist = it.trim() }
                    tag.getFirst(FieldKey.ALBUM).takeIf { it.isNotBlank() }?.let { album = it.trim() }
                    val art = runCatching { tag.firstArtwork }.getOrNull()
                    if (art != null && art.binaryData != null && art.binaryData.isNotEmpty()) {
                        val ext = when (art.mimeType?.lowercase()) {
                            "image/png" -> "png"
                            else -> "jpg"
                        }
                        val hash = md5(art.binaryData)
                        val artFile = File(cacheDir, "$hash.$ext")
                        if (!artFile.exists()) runCatching { artFile.writeBytes(art.binaryData) }
                        if (artFile.exists()) artworkPath = artFile.absolutePath
                    }
                }
                durationMs = (af.audioHeader?.trackLength ?: 0) * 1000L
            }
        }
        return LocalTrack(
            id = "local:" + md5(file.absolutePath.toByteArray()),
            path = file.absolutePath,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkPath = artworkPath
        )
    }

    /** Lightweight RIFF/WAVE + NIST SPHERE duration parser for WAV tracks and FL Studio sample kits. */
    fun readWavDurationMs(file: File): Long = runCatching {
        if (!file.isFile || file.length() < 44L) return@runCatching 0L
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            val magic = String(header, 0, 7, Charsets.US_ASCII)
            if (magic == "NIST_1A") {
                val len = raf.length().coerceAtMost(2048L).toInt()
                val buf = ByteArray(len)
                raf.seek(0L)
                raf.readFully(buf)
                val text = String(buf, Charsets.US_ASCII)
                val sampleRate = Regex("""sample_rate\s+-i\s+(\d+)""").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val sampleCount = Regex("""sample_count\s+-i\s+(\d+)""").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                if (sampleRate > 0L && sampleCount > 0L) {
                    return@runCatching (sampleCount * 1000L) / sampleRate
                }
                val channels = Regex("""channel_count\s+-i\s+(\d+)""").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 2L
                val bytesPerSample = Regex("""sample_n_bytes\s+-i\s+(\d+)""").find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 2L
                val hdrSize = text.lines().getOrNull(1)?.trim()?.toLongOrNull() ?: 1024L
                val payloadBytes = (raf.length() - hdrSize).coerceAtLeast(0L)
                val byteRate = sampleRate * channels * bytesPerSample
                return@runCatching if (byteRate > 0L) (payloadBytes * 1000L) / byteRate else 0L
            }
            if (String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(header, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) return@runCatching 0L

            var byteRate = 0L
            var dataSize = 0L
            val chunkHdr = ByteArray(8)
            var pos = 12L
            val fileLen = raf.length()
            while (pos + 8L <= fileLen) {
                raf.seek(pos)
                raf.readFully(chunkHdr)
                val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                val chunkSize = readLeUInt32(chunkHdr, 4)
                val dataStart = pos + 8L
                if (chunkId == "fmt " && chunkSize >= 16L && dataStart + 12L <= fileLen) {
                    val fmt = ByteArray(16)
                    raf.readFully(fmt)
                    byteRate = readLeUInt32(fmt, 8)
                } else if (chunkId == "data") {
                    dataSize = chunkSize.coerceAtMost((fileLen - dataStart).coerceAtLeast(0L))
                    if (byteRate > 0L) break
                }
                val padded = chunkSize + (chunkSize and 1L)
                if (padded <= 0L) break
                pos = dataStart + padded
            }
            if (byteRate > 0L && dataSize > 0L) {
                (dataSize * 1000L) / byteRate
            } else 0L
        }
    }.getOrDefault(0L)

    private fun readLeUInt32(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)

    private fun md5(bytes: ByteArray): String {
        val d = MessageDigest.getInstance("MD5").digest(bytes)
        return d.joinToString("") { "%02x".format(it) }
    }
}
