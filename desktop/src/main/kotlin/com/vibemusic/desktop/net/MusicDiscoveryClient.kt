package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.ChartEntry
import com.vibemusic.desktop.core.OnlineTrack
import com.vibemusic.desktop.core.SearchProviders
import com.vibemusic.desktop.core.SupabaseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Shared server-backed discovery used by PWA, Desktop and iOS. */
class MusicDiscoveryClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun search(
        config: SupabaseConfig,
        query: String,
        provider: String = SearchProviders.ALL
    ): Result<List<OnlineTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val selectedProvider = SearchProviders.normalizeId(provider)
                // The shared edge function accepts one exact provider id. For the unified
                // YouTube source request "all" so both legacy youtube and youtube_music
                // items are included, then filter and label them on the client.
                val requestProvider = if (selectedProvider == SearchProviders.YOUTUBE) {
                    SearchProviders.ALL
                } else {
                    selectedProvider
                }
                val body = buildJsonObject {
                    put("action", "search")
                    put("query", query.trim())
                    put("provider", requestProvider)
                }
                val root = post(config, body)
                val results = root["results"] as? JsonArray ?: JsonArray(emptyList())
                results.mapNotNull { element ->
                    val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
                    parseDiscoveryTrack(obj, selectedProvider)
                }.distinctBy { it.id }
            }
        }

    suspend fun resolveSoundCloud(config: SupabaseConfig, track: OnlineTrack): Result<OnlineTrack> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existingStream = track.streamUrl.orEmpty()
                if (existingStream.startsWith("https://") && !DesktopStreamResolver.isEncryptedStreamUrl(existingStream)) {
                    return@runCatching track
                }
                require(track.provider == "soundcloud" && !track.providerTrackId.isNullOrBlank()) {
                    "Некорректный трек SoundCloud"
                }
                val directResolve = runCatching {
                    val body = buildJsonObject {
                        put("action", "resolve")
                        put("provider", "soundcloud")
                        put("trackId", track.providerTrackId!!)
                    }
                    val root = post(config, body)
                    val stream = root.text("streamUrl")
                    require(stream.startsWith("https://") && !DesktopStreamResolver.isEncryptedStreamUrl(stream)) {
                        "SoundCloud не вернул доступный незашифрованный поток"
                    }
                    track.copy(
                        title = root.text("title").ifBlank { track.title },
                        artist = root.text("artist").ifBlank { track.artist },
                        artworkUrl = root.text("artworkUrl").ifBlank { track.artworkUrl },
                        streamUrl = stream,
                        durationMs = root.number("durationMs").takeIf { it > 0L } ?: track.durationMs,
                        webpageUrl = root.text("webpageUrl").ifBlank { track.webpageUrl },
                        canDownload = root["canDownload"]?.jsonPrimitive?.booleanOrNull == true,
                        downloadUrl = root.text("downloadUrl").ifBlank { null }
                    )
                }
                if (directResolve.isSuccess) return@runCatching directResolve.getOrThrow()

                // Fallback for older deployed edge functions or DRM /cbcs/ streams.
                val found = search(config, "${track.artist} ${track.title}".trim(), "soundcloud").getOrNull().orEmpty()
                val usable = found.filter {
                    val s = it.streamUrl.orEmpty()
                    s.startsWith("https://") && !DesktopStreamResolver.isEncryptedStreamUrl(s)
                }
                val fullTracks = usable.filter { it.durationMs == 0L || it.durationMs > 35_000L }.ifEmpty { usable }
                val match = fullTracks.firstOrNull {
                    it.providerTrackId == track.providerTrackId
                } ?: fullTracks.firstOrNull {
                    it.title.equals(track.title, ignoreCase = true)
                } ?: fullTracks.firstOrNull()
                match ?: throw directResolve.exceptionOrNull() ?: error("SoundCloud не вернул доступный поток")
            }
        }

    suspend fun charts(
        config: SupabaseConfig,
        region: String,
        platform: String = "all"
    ): Result<List<ChartEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val body = buildJsonObject {
                put("action", "charts")
                put("region", region)
                put("platform", platform)
            }
            val root = post(config, body)
            val results = root["items"] as? JsonArray ?: JsonArray(emptyList())
            results.mapIndexedNotNull { index, element ->
                val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
                val title = obj.text("title")
                val artist = obj.text("artist")
                if (title.isBlank() || artist.isBlank()) return@mapIndexedNotNull null
                ChartEntry(
                    rank = obj.number("rank").toInt().takeIf { it > 0 } ?: index + 1,
                    title = title,
                    artist = artist,
                    artworkUrl = obj.text("artworkUrl").ifBlank { null },
                    previewUrl = obj.text("streamUrl").ifBlank { null },
                    source = obj.text("sourceSummary").ifBlank { obj.text("source").ifBlank { "Музыкальный чарт" } },
                    region = region,
                    provider = obj.text("provider").ifBlank { null },
                    providerTrackId = obj.text("providerTrackId").ifBlank { null },
                    webpageUrl = obj.text("webpageUrl").ifBlank { null }
                )
            }
        }
    }

    private fun post(config: SupabaseConfig, body: JsonObject): JsonObject {
        require(config.isConfigured) { "Не настроено подключение к VibeMusic." }
        val builder = Request.Builder()
            .url(config.url.trimEnd('/') + "/functions/v1/music-discovery")
            .header("apikey", config.anonKey.trim())
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(body.toString().toRequestBody(jsonMedia))
        if (!config.anonKey.startsWith("sb_publishable_")) {
            builder.header("Authorization", "Bearer " + config.anonKey.trim())
        }
        return http.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching {
                    json.parseToJsonElement(raw).jsonObject.text("error")
                }.getOrDefault("")
                error(message.ifBlank { "Поиск VibeMusic: HTTP ${response.code}" })
            }
            json.parseToJsonElement(raw).jsonObject
        }
    }

}

