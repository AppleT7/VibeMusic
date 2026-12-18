package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.CommunityTrackEntity
import com.vibemusic.app.data.prefs.SocialAccountState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TrackVerificationResult(
    val allowed: Boolean,
    val reason: String = "",
    val isVerifiedArtist: Boolean = false,
    val matchedProtectedArtist: String = ""
)

class ArtistVerificationGuard {
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun verifyPublish(
        artistRaw: String,
        titleRaw: String,
        account: SocialAccountState,
        existingCommunityTracks: List<CommunityTrackEntity>
    ): TrackVerificationResult = withContext(Dispatchers.IO) {
        val artist = artistRaw.trim()
        val title = titleRaw.trim()

        if (!account.isSignedIn) {
            return@withContext TrackVerificationResult(
                allowed = false,
                reason = "Чтобы выложить трек в общий чарт, сначала войдите в аккаунт или создайте профиль."
            )
        }
        if (artist.length < 2 || artist.length > 48) {
            return@withContext TrackVerificationResult(
                allowed = false,
                reason = "Имя артиста должно содержать от 2 до 48 символов."
            )
        }
        if (title.length < 2) {
            return@withContext TrackVerificationResult(
                allowed = false,
                reason = "Укажите корректное название трека."
            )
        }

        val fullSlug = normalizeSlug(artist)
        val verifiedOwnerSlug = normalizeSlug(account.verifiedArtistName)
        val isExplicitVerifiedForThis = account.role.equals("admin", ignoreCase = true) ||
            (verifiedOwnerSlug.isNotBlank() && verifiedOwnerSlug == fullSlug)

        if (isExplicitVerifiedForThis) {
            return@withContext TrackVerificationResult(
                allowed = true,
                isVerifiedArtist = true
            )
        }

        // Split collaborations so "MyNick feat. madk1d" or "MyNick & FACE" cannot sneak past
        val parts = splitArtistParts(artist)
        for (part in parts) {
            val partSlug = normalizeSlug(part)
            if (partSlug.length < 2) continue

            // 1. Check built-in protected famous artists list (instant, works even offline)
            val protectedDisplay = findProtectedArtist(partSlug)
            if (protectedDisplay != null) {
                return@withContext TrackVerificationResult(
                    allowed = false,
                    matchedProtectedArtist = protectedDisplay,
                    reason = "Имя «$part» совпадает с известным артистом ($protectedDisplay). Публикация от чужого имени заблокирована — используйте свой псевдоним или подтвердите статус артиста."
                )
            }

            // 2. Check existing community catalog ownership (cannot steal another author's alias)
            val conflictTrack = existingCommunityTracks.firstOrNull { existing ->
                val existingParts = splitArtistParts(existing.artist).map { normalizeSlug(it) }
                partSlug in existingParts &&
                    existing.uploaderId.isNotBlank() &&
                    existing.uploaderId != account.userId &&
                    existing.moderationStatus != "rejected"
            }
            if (conflictTrack != null) {
                val ownerTag = conflictTrack.uploaderPublicId.ifBlank { conflictTrack.artist }
                return@withContext TrackVerificationResult(
                    allowed = false,
                    reason = "Псевдоним «$part» уже занят другим автором VibeMusic ($ownerTag). Для совместного трека или подтверждения обратитесь к модерации."
                )
            }
        }

        // 3. Live Deezer + iTunes catalog guard against any famous artist not in static list
        for (part in parts) {
            if (part.length < 3) continue
            val catalogHit = checkLiveExternalCatalog(part)
            if (catalogHit != null) {
                return@withContext TrackVerificationResult(
                    allowed = false,
                    matchedProtectedArtist = catalogHit,
                    reason = "Артист «$part» найден в мировых музыкальных каталогах ($catalogHit). Загружать треки от чужого имени нельзя."
                )
            }
        }

        // 4. Check if exact (artist + title) is already a published commercial song on iTunes
        val commercialSong = checkCommercialSongMatch(artist, title)
        if (commercialSong != null) {
            return@withContext TrackVerificationResult(
                allowed = false,
                reason = "Трек «$commercialSong» найден в официальном музыкальном каталоге. Перезалив чужих коммерческих релизов запрещён."
            )
        }

        TrackVerificationResult(
            allowed = true,
            isVerifiedArtist = account.isVerifiedArtistAccount
        )
    }

