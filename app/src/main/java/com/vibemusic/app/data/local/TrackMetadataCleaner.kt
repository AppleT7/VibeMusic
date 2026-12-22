package com.vibemusic.app.data.local

import org.json.JSONObject
import java.text.Normalizer

fun JSONObject.optCleanString(key: String): String {
    if (isNull(key)) return ""
    val v = optString(key, "").trim()
    return if (v.equals("null", ignoreCase = true)) "" else v
}

object TrackMetadataCleaner {

    private val artistAliases = mapOf(
        "фейс" to "face",
        "макан" to "macan",
        "кизару" to "kizaru",
        "фараон" to "pharaoh",
        "биг бейби тейп" to "big baby tape",
        "моргенштерн" to "morgenshtern",
        "morgenstern" to "morgenshtern",
        "обливион" to "obladaet",
        "обладает" to "obladaet",
        "маркул" to "markul",
        "фара" to "pharaoh",
        "ризза" to "rizza",
        "айспик" to "ic3peak",
        "дарьяна" to "daryana",
        "инстасамка" to "instasamka",
        "скриптонит" to "skryptonite",
        "земфира" to "zemfira",
        "баста" to "basta",
        "лсп" to "lsp",
        "токсис" to "toxis",
        "toxi$" to "toxis",
        "три дня дождя" to "tri dnya dozhdya",
        "пошлая молли" to "poshlaya molly",
        "мийаги" to "miyagi",
        "мияги" to "miyagi",
        "miagi" to "miyagi",
        "dominik fike" to "dominic fike",
        "roddy rich" to "roddy ricch",
        "gorilla glu" to "gorilla glue",
        "пятерка" to "5opka",
        "пятёрка" to "5opka",
        "5орка" to "5opka",
        "мелшер" to "mellsher",
        "меллшер" to "mellsher",
        "мазеллов" to "mzlff",
        "слава марлоу" to "slava marlow",
        "кишлак" to "kishlak",
        "мадкид" to "madk1d",
        "ог буда" to "og buda",
        "сода лав" to "soda luv"
    )

    private val versionMarkers = listOf(
        "remix", "ремикс", "live", "acoustic", "акустика", "slowed",
        "sped up", "speed up", "instrumental", "минус", "edit", "version",
        "версия", "demo", "cover", "кавер", "karaoke", "nightcore",
        "prod.", "prod ", "official", "1.2x", "1.1x", "0.8x", "hardstyle"
    )

    private val spamArtistRegex = Regex(
        """@|https?://|тгк\b|\btg\b|telegram|shorts\b|archive|tunes\b|records\b|network\b|audioz\b|рэп-сцена|sound\s*cloud""",
        RegexOption.IGNORE_CASE
    )

    fun normalizeUnicode(raw: String): String {
        if (raw.isBlank()) return ""
        val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        return nfkc
            .replace("\uFFFC", "")
            .replace("\u200B", "")
            .replace('⧸', '/')
            .replace('／', '/')
            .replace('＊', '*')
            .replace('？', '?')
            .replace(Regex("""\.(mp3|m4a|flac|wav|ogg|opus)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[(official\s*(music\s*)?(video|audio)?|hd|hq|lyrics?)\]\s*""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s*\((official\s*(music\s*)?(video|audio)?|премьера\s*трека[^)]*)\)\s*""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun transliterateRuToEn(text: String): String {
        var lower = normalizeUnicode(text).lowercase()
        artistAliases.forEach { (from, to) ->
            if (lower.contains(from)) {
                lower = lower.replace(from, to)
            }
        }
        val map = mapOf(
            'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
            'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
            'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
            'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
            'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
            'ш' to "sh", 'щ' to "sch", 'ъ' to "", 'ы' to "y", 'ь' to "",
            'э' to "e", 'ю' to "yu", 'я' to "ya", '$' to "s", 'ë' to "e", 'à' to "a"
        )
        val sb = StringBuilder(lower.length)
        for (ch in lower) {
            sb.append(map[ch] ?: ch)
        }
        return sb.toString()
    }

    // Canonical core title key for duplicate detection (strips feat/speed/slowed/prod/remix tags)
    fun coreTitleKey(rawTitle: String, artistHint: String = ""): String {
        var t = normalizeUnicode(rawTitle)
        if (artistHint.isNotBlank()) {
            val cleanHint = normalizeUnicode(artistHint)
            val prefixRegex = Regex("^" + Regex.escape(cleanHint) + """\s*[-—–]\s*""", RegexOption.IGNORE_CASE)
            t = t.replace(prefixRegex, "")
        }
        // Strip bracketed/parenthetical tags
        val stripped = t
            .replace(Regex("""\s*\([^)]*\)"""), "")
            .replace(Regex("""\s*\[[^\]]*\]"""), "")
            .replace(Regex("""\b(sped\s*up|speed\s*up|slowed(\s*\+?\s*reverb)?|hardstyle|remix|ремикс)\b.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val effective = stripped.ifBlank { t }
        val tr = transliterateRuToEn(effective)
            .replace(Regex("[^a-z0-9]+"), "")
        // Normalize trailing russian domoy / domoi
        return tr.replace(Regex("oi$"), "oy")
    }