internal fun parseDiscoveryTrack(obj: JsonObject, selectedProvider: String): OnlineTrack? {
    val title = obj.text("title")
    val artist = obj.text("artist")
    if (title.isBlank() || artist.isBlank()) return null
    val rawProvider = obj.text("provider").ifBlank { null }
    val providerKey = rawProvider ?: obj.text("source")
    if (!SearchProviders.matches(providerKey, selectedProvider)) return null
    val isYoutube = SearchProviders.isYouTube(providerKey)
    val canonicalProvider = when {
        isYoutube -> SearchProviders.YOUTUBE
        rawProvider != null -> SearchProviders.canonicalId(rawProvider)
        else -> null
    }
    val (cleanTitle, cleanArtist) = if (canonicalProvider == "soundcloud") {
        DesktopStreamResolver.normalizeSwappedSoundCloudMeta(title, artist)
    } else {
        title to artist
    }
    return OnlineTrack(
        id = obj.text("id")
            .ifBlank { obj.text("providerTrackId") }
            .ifBlank { "${canonicalProvider ?: "track"}:${cleanTitle.lowercase()}:${cleanArtist.lowercase()}" },
        title = cleanTitle,
        artist = cleanArtist,
        album = obj.text("album"),
        artworkUrl = obj.text("artworkUrl").ifBlank { null },
        streamUrl = obj.text("streamUrl").ifBlank { null },
        durationMs = obj.number("durationMs"),
        source = SearchProviders.displaySource(obj.text("source"), providerKey),
        webpageUrl = obj.text("webpageUrl").ifBlank { null },
        provider = canonicalProvider,
        providerTrackId = obj.text("providerTrackId").ifBlank { null },
        canDownload = obj["canDownload"]?.jsonPrimitive?.booleanOrNull == true,
        downloadUrl = obj.text("downloadUrl").ifBlank { null }
    )
}

private fun JsonObject.text(name: String): String =
    this[name]?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.number(name: String): Long =
    this[name]?.jsonPrimitive?.longOrNull ?: 0L
