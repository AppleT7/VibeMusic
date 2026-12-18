package com.vibemusic.app.data.local

/**
 * Heuristic detector for clearly labeled AI-generated tracks and known 100%-AI virtual acts.
 * Uses strict word-boundary matching so ordinary words (e.g. "main", "pain", "kawaii") never false-positive.
 */
object AiTrackDetector {

    private val platformSignals = Regex(
        """(?i)(?:^|[\s(\[#,._/-])(?:suno(?:\s*ai)?|udio(?:\s*ai)?|aiva|boomy|mubert|riffusion|soundraw|loudly\s*ai|musicgen|stable\s*audio|aimusic|ai[\s\-_]*generated|made\s+with\s+ai|generated\s+by\s+ai|нейросеть)(?:$|[\s)\],.!/_-])"""
    )

    private val hashtagSignals = Regex(
        """(?i)#(?:suno|udio|aimusic|aigenerated|нейросеть|нейрокавер)\b"""
    )

    private val explicitAiTags = Regex(
        """(?i)(?:\bai\s+(?:cover|remix|version|song|track|music|voice|feat|ft\.?)\b|[\(\[]\s*ai(?:\s+version|\s+cover|\s+music)?\s*[\)\]]|\b(?:ии|нейросеть|нейро)[\s\-]*(?:кавер|версия|трек|песня|ремикс|голос|музыка)\b|\bнейрокавер\b|\bнейропесня\b|\bсгенерировано\s+ии\b|[\(\[]\s*ии\s*[\)\]])"""
    )

    private val knownAiArtists = setOf(
        "the velvet sundown",
        "breaking rust",
        "aventhis",
        "xania monet",
        "sienna rose",
        "fn meka",
        "noonoouri",
        "suno ai",
        "udio ai",
        "ai generated",
        "нейросеть"
    )

    fun isAiTrack(
        title: String,
        artist: String,
        album: String = "",
        extraMeta: String = ""
    ): Boolean {
        val artistNorm = artist.lowercase().trim()
        if (artistNorm.split(",", "&", ";").any { part ->
                part.trim() in knownAiArtists
            }
        ) {
            return true
        }
        val combined = "$title $artist $album $extraMeta"
        return platformSignals.containsMatchIn(combined) ||
            hashtagSignals.containsMatchIn(combined) ||
            explicitAiTags.containsMatchIn(combined)
    }

    fun isAiTrack(track: TrackEntity): Boolean =
        isAiTrack(
            title = track.title,
            artist = track.artist,
            album = track.album,
            extraMeta = track.moodTags
        )
}
