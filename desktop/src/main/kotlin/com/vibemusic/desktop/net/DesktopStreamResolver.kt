package com.vibemusic.desktop.net

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.concurrent.Callable
import java.util.concurrent.Executors

data class ParsedHlsPlaylist(
    val initUrl: String?,
    val encrypted: Boolean,
    val segments: List<String>,
    val totalDurationSec: Double = 0.0
)

object DesktopStreamResolver {

    private val encryptedRegex = Regex("""/(cbcs|cenc|fairplay|widevine|playready)/""", RegexOption.IGNORE_CASE)
    private val hlsRegex = Regex("""^https?://.+\.m3u8(\?|$)""", RegexOption.IGNORE_CASE)
    private val previewRegex = Regex("""audio-ssl\.itunes\.apple\.com|/preview/""", RegexOption.IGNORE_CASE)
    private val mapUriRegex = Regex("""URI="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val extinfRegex = Regex("""^#EXTINF:([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    private val dashSplitRegex = Regex("""\s+[-–—]\s+""")

    private val artistAliases = mapOf(
        "пятёрка" to "5opka",
        "пятерка" to "5opka",
        "5орка" to "5opka",
        "5opka" to "5opka",
        "меллшер" to "mellsher",
        "mellsher" to "mellsher"
    )

    fun isEncryptedStreamUrl(url: String): Boolean =
        encryptedRegex.containsMatchIn(url)

    fun isHlsPlaylistUrl(url: String): Boolean =
        hlsRegex.containsMatchIn(url.trim())

    fun isPreviewStreamUrl(url: String): Boolean =
        previewRegex.containsMatchIn(url)

    fun parseHlsPlaylist(text: String, baseUrl: String): ParsedHlsPlaylist {
        var initUrl: String? = null
        var encrypted = false
        val segments = ArrayList<String>()
        var totalDurationSec = 0.0

        fun resolveUrl(ref: String): String {
            val trimmed = ref.trim()
            if (trimmed.isEmpty()) return ""
            return runCatching { URI(baseUrl).resolve(trimmed).toString() }.getOrDefault(trimmed)
        }

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val extinf = extinfRegex.find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (extinf != null && extinf > 0.0) {
                totalDurationSec += extinf
                continue
            }
            if (line.startsWith("#EXT-X-KEY:", ignoreCase = true)) {
                if (!line.contains("METHOD=NONE", ignoreCase = true)) {
                    encrypted = true
                }
                continue
            }
            if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                val uri = mapUriRegex.find(line)?.groupValues?.getOrNull(1)
                if (!uri.isNullOrBlank()) {
                    initUrl = resolveUrl(uri)
                }
                continue
            }
            if (line.startsWith("#")) continue
            val resolved = resolveUrl(line)
            if (resolved.isNotBlank()) segments += resolved
        }

