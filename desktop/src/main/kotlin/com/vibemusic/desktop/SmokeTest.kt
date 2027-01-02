package com.vibemusic.desktop

import com.vibemusic.desktop.audio.DesktopAudioEngine
import com.vibemusic.desktop.core.HudLayoutPayload
import com.vibemusic.desktop.core.LibraryScanner
import com.vibemusic.desktop.core.ShellPreset
import com.vibemusic.desktop.core.Vm2ThemeCodec
import com.vibemusic.desktop.core.paletteFor
import com.vibemusic.desktop.core.AppBuildInfo
import com.vibemusic.desktop.core.DesktopLibraryData
import com.vibemusic.desktop.core.DesktopLibraryStore
import com.vibemusic.desktop.core.DesktopPlaylist
import com.vibemusic.desktop.core.DesktopTrackRecord
import com.vibemusic.desktop.net.ArtistVerificationGuard
import com.vibemusic.desktop.net.ChartsClient
import com.vibemusic.desktop.net.EmailDomainValidator
import com.vibemusic.desktop.net.SupabaseClient
import com.vibemusic.desktop.net.YtDlpService
import kotlinx.coroutines.runBlocking
import java.io.File

fun main() = runBlocking {
    var failures = 0
    fun check(name: String, ok: Boolean, detail: String = "") {
        println((if (ok) "PASS  " else "FAIL  ") + name + if (detail.isNotBlank()) " — $detail" else "")
        if (!ok) failures++
    }

    val offlineMode = System.getenv("VIBEMUSIC_SMOKE_OFFLINE")?.trim() == "1"
    val tmpRoot = File(System.getenv("VIBEMUSIC_SMOKE_TMP")?.takeIf { it.isNotBlank() } ?: System.getProperty("java.io.tmpdir"))
    val musicDir = File(tmpRoot, "vibemusic-music").apply { mkdirs() }
    val toneMp3 = File(musicDir, "test-tone.mp3")
    val toneWav = File(musicDir, "test-tone-2.wav")
    val hasFfmpeg = runCatching {
        ProcessBuilder("ffmpeg", "-version").redirectErrorStream(true).start().waitFor() == 0
    }.getOrDefault(false)
    if (hasFfmpeg) {
        if (!toneMp3.isFile || toneMp3.length() < 20_000L) {
            ProcessBuilder("ffmpeg", "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=5", "-q:a", "4", toneMp3.absolutePath)
                .redirectErrorStream(true).start().waitFor()
        }
        if (!toneWav.isFile || toneWav.length() < 20_000L) {
            ProcessBuilder("ffmpeg", "-y", "-f", "lavfi", "-i", "sine=frequency=523:duration=5", toneWav.absolutePath)
                .redirectErrorStream(true).start().waitFor()
        }
    }
    val tracks = if (toneMp3.isFile || toneWav.isFile) {
        LibraryScanner.scan(listOf(musicDir.absolutePath), minDurationMs = 0L)
    } else {
        emptyList()
    }
    if (offlineMode && !hasFfmpeg && tracks.isEmpty()) {
        println("SKIP  library-scanner — ffmpeg not installed in offline CI mode")
    } else {
        check("library-scanner", tracks.size >= 2, "tracks=${tracks.size} titles=${tracks.map { it.title }} durations=${tracks.map { it.durationMs }}")
    }

    // Personal collection persistence (favorites, playlists, history) with a temp file.
    val collectionDir = File(System.getProperty("java.io.tmpdir"), "vibemusic-collection-smoke-${System.nanoTime()}")
    val collectionFile = File(collectionDir, "library.json")
    val collectionStore = DesktopLibraryStore(collectionFile)
    val sampleTrack = DesktopTrackRecord(
        id = "local:smoke",
        title = "Smoke Track",
        artist = "VibeMusic QA",
        durationMs = 123000L,
        localPath = File(collectionDir, "sample.mp3").absolutePath,
        source = "Локальная библиотека",
        membershipId = com.vibemusic.desktop.core.DesktopLibraryIds.newUuid(),
        eventId = com.vibemusic.desktop.core.DesktopLibraryIds.newUuid(),
        playedAt = 1_700_000_000_000L,
        position = 1024L
    )
    val samplePlaylist = DesktopPlaylist(
        id = com.vibemusic.desktop.core.DesktopLibraryIds.newUuid(),
        name = "Smoke Playlist",
        tracks = listOf(sampleTrack)
    )
    val savedCollection = DesktopLibraryData(
        favorites = listOf(sampleTrack),
        playlists = listOf(samplePlaylist),
        history = listOf(sampleTrack)
    )
    val collectionRoundTrip = runCatching {
        collectionStore.save(savedCollection)
        DesktopLibraryStore(collectionFile).load()
    }.getOrNull()
    check(
        "desktop-library-persistence",
        collectionRoundTrip == savedCollection && collectionFile.isFile && collectionFile.length() > 0,
        "favorites=${collectionRoundTrip?.favorites?.size} playlists=${collectionRoundTrip?.playlists?.size} history=${collectionRoundTrip?.history?.size}"
    )
    collectionDir.deleteRecursively()

    // VM2 round-trip including HUD layouts
    val pal = paletteFor(ShellPreset.SPOTIFY).copy(
        accent = 0xFF123456,
        playerLayout = com.vibemusic.desktop.core.PlayerLayoutStyle.CUSTOM_HUD,
        hudLayouts = mapOf(
            "PLAY_PAUSE" to HudLayoutPayload(0.12f, 0.88f, 1.2f, 0.9f, true),
            "EQ_BTN" to HudLayoutPayload(0.8f, 0.2f, 0.8f, 0.5f, false)
        )
    )
    val code = Vm2ThemeCodec.export(pal, "Smoke Theme", "QA")
    val decoded = Vm2ThemeCodec.decode(code).getOrThrow()
    check(
        "vm2-roundtrip",
        code.startsWith("VM2:") && decoded.accent == pal.accent && decoded.hudLayouts == pal.hudLayouts &&
            decoded.playerLayout == pal.playerLayout && decoded.preset == pal.preset,
        "codeLen=${code.length} layouts=${decoded.hudLayouts.keys}"
    )
    // Legacy VM1-like JSON without hudLayouts must still decode
    val legacy = Vm2ThemeCodec.decode("""{"version":1,"stylePreset":"APPLE","accent":4281557564}""").getOrThrow()
    check("vm1-decode", legacy.preset == ShellPreset.APPLE && legacy.hudLayouts.isEmpty(), "preset=${legacy.preset}")

    // Charts via network
    val charts = ChartsClient()
    if (offlineMode) {
        println("SKIP  apple-charts — VIBEMUSIC_SMOKE_OFFLINE=1")
    } else {
        val chartRes = charts.fetchCharts("Мир")
        check("apple-charts", chartRes.isSuccess && chartRes.getOrNull()!!.isNotEmpty(),
            chartRes.exceptionOrNull()?.message ?: "entries=${chartRes.getOrNull()?.size} top=${chartRes.getOrNull()?.firstOrNull()?.let { "${it.title} — ${it.artist}" }}")
    }

    // yt-dlp search
    val ytdlp = YtDlpService()
    val hasYtDlp = ytdlp.findYtDlp() != null
    if (offlineMode && !hasYtDlp) {
        println("SKIP  ytdlp-present — yt-dlp not installed in offline CI mode")
    } else {
        check("ytdlp-present", hasYtDlp, ytdlp.toolsStatus())
    }
    if (offlineMode) {
        println("SKIP  ytdlp-search — VIBEMUSIC_SMOKE_OFFLINE=1")
        println("SKIP  ytdlp-stream-resolve — VIBEMUSIC_SMOKE_OFFLINE=1")
        println("SKIP  itunes-search — VIBEMUSIC_SMOKE_OFFLINE=1")
    } else {
        val search = ytdlp.search("Rick Astley Never Gonna Give You Up", 3)
        check("ytdlp-search", search.isSuccess && search.getOrNull()!!.isNotEmpty(),
            search.exceptionOrNull()?.message ?: "results=${search.getOrNull()?.size} first=${search.getOrNull()?.firstOrNull()?.title}")
        if (search.isSuccess) {
            val first = search.getOrNull()!!.firstOrNull()
            val web = first?.webpageUrl
            if (web != null) {
                val stream = ytdlp.resolveStreamUrl(web)
                check("ytdlp-stream-resolve", stream.isSuccess && stream.getOrNull()!!.startsWith("http"),
                    stream.exceptionOrNull()?.message ?: "urlLen=${stream.getOrNull()?.length}")
            }
        }

        // iTunes search (fallback source)
        val itunes = charts.searchItunes("Rick Astley")
        check("itunes-search", itunes.isSuccess && itunes.getOrNull()!!.isNotEmpty(),
            itunes.exceptionOrNull()?.message ?: "results=${itunes.getOrNull()?.size} first=${itunes.getOrNull()?.firstOrNull()?.title}")
    }

    // yt-dlp download -> MP3 using a local HTTP source (proves downloader/ffmpeg pipeline without CDN dependency)
    if (offlineMode && (!hasYtDlp || !toneMp3.isFile)) {
        println("SKIP  ytdlp-download-mp3-pipeline — yt-dlp/ffmpeg fixture unavailable in offline CI mode")
    } else {
        val dlDir = File(tmpRoot, "vibemusic-downloads").apply { mkdirs() }
        dlDir.listFiles()?.forEach { if (it.name.startsWith("smoke")) it.delete() }
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val bytes = toneMp3.readBytes()
            ex.responseHeaders.add("Content-Type", "audio/mpeg")
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
        val port = server.address.port
        val dl = ytdlp.downloadAudio("http://127.0.0.1:$port/test-tone.mp3", dlDir, "mp3", "smoke")
        server.stop(0)
        val f = dl.getOrNull()
        check("ytdlp-download-mp3-pipeline", dl.isSuccess && f != null && f.exists() && f.length() > 10_000,
            dl.exceptionOrNull()?.message ?: "file=${f?.name} bytes=${f?.length()}")
    }

    // Security guards and real Supabase REST connectivity (uses generated build config / env)
    if (offlineMode) {
        println("SKIP  supabase-rest-connection — VIBEMUSIC_SMOKE_OFFLINE=1")
    } else {
        val supabase = SupabaseClient()
        val conn = supabase.testConnection(AppBuildInfo.supabaseUrl, AppBuildInfo.supabaseAnonKey)
        check("supabase-rest-connection", conn.isSuccess,
            conn.exceptionOrNull()?.message ?: "configured=${AppBuildInfo.supabaseUrl.isNotBlank()} schema=ok")
    }
    val badEmail = EmailDomainValidator.validateSyntaxAndDomain("user@gmial.com")
    val mailComOk = EmailDomainValidator.validateSyntaxAndDomain("user@mail.com")
    val disposableBad = EmailDomainValidator.validateSyntaxAndDomain("user@tempmail.org")
    check("email-domain-typo-guard", badEmail != null && mailComOk == null && disposableBad != null,
        "typoRejected=${badEmail != null} mailComAllowed=${mailComOk == null} disposableRejected=${disposableBad != null}")
    val impersonation = runCatching { ArtistVerificationGuard.check("Some Song", "MadKid") }
    check("artist-impersonation-guard", impersonation.isFailure,
        impersonation.exceptionOrNull()?.message ?: "not blocked")

    // VLC playback + EQ (wait briefly for async engine initialization)
    val engine = DesktopAudioEngine()
    var vlcWait = 0
    while (!engine.isAvailable && vlcWait < 35) {
        kotlinx.coroutines.delay(150)
        vlcWait++
    }
    if (offlineMode && !engine.isAvailable) {
        println("SKIP  vlc-initialized — libVLC not installed in offline CI mode")
    } else {
        check("vlc-initialized", engine.isAvailable, "engine=${engine.state.value.engine}")
    }
    if (engine.isAvailable && tracks.isNotEmpty()) {
        val t = tracks.first()
        engine.setEqualizer(listOf(6f, 4f, 2f, 0f, -1f, 1f, 3f, 4f, 4f, 4f), 0f, true)
        engine.play(t.path, t.title, t.artist, t.artworkPath, t.durationMs)
        var waited = 0
        while (waited < 40 && !(engine.state.value.isPlaying && engine.state.value.positionMs > 700)) {
            kotlinx.coroutines.delay(150)
            waited++
        }
        val st = engine.state.value
        check("vlc-play-local-mp3", st.isPlaying && st.positionMs > 700 && st.durationMs > 3000,
            "playing=${st.isPlaying} pos=${st.positionMs} dur=${st.durationMs} err=${st.error}")
        engine.seekTo(1500)
        kotlinx.coroutines.delay(500)
        check("vlc-seek", engine.state.value.positionMs >= 1300, "pos=${engine.state.value.positionMs}")
        engine.setVolume(35)
        kotlinx.coroutines.delay(200)
        check("vlc-volume", engine.state.value.volume == 35, "vol=${engine.state.value.volume}")
        engine.stop()
    }
    engine.release()
    // Tiny delay to let VLC thread release
    kotlinx.coroutines.delay(500)
    println(if (failures == 0) "SMOKE_OK" else "SMOKE_FAILED:$failures")
    if (failures > 0) kotlin.system.exitProcess(1)
}