    fun hasVariationTag(rawTitle: String): Boolean {
        val lower = normalizeUnicode(rawTitle).lowercase()
        return listOf("speed up", "sped up", "1.2x", "slowed", "hardstyle", "instrumental", "remix", "ремикс", "edit", "with beat")
            .any { lower.contains(it) }
    }

    fun extractArtistTokens(artist: String): Set<String> {
        val cleaned = transliterateRuToEn(artist)
            .replace(Regex("""\b(feat|ft|prod|by|and|и|x)\b"""), ",")
        return cleaned.split(Regex("""[,&/|]+"""))
            .map { it.replace(Regex("[^a-z0-9]+"), "").trim() }
            .filter { it.length >= 2 }
            .toSet()
    }

    fun artistsMatch(a: String, b: String): Boolean {
        if (isUnknownOrSpamArtist(a) || isUnknownOrSpamArtist(b)) return false
        val ta = extractArtistTokens(a)
        val tb = extractArtistTokens(b)
        if (ta.isEmpty() || tb.isEmpty()) return false
        for (x in ta) {
            for (y in tb) {
                if (x == y) return true
                if (x.length >= 4 && y.length >= 4 && (x.contains(y) || y.contains(x))) return true
                if (x.length >= 5 && y.length >= 5 && levenshteinAtMost1(x, y)) return true
            }
        }
        return false
    }

    fun isUnknownArtist(artist: String): Boolean {
        val t = normalizeUnicode(artist)
        return t.isBlank() ||
            t.equals("Неизвестный исполнитель", ignoreCase = true) ||
            t.equals("Unknown Artist", ignoreCase = true) ||
            t.equals("Unknown", ignoreCase = true) ||
            t.equals("<unknown>", ignoreCase = true) ||
            t.equals("SoundCloud", ignoreCase = true)
    }

    fun isUnknownOrSpamArtist(artist: String): Boolean =
        isUnknownArtist(artist) || spamArtistRegex.containsMatchIn(artist)

    // Cleans messy SoundCloud / downloaded (title, artist) pairs using optional set of known library artist keys.
    fun cleanTitleAndArtist(
        rawTitle: String,
        rawArtist: String,
        knownArtistTokens: Set<String> = emptySet()
    ): Pair<String, String> {
        var title = normalizeUnicode(rawTitle)
        var artist = normalizeUnicode(rawArtist)
            .replace(Regex("""^[☆✰★♡🤍\s]+|[☆✰★♡🤍\s]+$"""), "")
            .trim()

        // 1. Handle "[Artist] Title" e.g. "[Eminem] My Name Is"
        val bracketPrefix = Regex("""^\[([^\]]{2,35})\]\s+(.+)$""").find(title)
        if (bracketPrefix != null) {
            val candidateArt = bracketPrefix.groupValues[1].trim()
            val candidateTit = bracketPrefix.groupValues[2].trim()
            if (!versionMarkers.any { candidateArt.lowercase().contains(it) }) {
                artist = candidateArt
                title = candidateTit
            }
        }

        // 2. Handle "Title by - Artist ..." e.g. "The real Slim Shady by - Eminem sped up"
        val byDash = Regex("""^(.+?)\s+by\s*[-—–]\s*([A-Za-zА-Яа-яЁё0-9.$&\s]{2,35}?)(?:\s+(sped\s*up|speed\s*up|slowed.*|remix.*))?$""", RegexOption.IGNORE_CASE).find(title)
        if (byDash != null) {
            val baseTit = byDash.groupValues[1].trim()
            val realArt = byDash.groupValues[2].trim()
            val suffix = byDash.groupValues[3].trim()
            artist = realArt
            title = if (suffix.isNotBlank()) "$baseTit ($suffix)" else baseTit
            return title to artist
        }

        // 3. Handle "Left - Right" (including "Dogg- Shake" or tight "Surf Curse-Freaks" / "xxxmanera-Lincoln")
        val spacedSep = Regex("""\s+[-—–]\s+|[A-Za-zА-Яа-яЁё0-9.)\]]+([-—–])\s+""").find(title)
        val tightSep = if (spacedSep == null) Regex("""^([A-Za-zА-Яа-яЁё0-9\s]{3,35})-([A-Za-zА-Яа-яЁё0-9\s()]{3,60})$""").find(title) else null

        if (spacedSep != null) {
            val dashIdx = title.indexOfAny(charArrayOf('-', '—', '–'), spacedSep.range.first)
            val dashChar = title[dashIdx]
            val left = title.substring(0, dashIdx).trim()
            val right = title.substring(dashIdx + 1).trim()
            val split = resolveLeftRight(left, right, artist, knownArtistTokens, dashChar)
            if (split != null) return split
        } else if (tightSep != null) {
            val left = tightSep.groupValues[1].trim()
            val right = tightSep.groupValues[2].trim()
            val leftTokens = extractArtistTokens(left)
            val leftIsKnownArtist = leftTokens.any { knownArtistTokens.contains(it) } || left.contains(" ")
            if (leftIsKnownArtist && (isUnknownOrSpamArtist(artist) || !artistsMatch(left, artist))) {
                return right to cleanFeatFromArtist(left)
            }
        }

        // 4. Strip redundant "Artist - " prefix if artist is already set
        if (artist.isNotBlank()) {
            val esc = Regex.escape(artist)
            title = title.replace(Regex("^$esc\\s*[-—–]\\s*", RegexOption.IGNORE_CASE), "").trim()
        }

        return title.ifBlank { rawTitle.trim() } to artist.ifBlank { rawArtist.trim() }
    }