    private fun checkLiveExternalCatalog(artistPart: String): String? {
        val targetSlug = normalizeSlug(artistPart)
        if (targetSlug.length < 3) return null

        // Check Deezer Artists (fast JSON, no API key needed)
        runCatching {
            val url = "https://api.deezer.com/search/artist?q=${enc(artistPart)}&limit=5"
            val req = Request.Builder().url(url).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name")
                    val fans = obj.optInt("nb_fan", 0)
                    if (fans >= 300 && normalizeSlug(name) == targetSlug) {
                        return name
                    }
                }
            }
        }

        // Check iTunes Artist Search as fallback
        runCatching {
            val url = "https://itunes.apple.com/search?term=${enc(artistPart)}&entity=musicArtist&limit=5"
            val req = Request.Builder().url(url).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@use
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("artistName")
                    val genre = obj.optString("primaryGenreName")
                    if (genre.isNotBlank() && normalizeSlug(name) == targetSlug) {
                        return name
                    }
                }
            }
        }
        return null
    }

    private fun checkCommercialSongMatch(artist: String, title: String): String? {
        val aSlug = normalizeSlug(artist)
        val tSlug = normalizeSlug(title)
        if (aSlug.length < 3 || tSlug.length < 3) return null

        return runCatching {
            val q = enc("$artist $title")
            val url = "https://itunes.apple.com/search?term=$q&entity=song&limit=5"
            val req = Request.Builder().url(url).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@use null
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val foundArtist = obj.optString("artistName")
                    val foundTitle = obj.optString("trackName")
                    if (normalizeSlug(foundArtist) == aSlug && normalizeSlug(foundTitle) == tSlug) {
                        return@use "$foundArtist — $foundTitle"
                    }
                }
                null
            }
        }.getOrNull()
    }

    companion object {
        private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        fun splitArtistParts(raw: String): List<String> {
            val parts = raw.split(
                Regex("""(,|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|\bx\b|\bи\b|/|\+)""", RegexOption.IGNORE_CASE)
            ).map { it.trim() }.filter { it.isNotBlank() }
            return (listOf(raw.trim()) + parts).distinct()
        }

        /**
         * Folds Cyrillic phonetic aliases, Cyrillic-Latin homoglyphs, and leet-speak
         * so e.g. "madk1d", "madkid", "mаdk1d", "мэдкид", "медкид" produce the canonical slug.
         */
        fun normalizeSlug(raw: String): String {
            var s = raw.trim().lowercase()
            // Multi-char Russian transliterations / aliases
            val wordAliases = listOf(
                "мэдкид" to "madkid",
                "медкид" to "madkid",
                "мэдкит" to "madkid",
                "медкит" to "madkid",
                "мадкид" to "madkid",
                "виллиан" to "villian",
                "виллан" to "villian",
                "фейс" to "face",
                "макан" to "macan",
                "егоркрид" to "egorkreed",
                "егор крид" to "egorkreed",
                "крид" to "kreed",
                "моргенштерн" to "morgenshtern",
                "токсис" to "toxis",
                "мияги" to "miyagi",
                "эндшпиль" to "endshpil",
                "скриптонит" to "scriptonite",
                "оксимирон" to "oxxxymiron",
                "кизару" to "kizaru",
                "бигбейбитейп" to "bigbabytape",
                "френдлитаг" to "friendlythug52ngg",
                "айсгергерт" to "icegergert",
                "тифест" to "tfest",
                "фараон" to "pharaoh",
                "баста" to "basta",
                "зиверт" to "zivert",
                "инстасамка" to "instasamka",
                "дора" to "dora",
                "лсп" to "lsp",
                "обладает" to "obladaet",
                "федук" to "feduk",
                "майот" to "mayot",
                "огбуда" to "ogbuda"
            )
            for ((k, v) in wordAliases) {
                s = s.replace(k, v)
            }

            // Letter-by-letter Cyrillic -> Latin transliteration + homoglyph folding
            val sb = StringBuilder(s.length)
            for (ch in s) {
                when (ch) {
                    // Cyrillic homoglyphs & transliteration
                    'а' -> sb.append('a')
                    'б' -> sb.append('b')
                    'в' -> sb.append('v')
                    'г' -> sb.append('g')
                    'д' -> sb.append('d')
                    'е', 'ё', 'э' -> sb.append('e')
                    'ж' -> sb.append("zh")
                    'з' -> sb.append('z')
                    'и', 'й', 'ы' -> sb.append('i')
                    'к' -> sb.append('k')
                    'л' -> sb.append('l')
                    'м' -> sb.append('m')
                    'н' -> sb.append('n')
                    'о' -> sb.append('o')
                    'п' -> sb.append('p')
                    'р' -> sb.append('r')
                    'с' -> sb.append('c') // covers Cyrillic 'с' homoglyph -> handled later if needed; also add second pass below
                    'т' -> sb.append('t')
                    'у' -> sb.append('u')
                    'ф' -> sb.append('f')
                    'х' -> sb.append('h')
                    'ц' -> sb.append("ts")
                    'ч' -> sb.append("ch")
                    'ш' -> sb.append("sh")
                    'щ' -> sb.append("sch")
                    'ю' -> sb.append("yu")
                    'я' -> sb.append("ya")
                    // Leet substitutions
                    '0' -> sb.append('o')
                    '1' -> sb.append('i')
                    '3' -> sb.append('e')
                    '4' -> sb.append('a')
                    '5', '$' -> sb.append('s')
                    '7' -> sb.append('t')
                    else -> if (ch in 'a'..'z' || ch in '0'..'9') sb.append(ch)
                }
            }
            return sb.toString()
        }

        private val PROTECTED_ARTISTS: Map<String, String> = mapOf(
            "madkid" to "madk1d",
            "medkid" to "madk1d",
            "madk1d" to "madk1d",
            "villian" to "VILLIAN",
            "vilian" to "VILLIAN",
            "face" to "FACE",
            "macan" to "MACAN",
            "egorkreed" to "Егор Крид",
            "egorkrid" to "Егор Крид",
            "morgenshtern" to "MORGENSHTERN",
            "toxis" to "Toxi$",
            "toxics" to "Toxi$",
            "miyagi" to "MiyaGi",
            "endshpil" to "Эндшпиль",
            "scriptonite" to "Скриптонит",
            "skriptonit" to "Скриптонит",
            "oxxxymiron" to "Oxxxymiron",
            "oximiron" to "Oxxxymiron",
            "kizaru" to "kizaru",
            "bigbabytape" to "Big Baby Tape",
            "friendlythug52ngg" to "FRIENDLY THUG 52 NGG",
            "icegergert" to "ICEGERGERT",
            "tfest" to "T-Fest",
            "pharaoh" to "PHARAOH",
            "basta" to "Баста",
            "zivert" to "Zivert",
            "instasamka" to "INSTASAMKA",
            "dora" to "Дора",
            "thrillpill" to "THRILL PILL",
            "lsp" to "ЛСП",
            "slavamarlow" to "SLAVA MARLOW",
            "obladaet" to "OBLADAET",
            "feduk" to "FEDUK",
            "mayot" to "MAYOT",
            "ogbuda" to "OG Buda",
            "sodaluv" to "SODA LUV",
            "yanix" to "Yanix",
            "heronwater" to "Heronwater",
            "kaiangel" to "Kai Angel",
            "9mice" to "9mice",
            "drake" to "Drake",
            "theweeknd" to "The Weeknd",
            "travisscott" to "Travis Scott",
            "kanyewest" to "Kanye West",
            "eminem" to "Eminem",
            "billieeilish" to "Billie Eilish",
            "taylorswift" to "Taylor Swift",
            "playboicarti" to "Playboi Carti",
            "kendricklamar" to "Kendrick Lamar",
            "postmalone" to "Post Malone",
            "badbunny" to "Bad Bunny",
            "arianagrande" to "Ariana Grande",
            "dualipa" to "Dua Lipa",
            "justinbieber" to "Justin Bieber",
            "imaginedragons" to "Imagine Dragons",
            "linkinpark" to "Linkin Park"
        )

        fun findProtectedArtist(slug: String): String? = PROTECTED_ARTISTS[slug]
    }
}
