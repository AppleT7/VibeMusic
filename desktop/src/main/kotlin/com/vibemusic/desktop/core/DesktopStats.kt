package com.vibemusic.desktop.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

enum class StatsPeriod(val label: String, val days: Int?) {
    DAYS_7("7 дней", 7),
    DAYS_30("30 дней", 30),
    YEAR("Год", 365),
    ALL("Всё время", null)
}

data class ArtistStat(
    val artist: String,
    val plays: Int,
    val totalMs: Long
)

data class TrackStat(
    val key: String,
    val title: String,
    val artist: String,
    val artworkSource: String?,
    val plays: Int,
    val totalMs: Long,
    val sampleRecord: DesktopTrackRecord
)

data class DeduplicatedHistoryItem(
    val record: DesktopTrackRecord,
    val playCount: Int
)

data class DesktopStatsSnapshot(
    val totalPlays: Int,
    val totalDurationMs: Long,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val streakDays: Int,
    val hourlyCounts: List<Int>,
    val topArtists: List<ArtistStat>,
    val topTracks: List<TrackStat>
)

object DesktopStatsAggregator {

    private val artistSplitRegex = Regex(
        pattern = """\s*(?:,|;|/|&|\+|\bfeat\.(?=\s|$)|\bfeat\b|\bft\.(?=\s|$)|\bft\b|\bfeaturing\b|\bwith\b|\band\b|\bи\b|\s+[xXхХ×]\s+)\s*""",
        option = RegexOption.IGNORE_CASE
    )
    private val singleBandWhitelist = setOf(
        "король и шут",
        "simon & garfunkel",
        "florence + the machine",
        "above & beyond",
        "chase & status",
        "hall & oates",
        "earth, wind & fire",
        "kool & the gang",
        "brooks & dunn",
        "angus & julia stone",
        "mumford & sons",
        "of monsters and men",
        "каспийский груз",
        "время и стекло",
        "пошлая молли",
        "мария и медведи"
    )
    private val bracketNoiseRegex = Regex("""\((?:feat\.?|ft\.?|featuring)\s+([^)]+)\)""", RegexOption.IGNORE_CASE)
    private val titleTagNoiseRegex = Regex(
        """[\(\[]\s*(?:official\s+(?:video|audio|music\s+video|visualizer|lyric\s+video)|lyrics?|visualizer|snippet|audio|video|hd|hq|4k|slowed(?:\s*\+\s*reverb)?|sped\s*up|prod\.?\s+[^)\]]+|feat\.?\s+[^)\]]+|ft\.?\s+[^)\]]+|featuring\s+[^)\]]+)\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val artistAliases = mapOf(
        "pyatyorka" to "5opka",
        "pyaterka" to "5opka",
        "5orka" to "5opka",
        "piaterka" to "5opka",
        "pyatorka" to "5opka",
        "5opka" to "5opka"
    )
    private val cyrillicMap = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya", 'і' to "i", 'ї' to "yi",
        'є' to "ye", 'ґ' to "g"
    )

    private fun transliterateRuToEn(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(cyrillicMap[ch.lowercaseChar()] ?: ch.lowercaseChar())
        }
        return sb.toString()
    }

    fun normalizeArtistKey(name: String): String {
        val low = name.trim().lowercase()
        val rawKey = transliterateRuToEn(low).replace(Regex("[^a-z0-9]+"), "")
        val resolved = artistAliases[rawKey] ?: rawKey
        return resolved.ifBlank { low }
    }

    fun cleanTitleForKey(rawTitle: String, rawArtist: String = ""): String {
        var cleaned = rawTitle.replace(titleTagNoiseRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val dashMatch = Regex("""^(.+?)\s*[-–—]\s+(.+)$""").matchEntire(cleaned)
        if (dashMatch != null) {
            val prefix = dashMatch.groupValues[1].trim()
            val rest = dashMatch.groupValues[2].trim()
            val artistKeys = splitArtists(rawArtist).map(::normalizeArtistKey).toSet()
            val prefixKeys = splitArtists(prefix).map(::normalizeArtistKey).toSet()
            if (rest.isNotBlank() && prefixKeys.isNotEmpty() && artistKeys.any { it in prefixKeys }) {
                cleaned = rest
            }
        }
        return transliterateRuToEn(cleaned.lowercase())
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .ifBlank { cleaned.lowercase().trim() }
    }

    private fun artistKeySet(rawArtist: String, rawTitle: String = ""): Set<String> =
        splitArtists(rawArtist, rawTitle).map(::normalizeArtistKey).filter { it.isNotBlank() }.toSet()

    fun canonicalTrackKey(title: String, artist: String): String {
        val tKey = cleanTitleForKey(title, artist)
        val aKeys = artistKeySet(artist, title).sorted().joinToString(",")
        return "$tKey|$aKeys"
    }

    private fun sameTrackMatch(
        titleKeyA: String,
        artistsA: Set<String>,
        titleKeyB: String,
        artistsB: Set<String>
    ): Boolean {
        if (titleKeyA.isBlank() || titleKeyA != titleKeyB) return false
        if (artistsA == artistsB) return true
        if (artistsA.isEmpty() || artistsB.isEmpty()) return true
        return artistsA.containsAll(artistsB) || artistsB.containsAll(artistsA)
    }

    /**
     * Splits collaboration strings ("5opka, MellSher", "A & B", "A feat. B", "A x B", "A и B")
     * into individual deduplicated artist names for Top Artists statistics.
     */
    fun splitArtists(rawArtist: String, rawTitle: String = ""): List<String> {
        val result = ArrayList<String>()
        val seen = HashSet<String>()

        fun addCandidate(candidate: String) {
            val cleaned = candidate
                .replace(Regex("""^[(\[{«"'\s\-–—]+|[)\]}»"'\s\-–—]+$"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cleaned.length < 2) return
            val lower = cleaned.lowercase()
            if (lower in setOf("unknown", "unknown artist", "неизвестен", "неизвестный исполнитель", "va", "v.a.")) return
            val key = normalizeArtistKey(cleaned)
            if (seen.add(key)) {
                result += cleaned
            }
        }

        val cleanedArtist = rawArtist
            .replace(Regex("""\s*[-–—]\s*topic\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*vevo\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()

        if (cleanedArtist.isNotBlank()) {
            if (cleanedArtist.lowercase() in singleBandWhitelist) {
                addCandidate(cleanedArtist)
            } else {
                cleanedArtist.split(artistSplitRegex).forEach(::addCandidate)
            }
        }
        bracketNoiseRegex.findAll(rawTitle).forEach { match ->
            match.groupValues.getOrNull(1)?.split(artistSplitRegex)?.forEach(::addCandidate)
        }
        return result
    }

    private fun preferredDisplayRecord(primary: DesktopTrackRecord, secondary: DesktopTrackRecord): DesktopTrackRecord {
        val pickArt = primary.artworkSource?.takeIf { it.isNotBlank() } ?: secondary.artworkSource
        val pickLocal = primary.localPath?.takeIf { it.isNotBlank() } ?: secondary.localPath
        val pickWeb = primary.webpageUrl?.takeIf { it.isNotBlank() } ?: secondary.webpageUrl
        val pickProvider = primary.provider?.takeIf { it.isNotBlank() } ?: secondary.provider
        val pickProviderId = primary.providerTrackId?.takeIf { it.isNotBlank() } ?: secondary.providerTrackId
        val pickPlayedAt = max(primary.playedAt, secondary.playedAt)
        val pickDuration = primary.durationMs.takeIf { it > 0L } ?: secondary.durationMs
        return primary.copy(
            artworkSource = pickArt,
            localPath = pickLocal,
            webpageUrl = pickWeb,
            provider = pickProvider,
            providerTrackId = pickProviderId,
            playedAt = pickPlayedAt,
            durationMs = pickDuration
        )
    }

    /**
     * Merges repeated / cross-provider plays (YouTube, SoundCloud, Chart, replays) into a
     * single history entry per song while preserving play counts and the best artwork/link.
     */
    fun deduplicateHistory(history: List<DesktopTrackRecord>): List<DeduplicatedHistoryItem> {
        if (history.isEmpty()) return emptyList()
        data class Bucket(
            val titleKey: String,
            var artistKeys: Set<String>,
            var record: DesktopTrackRecord,
            var count: Int
        )
        val buckets = ArrayList<Bucket>()
        for (rec in history.sortedByDescending { it.playedAt }) {
            val tKey = cleanTitleForKey(rec.title, rec.artist)
            val aKeys = artistKeySet(rec.artist, rec.title)
            val existing = buckets.firstOrNull { sameTrackMatch(it.titleKey, it.artistKeys, tKey, aKeys) }
            if (existing == null) {
                buckets += Bucket(tKey, aKeys, rec, 1)
            } else {
                existing.count += 1
                existing.artistKeys = existing.artistKeys + aKeys
                existing.record = preferredDisplayRecord(existing.record, rec)
            }
        }
        return buckets.map { DeduplicatedHistoryItem(it.record, it.count) }
    }

    private data class MutableArtistAgg(
        var plays: Int = 0,
        var totalMs: Long = 0L,
        val displayCounts: MutableMap<String, Int> = HashMap()
    )

    private data class MutableTrackAgg(
        val key: String,
        val titleKey: String,
        var artistKeys: Set<String>,
        var plays: Int = 0,
        var totalMs: Long = 0L,
        var sample: DesktopTrackRecord
    )

    fun compute(
        history: List<DesktopTrackRecord>,
        period: StatsPeriod,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        artistLimit: Int = 10,
        trackLimit: Int = 10
    ): DesktopStatsSnapshot {
        val cutoffMs = period.days?.let { days ->
            nowMs - days.toLong() * 86_400_000L
        }
        val filtered = history.filter { rec ->
            if (cutoffMs == null) true
            else rec.playedAt >= cutoffMs && rec.playedAt <= nowMs + 60_000L
        }
        if (filtered.isEmpty()) {
            return DesktopStatsSnapshot(
                totalPlays = 0,
                totalDurationMs = 0L,
                uniqueTracks = 0,
                uniqueArtists = 0,
                streakDays = 0,
                hourlyCounts = List(24) { 0 },
                topArtists = emptyList(),
                topTracks = emptyList()
            )
        }

        val hourly = IntArray(24)
        val artistAggs = HashMap<String, MutableArtistAgg>()
        val trackAggs = ArrayList<MutableTrackAgg>()
        val activeDays = HashSet<LocalDate>()
        var totalDuration = 0L

        for (rec in filtered) {
            val dur = max(0L, rec.durationMs.takeIf { it > 0L } ?: 180_000L)
            totalDuration += dur

            if (rec.playedAt > 0L) {
                val zdt = Instant.ofEpochMilli(rec.playedAt).atZone(zoneId)
                hourly[zdt.hour.coerceIn(0, 23)] += 1
                activeDays += zdt.toLocalDate()
            }

            val split = splitArtists(rec.artist, rec.title).ifEmpty {
                val fallback = rec.artist.trim()
                if (fallback.isNotBlank()) listOf(fallback) else emptyList()
            }
            val seenInEvent = HashSet<String>()
            for (artistName in split) {
                val key = normalizeArtistKey(artistName)
                if (!seenInEvent.add(key)) continue
                val agg = artistAggs.getOrPut(key) { MutableArtistAgg() }
                agg.plays += 1
                agg.totalMs += dur
                agg.displayCounts[artistName] = (agg.displayCounts[artistName] ?: 0) + 1
            }

            val titleKey = cleanTitleForKey(rec.title, rec.artist)
            val aKeys = artistKeySet(rec.artist, rec.title)
            val existingTrack = trackAggs.firstOrNull {
                sameTrackMatch(it.titleKey, it.artistKeys, titleKey, aKeys)
            }
            if (existingTrack == null) {
                trackAggs += MutableTrackAgg(
                    key = canonicalTrackKey(rec.title, rec.artist),
                    titleKey = titleKey,
                    artistKeys = aKeys,
                    plays = 1,
                    totalMs = dur,
                    sample = rec
                )
            } else {
                existingTrack.plays += 1
                existingTrack.totalMs += dur
                existingTrack.artistKeys = existingTrack.artistKeys + aKeys
                existingTrack.sample = preferredDisplayRecord(existingTrack.sample, rec)
            }
        }

        val topArtists = artistAggs.values.map { agg ->
            val bestName = agg.displayCounts.entries
                .maxByOrNull { (name, count) ->
                    val latinBonus = if (name.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }) 1 else 0
                    val capBonus = if (name != name.lowercase()) 1 else 0
                    count * 10 + capBonus + latinBonus
                }
                ?.key.orEmpty()
            ArtistStat(artist = bestName, plays = agg.plays, totalMs = agg.totalMs)
        }
            .filter { it.artist.isNotBlank() }
            .sortedWith(compareByDescending<ArtistStat> { it.plays }.thenByDescending { it.totalMs }.thenBy { it.artist.lowercase() })
            .take(artistLimit.coerceAtLeast(0))

        val topTracks = trackAggs.map { agg ->
            TrackStat(
                key = agg.key,
                title = agg.sample.title.ifBlank { "Без названия" },
                artist = agg.sample.artist.ifBlank { "Неизвестный исполнитель" },
                artworkSource = agg.sample.artworkSource,
                plays = agg.plays,
                totalMs = agg.totalMs,
                sampleRecord = agg.sample
            )
        }
            .sortedWith(compareByDescending<TrackStat> { it.plays }.thenByDescending { it.totalMs }.thenBy { it.title.lowercase() })
            .take(trackLimit.coerceAtLeast(0))

        val streak = computeStreak(activeDays, Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate())

        return DesktopStatsSnapshot(
            totalPlays = filtered.size,
            totalDurationMs = totalDuration,
            uniqueTracks = trackAggs.size,
            uniqueArtists = artistAggs.size,
            streakDays = streak,
            hourlyCounts = hourly.toList(),
            topArtists = topArtists,
            topTracks = topTracks
        )
    }

    private fun computeStreak(days: Set<LocalDate>, today: LocalDate): Int {
        if (days.isEmpty()) return 0
        var cursor = when {
            today in days -> today
            today.minusDays(1) in days -> today.minusDays(1)
            else -> return 0
        }
        var count = 0
        while (cursor in days) {
            count += 1
            cursor = cursor.minusDays(1)
        }
        return count
    }
}