    fun normalizeSwappedTitleArtist(
        title: String,
        artist: String,
        knownArtistTokens: Set<String>
    ): Pair<String, String> {
        val cleanT = title.trim()
        val cleanA = artist.trim()
        if (cleanT.isBlank() || cleanA.isBlank()) return cleanT to cleanA
        if (isUnknownOrSpamArtist(cleanA)) return cleanT to cleanA
        val trailingTags = Regex("""((?:\s*(?:\([^)]*\)|\[[^\]]*\]))+)\s*$""").find(cleanT)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val titleCore = cleanT
            .replace(Regex("""\s*\([^)]*\)"""), "")
            .replace(Regex("""\s*\[[^\]]*\]"""), "")
            .trim()
        if (titleCore.isBlank()) return cleanT to cleanA
        val titleMatchesKnown = matchesKnownArtist(titleCore, knownArtistTokens)
        val artistMatchesKnown = matchesKnownArtist(cleanA, knownArtistTokens)
        if (titleMatchesKnown && !artistMatchesKnown) {
            val nextTitle = if (trailingTags.isNotBlank()) "$cleanA $trailingTags" else cleanA
            return nextTitle to cleanFeatFromArtist(titleCore)
        }
        return cleanT to cleanA
    }

    private fun looksLikeCollabArtists(text: String): Boolean {
        val low = text.lowercase()
        return low.contains(", ") ||
            low.contains(" & ") ||
            low.contains(" × ") ||
            Regex("""\s+(?:x|х|и|feat\.?|ft\.?|featuring|при\s+уч\.?)\s+""", RegexOption.IGNORE_CASE).containsMatchIn(low)
    }

    private fun matchesKnownArtist(text: String, knownArtistTokens: Set<String>): Boolean {
        val tokens = extractArtistTokens(text)
        if (tokens.isEmpty()) return false
        val aliasKeys = artistAliases.keys.map { transliterateRuToEn(it).replace(Regex("[^a-z0-9]+"), "") }.toSet()
        val aliasVals = artistAliases.values.map { it.replace(Regex("[^a-z0-9]+"), "") }.toSet()
        return tokens.any { tok ->
            knownArtistTokens.contains(tok) || aliasKeys.contains(tok) || aliasVals.contains(tok)
        }
    }