        return ParsedHlsPlaylist(
            initUrl = initUrl,
            encrypted = encrypted,
            segments = segments,
            totalDurationSec = totalDurationSec
        )
    }

    /**
     * Downloads an unencrypted HLS playlist (fMP4 or MPEG-TS/MP3 segments) into a single local file.
     * Reuses cached output when present (> 1 KB) and cleans up temporary .part files on failure.
     */
    fun downloadHlsToFile(
        http: OkHttpClient,
        hlsUrl: String,
        outputDir: File,
        cacheKey: String,
        minDurationSec: Double = 0.0
    ): File {
        outputDir.mkdirs()
        listOf("m4a", "mp3").forEach { ext ->
            val cached = File(outputDir, "$cacheKey.$ext")
            if (cached.isFile && cached.length() > 1024L) return cached
        }

        val playlistReq = Request.Builder()
            .url(hlsUrl)
            .header("User-Agent", "VibeMusic/1.0 (desktop)")
            .build()
        val playlistText = http.newCall(playlistReq).execute().use { resp ->
            if (!resp.isSuccessful) error("HLS playlist HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val parsed = parseHlsPlaylist(playlistText, hlsUrl)
        if (parsed.encrypted) error("Защищённый HLS-поток не поддерживается")
        if (parsed.segments.isEmpty()) error("Пустой HLS-плейлист")
        if (minDurationSec > 0.0 && parsed.totalDurationSec > 0.0 && parsed.totalDurationSec < minDurationSec) {
            error("Поток содержит только превью (${parsed.totalDurationSec.toInt()}с)")
        }

        val isFmp4 = !parsed.initUrl.isNullOrBlank() ||
            Regex("""\.(m4s|mp4)(\?|$)""", RegexOption.IGNORE_CASE).containsMatchIn(parsed.segments.first())
        val ext = if (isFmp4) "m4a" else "mp3"
        val finalFile = File(outputDir, "$cacheKey.$ext")
        val partFile = File(outputDir, "$cacheKey.$ext.part")
        partFile.delete()

        fun fetchBytes(url: String): ByteArray {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "VibeMusic/1.0 (desktop)")
                .build()
            return http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HLS segment HTTP ${resp.code}")
                val body = resp.body ?: error("Пустой HLS-сегмент")
                body.bytes()
            }
        }

        val executor = Executors.newFixedThreadPool(4)
        try {
            FileOutputStream(partFile).use { out ->
                parsed.initUrl?.let { out.write(fetchBytes(it)) }
                val segs = parsed.segments
                var idx = 0
                while (idx < segs.size) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException("HLS download cancelled")
                    val end = minOf(segs.size, idx + 4)
                    val batch = segs.subList(idx, end)
                    val futures = batch.map { segUrl ->
                        executor.submit(Callable { fetchBytes(segUrl) })
                    }
                    for (future in futures) {
                        out.write(future.get())
                    }
                    idx = end
                }
            }
            check(partFile.length() > 1024L) { "Собранный аудиофайл пуст" }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            return finalFile
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        } finally {
            executor.shutdownNow()
        }
    }

    private fun canonicalAlias(raw: String): String {
        val low = raw.trim().lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), "")
        return artistAliases[low] ?: low
    }

    private fun hasCyrillic(s: String): Boolean = Regex("""[а-яА-ЯёЁ]""").containsMatchIn(s)

    private val snippetWordsRegex = Regex("""\b(snippet|сниппет|тизер|teaser|preview|превью|intro|outro)\b""", RegexOption.IGNORE_CASE)
    private val altVersionRegex = Regex("""\b(remix|ремикс|cover|кавер|slowed|speed\s*up|sped\s*up|nightcore|minus|минус|karaoke|караоке|instrumental|инструментал|8d|bass\s*boost)\b""", RegexOption.IGNORE_CASE)

    private fun normTokens(raw: String): List<String> =
        raw.lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 2 }

    /**
     * Ranks a candidate stream against target track metadata.
     * Returns -1 when the title does not overlap; strongly penalizes snippets/remixes
     * and rewards full-length (>= 85s) tracks.
     */
    fun scoreStreamMatch(
        targetTitle: String,
        targetArtist: String,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationMs: Long
    ): Int {
        val tTitle = normTokens(targetTitle).toSet()
        val cTitle = normTokens(candidateTitle)
        val tArtist = normTokens(targetArtist).toSet()
        val cArtist = normTokens(candidateArtist)
        if (tTitle.isEmpty()) return -1

        var titleHits = 0
        var artistInTitleHits = 0
        for (tok in cTitle) {
            if (tok in tTitle) titleHits += 1
            else if (tok in tArtist) artistInTitleHits += 1
        }
        if (titleHits == 0) return -1

        var artistHits = 0
        for (tok in cArtist) {
            if (tok in tArtist) artistHits += 1
        }

        var score = titleHits * 10 + artistHits * 7 + artistInTitleHits * 6 -
            minOf(4, kotlin.math.abs(cTitle.size - tTitle.size))

        val targetFull = "$targetTitle $targetArtist"
        val candidateFull = "$candidateTitle $candidateArtist"
        if (!snippetWordsRegex.containsMatchIn(targetFull) && snippetWordsRegex.containsMatchIn(candidateFull)) {
            score -= 45
        }
        if (candidateDurationMs in 1L..55_000L) {
            score -= 45
        }
        if (!altVersionRegex.containsMatchIn(targetFull) && altVersionRegex.containsMatchIn(candidateFull)) {
            score -= 25
        }
        if (candidateDurationMs >= 85_000L) {
            score += 18
        }
        return score
    }

    /**
     * Cleans redundant "Artist - Title" prefixes and fixes swapped SoundCloud "Title - Artist" pairs
     * (including RU/CIS aliases such as 5opka / пятёрка / 5орка).
     */
    fun normalizeSwappedSoundCloudMeta(rawTitle: String, rawArtist: String): Pair<String, String> {
        val title = rawTitle.trim()
        val artist = rawArtist.trim()
        if (title.isBlank()) return title to artist

        val artistKey = canonicalAlias(artist)
        val parts = dashSplitRegex.split(title, limit = 2).map { it.trim() }
        if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
            val left = parts[0]
            val right = parts[1]
            val leftKey = canonicalAlias(left)
            val rightKey = canonicalAlias(right)

            // Redundant "Artist - Track"
            if (artistKey.isNotBlank() && leftKey == artistKey) {
                return right to artist
            }
            // Reversed "Track - Artist" when artist matches right side
            if (artistKey.isNotBlank() && rightKey == artistKey) {
                return left to artist
            }
            // Known CIS artist alias on the right side (e.g. "Алмазы - 5opka" uploaded by random user)
            if (artistAliases.containsKey(right.lowercase()) && !artistAliases.containsKey(left.lowercase())) {
                val cleanArtist = artistAliases[right.lowercase()]?.let { alias ->
                    if (alias == "5opka") "5opka" else right
                } ?: right
                return left to cleanArtist
            }
            // Known CIS artist alias on the left side (e.g. "5opka - Алмазы" uploaded by random user)
            if (artistAliases.containsKey(left.lowercase()) && !artistAliases.containsKey(right.lowercase())) {
                val cleanArtist = if (artistAliases[left.lowercase()] == "5opka") "5opka" else left
                return right to cleanArtist
            }
            // Em-dash Cyrillic title — Latin nickname (e.g. "Хайп — 5opka")
            if (title.contains("—") && hasCyrillic(left) && !hasCyrillic(right) && right.length <= 24) {
                return left to right
            }
        }
        return title to artist
    }
}
