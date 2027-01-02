package com.vibemusic.desktop.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsCandidate(
    val trackName: String,
    val artistName: String,
    val albumName: String = "",
    val durationSeconds: Double = 0.0,
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null
) {
    val hasSyncedLyrics: Boolean get() = !syncedLyrics.isNullOrBlank()
    val hasPlainLyrics: Boolean get() = !plainLyrics.isNullOrBlank()

    fun bestLyrics(): String? =
        syncedLyrics?.takeIf { it.isNotBlank() } ?: plainLyrics?.takeIf { it.isNotBlank() }
}

data class NormalizedTrack(
    val title: String,
    val artist: String,
    val primaryArtist: String,
    val titleTransliterated: String = "",
    val artistTransliterated: String = ""
)

private val lyricsJson = Json { ignoreUnknownKeys = true; isLenient = true }

private fun JsonObject.optText(name: String): String =
    (this[name] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.optDouble(name: String): Double =
    (this[name] as? JsonPrimitive)?.doubleOrNull ?: 0.0

/**
 * Multi-source lyrics lookup mirroring Android's LyricsClient: smart title/artist
 * normalization, Cyrillic transliteration, scored LRCLIB search with a synced
 * lyrics preference, lyrics.ovh fallback and a bounded in-memory cache.
 */
class LyricsClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val cache = object : LinkedHashMap<String, String>(CACHE_INITIAL_CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > CACHE_MAX_ENTRIES
    }

    private val translationCache = object : LinkedHashMap<String, List<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean =
            size > 64
    }

    suspend fun translateLinesToRussian(lines: List<String>): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (lines.isEmpty()) return@runCatching emptyList()
            val cacheKey = lines.joinToString("\n")
            synchronized(translationCache) { translationCache[cacheKey] }?.let { return@runCatching it }
            val out = MutableList(lines.size) { "" }
            val chunkSize = 18
            for (start in lines.indices step chunkSize) {
                val end = minOf(start + chunkSize, lines.size)
                val slice = lines.subList(start, end)
                if (slice.all { it.isBlank() }) continue
                val joined = slice.joinToString("\n")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ru&dt=t&q=${enc(joined)}"
                val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
                val translatedJoined = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Сервис перевода временно недоступен.")
                    parseGoogleTranslateResponse(resp.body?.string().orEmpty()) ?: joined
                }
                val split = translatedJoined.split("\n")
                for (offset in slice.indices) {
                    out[start + offset] = if (slice[offset].isBlank()) "" else split.getOrNull(offset)?.trim().orEmpty().ifBlank { slice[offset].trim() }
                }
            }
            val result = out.toList()
            synchronized(translationCache) { translationCache[cacheKey] = result }
            result
        }
    }

    suspend fun fetchLyrics(title: String, artist: String, durationMs: Long = 0L): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val track = resolveTrack(title, artist)
                val key = cacheKey(track)
                cacheGet(key)?.let { return@runCatching it }

                val lrclib = findOnLrclib(track, durationMs)
                if (!lrclib.isNullOrBlank()) {
                    val clean = lrclib.trim()
                    cachePut(key, clean)
                    return@runCatching clean
                }

                val fallback = findOnLyricsOvh(track)
                if (!fallback.isNullOrBlank()) {
                    val clean = fallback.trim()
                    cachePut(key, clean)
                    return@runCatching clean
                }

                error(NOT_FOUND_MESSAGE)
            }
        }

    private fun cacheGet(key: String): String? = synchronized(cache) { cache[key] }

    private fun cachePut(key: String, value: String) {
        synchronized(cache) { cache[key] = value }
    }

    private fun cacheKey(track: NormalizedTrack): String =
        "${track.title.lowercase().trim()}|${track.artist.lowercase().trim()}"

    private fun findOnLrclib(track: NormalizedTrack, durationMs: Long): String? {
        val primary = track.primaryArtist.ifBlank { track.artist }
        if (track.title.isNotBlank() && primary.isNotBlank()) {
            val url = buildString {
                append("https://lrclib.net/api/get?artist_name=${enc(primary)}&track_name=${enc(track.title)}")
                if (durationMs > 0L) append("&duration=${durationMs / 1000L}")
            }
            querySingle(url)?.takeIf { it.isNotBlank() }?.let { return it }
        }

        var best: LyricsCandidate? = null
        var bestScore = Int.MIN_VALUE
        for (query in buildSearchQueries(track)) {
            val titleOnly = isTitleOnlyQuery(query, track)
            if (titleOnly && best != null && bestScore >= PLAUSIBLE_MATCH_SCORE) continue
            val results = searchLrclib(query)
            if (results.isEmpty()) continue
            val candidate = chooseBestCandidate(results, track, durationMs)
            if (candidate != null) {
                val score = scoreCandidate(candidate, track, durationMs)
                if (score > bestScore) {
                    best = candidate
                    bestScore = score
                }
            }
            if (best != null && bestScore >= STRONG_MATCH_SCORE) break
        }

        return best?.bestLyrics()
    }

    private fun searchLrclib(query: String): List<LyricsCandidate> = runCatching {
        val url = "https://lrclib.net/api/search?q=${enc(query)}"
        fetchBody(url)?.let { parseLrclibSearchResponse(it) }.orEmpty()
    }.getOrElse { emptyList() }

    private fun querySingle(url: String): String? {
        val body = fetchBody(url) ?: return null
        return runCatching {
            val obj = lyricsJson.parseToJsonElement(body) as? JsonObject ?: return@runCatching null
            obj.optText("syncedLyrics").takeIf { it.isNotBlank() }
                ?: obj.optText("plainLyrics").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun fetchBody(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "VibeMusic/1.0")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun findOnLyricsOvh(track: NormalizedTrack): String? {
        val artist = track.primaryArtist.ifBlank { track.artist }
        val title = track.title
        if (artist.isBlank() || title.isBlank()) return null
        queryLyricsOvh(artist, title)?.let { return it }

        val trArtist = if (containsCyrillic(artist)) transliterateCyrillic(artist) else ""
        val trTitle = if (containsCyrillic(title)) transliterateCyrillic(title) else ""
        if (trArtist.isNotBlank() || trTitle.isNotBlank()) {
            return queryLyricsOvh(trArtist.ifBlank { artist }, trTitle.ifBlank { title })
        }
        return null
    }

    private fun queryLyricsOvh(artist: String, title: String): String? {
        val url = "https://api.lyrics.ovh/v1/${encPath(artist)}/${encPath(title)}"
        val body = fetchBody(url) ?: return null
        return parseLyricsOvhResponse(body)
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        private const val NOT_FOUND_MESSAGE = "Текст песни не найден"
        private const val CACHE_INITIAL_CAPACITY = 32
        private const val CACHE_MAX_ENTRIES = 128
        private const val STRONG_MATCH_SCORE = 150
        private const val PLAUSIBLE_MATCH_SCORE = 60

        private val GENERIC_ARTISTS = setOf(
            "неизвестный исполнитель",
            "неизвестен",
            "unknown artist",
            "unknown",
            "<unknown>",
            "various artists",
            "v.a.",
            "va",
            "сборник",
            "разные исполнители"
        )

        private val BRACKETED_REGEX = Regex("""[\(\[\{][^\)\]\}]*[\)\]\}]""")
        private val TOPIC_SUFFIX_REGEX = Regex("""\s*[-–—]\s*topic\s*$""", RegexOption.IGNORE_CASE)
        private val VEVO_SUFFIX_REGEX = Regex("""\s*vevo\s*$""", RegexOption.IGNORE_CASE)
        private val FEAT_CLAUSE_REGEX = Regex(
            """\s*\b(?:feat\.?|ft\.?|featuring|при\s+уч\.?)\b.*$""",
            RegexOption.IGNORE_CASE
        )
        private val PROD_CLAUSE_REGEX = Regex(
            """\s*\b(?:prod\.?(?:\s*by)?|produced\s+by)\b.*$""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_NOISE_REGEX = Regex(
            """\s*[-–—]\s*(?:official\s*(?:music\s*)?(?:video|audio)|official|lyrics?|visualizer|audio|hd|hq)\s*$""",
            RegexOption.IGNORE_CASE
        )
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val DASH_SPLIT_REGEX = Regex("""\s+[-–—]\s+""")
        private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|&|\s+[xXхХ×]\s+)\s*""")
        private val FEAT_SPLIT_REGEX = Regex("""\s+(?:feat\.?|ft\.?|featuring)\b.*$""", RegexOption.IGNORE_CASE)
        private val MATCH_STRIP_REGEX = Regex("""[^\p{L}\p{N}]+""")

        private val CYRILLIC_TO_LATIN = mapOf(
            'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
            'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
            'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
            'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
            'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
            'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
            'э' to "e", 'ю' to "yu", 'я' to "ya",
            'і' to "i", 'ї' to "yi", 'є' to "ye", 'ґ' to "g"
        )

        private val LRC_TIME_TAG_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

        fun normalizeTitle(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            var value = BRACKETED_REGEX.replace(trimmed, " ")
            value = FEAT_CLAUSE_REGEX.replace(value, " ")
            value = PROD_CLAUSE_REGEX.replace(value, " ")
            value = TOPIC_SUFFIX_REGEX.replace(value, " ")
            value = TRAILING_NOISE_REGEX.replace(value, " ")
            value = MULTI_SPACE_REGEX.replace(value, " ").trim()
            value = value.trim('-', '–', '—', '|', ',', ';', ' ').trim()
            return value.ifBlank { trimmed }
        }

        fun normalizeArtist(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            var value = BRACKETED_REGEX.replace(trimmed, " ")
            value = TOPIC_SUFFIX_REGEX.replace(value, " ")
            value = VEVO_SUFFIX_REGEX.replace(value, " ")
            value = FEAT_CLAUSE_REGEX.replace(value, " ")
            value = PROD_CLAUSE_REGEX.replace(value, " ")
            value = TRAILING_NOISE_REGEX.replace(value, " ")
            value = MULTI_SPACE_REGEX.replace(value, " ").trim()
            return value.trim('-', '–', '—', '|', ',', ';', ' ')
        }

        fun isGenericArtist(raw: String): Boolean {
            val normalized = normalizeArtist(raw).lowercase()
            if (normalized.isBlank()) return true
            return normalized in GENERIC_ARTISTS || raw.trim().lowercase() in GENERIC_ARTISTS
        }

        fun primaryArtist(rawArtist: String): String {
            val cleaned = normalizeArtist(rawArtist)
            if (cleaned.isBlank()) return ""
            val withoutFeat = FEAT_SPLIT_REGEX.replace(cleaned, "").trim()
            val source = withoutFeat.ifBlank { cleaned }
            return source.split(ARTIST_SPLIT_REGEX, limit = 2)
                .map { it.trim().trim('-', '–', '—', ' ', ',', ';') }
                .firstOrNull { it.isNotBlank() }
                ?: cleaned
        }

        fun splitArtistTitle(title: String, artist: String): Pair<String, String> {
            val trimmedTitle = title.trim()
            val trimmedArtist = artist.trim()
            if (trimmedArtist.isNotBlank() && !isGenericArtist(trimmedArtist)) {
                return trimmedTitle to trimmedArtist
            }
            val match = DASH_SPLIT_REGEX.find(trimmedTitle)
            if (match != null) {
                val left = trimmedTitle.substring(0, match.range.first).trim()
                val right = trimmedTitle.substring(match.range.last + 1).trim()
                if (left.isNotBlank() && right.isNotBlank() && !isGenericArtist(left) && normalizeTitle(right).isNotBlank()) {
                    return right to left
                }
            }
            return trimmedTitle to trimmedArtist
        }

        fun resolveTrack(title: String, artist: String): NormalizedTrack {
            val (rawTitle, rawArtist) = splitArtistTitle(title, artist)
            val cleanTitle = normalizeTitle(rawTitle).ifBlank { title.trim() }
            var cleanArtist = normalizeArtist(rawArtist)
            if (isGenericArtist(cleanArtist)) cleanArtist = ""
            val primary = if (cleanArtist.isNotBlank()) primaryArtist(cleanArtist) else ""
            val titleTranslit = if (containsCyrillic(cleanTitle)) transliterateCyrillic(cleanTitle) else ""
            val artistTranslit = if (containsCyrillic(cleanArtist)) transliterateCyrillic(cleanArtist) else ""
            return NormalizedTrack(
                title = cleanTitle,
                artist = cleanArtist,
                primaryArtist = primary,
                titleTransliterated = titleTranslit,
                artistTransliterated = artistTranslit
            )
        }

        fun containsCyrillic(text: String): Boolean = text.any { it in '\u0400'..'\u04FF' }

        fun transliterateCyrillic(input: String): String {
            if (input.isEmpty()) return input
            val sb = StringBuilder(input.length + 8)
            for (ch in input) {
                val mapped = CYRILLIC_TO_LATIN[ch.lowercaseChar()]
                if (mapped == null) {
                    sb.append(ch)
                } else if (ch.isUpperCase() && mapped.isNotEmpty()) {
                    sb.append(mapped.substring(0, 1).uppercase())
                    sb.append(mapped.substring(1))
                } else {
                    sb.append(mapped)
                }
            }
            return sb.toString()
        }

        fun buildSearchQueries(track: NormalizedTrack): List<String> {
            val out = LinkedHashSet<String>()
            fun add(vararg parts: String) {
                val query = parts.map { it.trim() }
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val cleaned = MULTI_SPACE_REGEX.replace(query, " ").trim()
                if (cleaned.isNotBlank()) out.add(cleaned)
            }

            val artist = track.artist
            val primary = track.primaryArtist.ifBlank { artist }
            val title = track.title
            val trArtist = track.artistTransliterated
            val trTitle = track.titleTransliterated

            if (artist.isNotBlank()) add(artist, title)
            if (primary.isNotBlank() && !primary.equals(artist, ignoreCase = true)) add(primary, title)
            if (trArtist.isNotBlank() || trTitle.isNotBlank()) {
                add(trArtist.ifBlank { artist }, trTitle.ifBlank { title })
                val trPrimary = if (containsCyrillic(primary)) transliterateCyrillic(primary) else primary
                if (trPrimary.isNotBlank() && !trPrimary.equals(trArtist, ignoreCase = true)) {
                    add(trPrimary, trTitle.ifBlank { title })
                }
            }
            add(title)
            if (trTitle.isNotBlank() && !trTitle.equals(title, ignoreCase = true)) add(trTitle)
            return out.toList()
        }

        fun scoreCandidate(
            candidate: LyricsCandidate,
            target: NormalizedTrack,
            durationMs: Long = 0L
        ): Int {
            if (candidate.bestLyrics().isNullOrBlank()) return Int.MIN_VALUE
            val titleTargets = listOf(target.title, target.titleTransliterated)
            val artistTargets = listOf(
                target.artist,
                target.primaryArtist,
                target.artistTransliterated,
                if (containsCyrillic(target.primaryArtist)) transliterateCyrillic(target.primaryArtist) else ""
            )
            var score = matchScore(normalizeTitle(candidate.trackName), titleTargets, exact = 100, contains = 60, partial = 40)

            val candidateArtists = listOf(normalizeArtist(candidate.artistName), primaryArtist(candidate.artistName))
                .filter { it.isNotBlank() }
            val artistScore = candidateArtists.maxOfOrNull {
                matchScore(it, artistTargets, exact = 60, contains = 40, partial = 25)
            } ?: 0
            score += artistScore

            if (durationMs > 0L && candidate.durationSeconds > 0.0) {
                val candidateMs = (candidate.durationSeconds * 1000.0).toLong()
                val diff = abs(candidateMs - durationMs)
                score += when {
                    diff <= 2_000L -> 40
                    diff <= 5_000L -> 25
                    diff <= 10_000L -> 10
                    diff > 30_000L -> -20
                    else -> 0
                }
            }

            if (candidate.hasSyncedLyrics) score += 25 else if (candidate.hasPlainLyrics) score += 5
            return score
        }

        fun chooseBestCandidate(
            candidates: List<LyricsCandidate>,
            target: NormalizedTrack,
            durationMs: Long = 0L
        ): LyricsCandidate? {
            return candidates
                .filter { !it.bestLyrics().isNullOrBlank() }
                .maxWithOrNull(
                    compareBy<LyricsCandidate> { scoreCandidate(it, target, durationMs) }
                        .thenBy { if (it.hasSyncedLyrics) 1 else 0 }
                )
        }

        private fun matchScore(
            candidateValue: String,
            targets: List<String>,
            exact: Int,
            contains: Int,
            partial: Int
        ): Int {
            val candidate = matchKey(candidateValue)
            if (candidate.isBlank()) return 0
            val keys = targets.map { matchKey(it) }.filter { it.isNotBlank() }
            if (keys.isEmpty()) return 0
            if (keys.any { it == candidate }) return exact
            if (keys.any { it.length >= 3 && candidate.length >= 3 && (it.contains(candidate) || candidate.contains(it)) }) {
                return contains
            }
            val candidateTokens = candidate.split(' ').filter { it.length >= 2 }.toSet()
            if (candidateTokens.isEmpty()) return 0
            val bestOverlap = keys.maxOfOrNull { key ->
                val targetTokens = key.split(' ').filter { it.length >= 2 }.toSet()
                if (targetTokens.isEmpty()) 0
                else (candidateTokens intersect targetTokens).size * 100 / targetTokens.size
            } ?: 0
            return when {
                bestOverlap >= 60 -> partial
                bestOverlap > 0 -> partial / 2
                else -> 0
            }
        }

        private fun matchKey(raw: String): String {
            val transliterated = if (containsCyrillic(raw)) transliterateCyrillic(raw) else raw
            return MATCH_STRIP_REGEX.replace(transliterated.lowercase(), " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        private fun isTitleOnlyQuery(query: String, track: NormalizedTrack): Boolean {
            if (query.equals(track.title, ignoreCase = true)) return true
            return track.titleTransliterated.isNotBlank() &&
                query.equals(track.titleTransliterated, ignoreCase = true)
        }

        fun parseLrclibSearchResponse(body: String): List<LyricsCandidate> = runCatching {
            val root = lyricsJson.parseToJsonElement(body) as? JsonArray ?: return@runCatching emptyList()
            root.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                parseLrclibCandidate(obj)
            }
        }.getOrElse { emptyList() }

        private fun parseLrclibCandidate(obj: JsonObject): LyricsCandidate? {
            val synced = obj.optText("syncedLyrics").takeIf { it.isNotBlank() }
            val plain = obj.optText("plainLyrics").takeIf { it.isNotBlank() }
            if (synced == null && plain == null) return null
            val rawDuration = obj.optDouble("duration")
            val duration = if (rawDuration.isNaN() || rawDuration.isInfinite()) 0.0 else rawDuration
            return LyricsCandidate(
                trackName = obj.optText("trackName").trim(),
                artistName = obj.optText("artistName").trim(),
                albumName = obj.optText("albumName").trim(),
                durationSeconds = duration,
                syncedLyrics = synced,
                plainLyrics = plain
            )
        }

        fun parseLyricsOvhResponse(body: String): String? {
            if (body.isBlank()) return null
            val keyMatch = Regex("\"lyrics\"\\s*:\\s*\"").find(body) ?: return null
            var i = keyMatch.range.last + 1
            val sb = StringBuilder()
            while (i < body.length) {
                val c = body[i]
                if (c == '"') {
                    return sb.toString().trim().ifBlank { null }
                }
                if (c == '\\') {
                    i++
                    if (i >= body.length) break
                    when (val escaped = body[i]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (i + 4 < body.length) {
                                val hex = body.substring(i + 1, i + 5)
                                val code = hex.toIntOrNull(16)
                                if (code != null) {
                                    sb.append(code.toChar())
                                    i += 4
                                }
                            }
                        }
                        else -> sb.append(escaped)
                    }
                } else {
                    sb.append(c)
                }
                i++
            }
            return null
        }

        fun encPath(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun parseGoogleTranslateResponse(body: String): String? = runCatching {
            val root = lyricsJson.parseToJsonElement(body) as? JsonArray ?: return@runCatching null
            val sentences = root.getOrNull(0) as? JsonArray ?: return@runCatching null
            buildString {
                for (seg in sentences) {
                    val part = (seg as? JsonArray)?.getOrNull(0) as? JsonPrimitive
                    val text = part?.contentOrNull.orEmpty()
                    append(text)
                }
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()

        fun activeLineIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int =
            lines.indexOfLast { it.timeMs <= positionMs.coerceAtLeast(0L) }

        fun parseSyncedLines(raw: String): List<SyncedLyricLine> {
            val out = mutableListOf<SyncedLyricLine>()
            raw.lines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@forEach
                val tags = LRC_TIME_TAG_REGEX.findAll(trimmed).toList()
                if (tags.isEmpty() || tags.first().range.first != 0) return@forEach
                val text = trimmed.substring(tags.last().range.last + 1).trim()
                if (text.isBlank()) return@forEach
                for (tag in tags) {
                    val min = tag.groupValues[1].toLongOrNull() ?: 0L
                    val sec = tag.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = tag.groupValues[3]
                    val msPart = when (fracStr.length) {
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        3 -> fracStr.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    out.add(
                        SyncedLyricLine(
                            timeMs = (min * 60 + sec) * 1000L + msPart,
                            text = text
                        )
                    )
                }
            }
            return out.sortedBy { it.timeMs }
        }
    }
}