    private fun isLikelyShortNickname(text: String): Boolean {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 2) return false
        val hasCyrillic = text.any { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' }
        val hasLatinOrDigit = text.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }
        return !hasCyrillic && hasLatinOrDigit && text.length in 2..20
    }

    private fun resolveLeftRight(
        left: String,
        right: String,
        currentArtist: String,
        knownArtistTokens: Set<String>,
        dashChar: Char = '-'
    ): Pair<String, String>? {
        if (left.length !in 2..65 || right.length < 2) return null
        val rightLower = right.lowercase()
        val leftLower = left.lowercase()
        val rightIsPureVersion = versionMarkers.any { rightLower.startsWith(it) || rightLower == it }
        if (rightIsPureVersion) return null

        // Strip ALL bracketed/parenthetical remix/edit/prod tags from right when checking if right is actually the artist ("Title - Artist")
        val rightCore = right
            .replace(Regex("""\s*\([^)]*\)"""), "")
            .replace(Regex("""\s*\[[^\]]*\]"""), "")
            .trim()
        val leftCore = left
            .replace(Regex("""\s*\([^)]*\)"""), "")
            .replace(Regex("""\s*\[[^\]]*\]"""), "")
            .trim()
        val rightKnown = rightCore.isNotBlank() && matchesKnownArtist(rightCore, knownArtistTokens)
        val leftKnown = leftCore.isNotBlank() && matchesKnownArtist(leftCore, knownArtistTokens)
        val currentMatchesLeft = artistsMatch(currentArtist, left)
        val currentMatchesRight = rightCore.isNotBlank() && artistsMatch(currentArtist, rightCore)

        // Case A: Reversed "Title - Artist" (e.g., "All Star - Smash Mouth", "XXL — 5opka, MellSher", "Киношка - MellSher x 5opka", "Хайп — 5opka")
        val rightLooksLikeCollab = looksLikeCollabArtists(rightCore)
        val leftLooksLikeCollab = looksLikeCollabArtists(leftCore)
        val leftHasCyrillic = leftCore.any { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' }
        val emDashCyrillicTitleToNick = (dashChar == '—' || dashChar == '–') &&
            leftHasCyrillic && isLikelyShortNickname(rightCore)
        if (((rightKnown || (rightLooksLikeCollab && !leftLooksLikeCollab) || emDashCyrillicTitleToNick) && !leftKnown && !currentMatchesLeft) ||
            (currentMatchesRight && !currentMatchesLeft && !leftKnown)
        ) {
            val trailingTags = Regex("""((?:\s*(?:\([^)]*\)|\[[^\]]*\]))+)\s*$""").find(right)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val finalTitle = if (trailingTags.isNotBlank()) "$left $trailingTags" else left
            return finalTitle to cleanFeatFromArtist(rightCore)
        }

        // Case B: Normal "Artist - Title"
        val leftIsVersion = versionMarkers.any { leftLower == it }
        if (!leftIsVersion) {
            val finalArtist = cleanFeatFromArtist(left)
            return right to finalArtist
        }
        return null
    }

    fun splitArtists(rawArtist: String, trackTitle: String = ""): List<String> {
        val result = mutableListOf<String>()
        val seenKeys = HashSet<String>()

        fun addToken(token: String) {
            val cleaned = normalizeUnicode(token)
                .trim(',', ';', '&', '+', ' ', '(', ')', '[', ']')
            if (cleaned.isBlank()) return
            val low = cleaned.lowercase()
            if (low == "unknown" || low == "unknown artist" || low.contains("неизвестный")) return
            val key = transliterateRuToEn(low).replace(Regex("[^a-z0-9]"), "")
            val dedupKey = when (key) {
                "pyatyorka", "pyaterka", "5orka", "piaterka", "pyatorka" -> "5opka"
                else -> key
            }.ifBlank { low }
            if (seenKeys.add(dedupKey)) {
                result.add(cleaned)
            }
        }

        val sepRegex = Regex(
            """\s*(?:,|;|/|&|\+|\sи\s|\sand\s|\swith\s|\svs\.?\s|\sfeat\.?\s|\sft\.?\s|\sfeaturing\s|\sпри\s+уч\.?\s|\s+[xх×]\s+)\s*""",
            RegexOption.IGNORE_CASE
        )
        val normalizedRaw = normalizeUnicode(rawArtist)
        val singleBandWhiteslist = setOf(
            "король и шут", "simon & garfunkel", "florence + the machine",
            "above & beyond", "chase & status", "hall & oates",
            "earth, wind & fire", "kool & the gang", "brooks & dunn",
            "angus & julia stone", "mumford & sons", "of monsters and men",
            "каспийский груз", "время и стекло", "пошлая молли", "мария и медведи"
        )
        if (singleBandWhiteslist.contains(normalizedRaw.trim().lowercase())) {
            addToken(normalizedRaw)
        } else {
            normalizedRaw.split(sepRegex).forEach { addToken(it) }
        }

        if (trackTitle.isNotBlank()) {
            val featRegex = Regex("""(?:\(|\[|\s)(?:feat\.?|ft\.?|featuring|при\s+уч\.?)\s+([^)\]]+)""", RegexOption.IGNORE_CASE)
            featRegex.findAll(normalizeUnicode(trackTitle)).forEach { match ->
                match.groupValues[1].split(sepRegex).forEach { addToken(it) }
            }
        }
        return result
    }

    private fun cleanFeatFromArtist(artistRaw: String): String =
        artistRaw
            .replace(" & ", ", ")
            .replace(Regex("""\s+(?:feat\.?|ft\.?|x|х|×)\s+""", RegexOption.IGNORE_CASE), ", ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun levenshteinAtMost1(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                edits++
                if (edits > 1) return false
                if (a.length > b.length) i++
                else if (b.length > a.length) j++
                else {
                    i++
                    j++
                }
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits <= 1
    }
}
