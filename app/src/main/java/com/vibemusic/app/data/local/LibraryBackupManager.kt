package com.vibemusic.app.data.local

import android.content.Context
import android.net.Uri
import com.vibemusic.app.data.prefs.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object LibraryBackupManager {

    suspend fun exportBackupToUri(
        context: Context,
        destUri: Uri,
        db: AppDatabase,
        prefs: AppPreferences
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val tracks = db.trackDao().getAllTracksOnce()
            val trackById = tracks.associateBy { it.id }
            val playlists = db.playlistDao().getAllPlaylistsOnce()
            val refs = db.playlistDao().getAllCrossRefsOnce()
            val savedQueues = db.savedQueueDao().getAllOnce()

            val tracksArr = JSONArray()
            tracks.forEach { t ->
                tracksArr.put(JSONObject().apply {
                    put("title", t.title)
                    put("artist", t.artist)
                    put("album", t.album)
                    put("uri", t.uri)
                    put("remoteId", t.remoteId ?: "")
                    put("isFavorite", t.isFavorite)
                    put("playCount", t.playCount)
                    put("lastPlayedAt", t.lastPlayedAt)
                    put("lyrics", t.lyrics ?: "")
                    put("moodTags", t.moodTags)
                    put("lyricsOffsetMs", t.lyricsOffsetMs)
                    put("dislikedInWave", t.dislikedInWave)
                    put("totalListenMs", t.totalListenMs)
                })
            }

            val playlistsArr = JSONArray()
            playlists.forEach { p ->
                val trackKeys = JSONArray()
                refs.filter { it.playlistId == p.id }.forEach { ref ->
                    val t = trackById[ref.trackId] ?: return@forEach
                    trackKeys.put(JSONObject().apply {
                        put("title", t.title)
                        put("artist", t.artist)
                        put("remoteId", t.remoteId ?: "")
                    })
                }
                playlistsArr.put(JSONObject().apply {
                    put("name", p.name)
                    put("description", p.description)
                    put("tracks", trackKeys)
                })
            }

            val queuesArr = JSONArray()
            savedQueues.forEach { q ->
                queuesArr.put(JSONObject().apply {
                    put("name", q.name)
                    put("trackIdsJson", q.trackIdsJson)
                    put("currentIndex", q.currentIndex)
                    put("positionMs", q.positionMs)
                })
            }

            val root = JSONObject().apply {
                put("version", 3)
                put("exportedAt", System.currentTimeMillis())
                put("themeCode", prefs.exportThemeCode())
                put("tracks", tracksArr)
                put("playlists", playlistsArr)
                put("savedQueues", queuesArr)
            }

            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Не удалось открыть файл для записи")

            tracks.size
        }
    }

    suspend fun importBackupFromUri(
        context: Context,
        srcUri: Uri,
        db: AppDatabase,
        prefs: AppPreferences
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(srcUri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: error("Не удалось прочитать файл")

            val root = JSONObject(text)
            val themeCode = root.optCleanString("themeCode")
            if (themeCode.isNotBlank()) {
                prefs.importThemeCode(themeCode)
            }

            val trackDao = db.trackDao()
            val playlistDao = db.playlistDao()
            val existing = trackDao.getAllTracksOnce()
            var restoredCount = 0

            val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
            for (i in 0 until tracksArr.length()) {
                val obj = tracksArr.optJSONObject(i) ?: continue
                val title = obj.optCleanString("title")
                val artist = obj.optCleanString("artist")
                val uri = obj.optCleanString("uri")
                val remoteId = obj.optCleanString("remoteId")
                val match = existing.firstOrNull {
                    (remoteId.isNotBlank() && it.remoteId == remoteId) ||
                        it.uri == uri ||
                        (TrackMetadataCleaner.coreTitleKey(it.title) == TrackMetadataCleaner.coreTitleKey(title) &&
                            TrackMetadataCleaner.artistsMatch(it.artist, artist))
                }
                if (match != null) {
                    val lyrics = obj.optCleanString("lyrics").takeIf { it.isNotBlank() } ?: match.lyrics
                    val tags = obj.optCleanString("moodTags").takeIf { it.isNotBlank() } ?: match.moodTags
                    trackDao.update(
                        match.copy(
                            isFavorite = match.isFavorite || obj.optBoolean("isFavorite", false),
                            playCount = maxOf(match.playCount, obj.optInt("playCount", 0)),
                            lastPlayedAt = maxOf(match.lastPlayedAt, obj.optLong("lastPlayedAt", 0L)),
                            lyrics = lyrics,
                            moodTags = tags,
                            lyricsOffsetMs = obj.optLong("lyricsOffsetMs", match.lyricsOffsetMs),
                            dislikedInWave = obj.optBoolean("dislikedInWave", match.dislikedInWave),
                            totalListenMs = maxOf(match.totalListenMs, obj.optLong("totalListenMs", 0L))
                        )
                    )
                    restoredCount++
                }
            }

            val existingPlaylists = playlistDao.getAllPlaylistsOnce()
            val playlistsArr = root.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until playlistsArr.length()) {
                val pObj = playlistsArr.optJSONObject(i) ?: continue
                val name = pObj.optCleanString("name")
                if (name.isBlank()) continue
                val pid = existingPlaylists.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
                    ?: playlistDao.insertPlaylist(PlaylistEntity(name = name, description = pObj.optCleanString("description")))
                val pTracks = pObj.optJSONArray("tracks") ?: continue
                for (j in 0 until pTracks.length()) {
                    val refObj = pTracks.optJSONObject(j) ?: continue
                    val title = refObj.optCleanString("title")
                    val artist = refObj.optCleanString("artist")
                    val remoteId = refObj.optCleanString("remoteId")
                    val match = existing.firstOrNull {
                        (remoteId.isNotBlank() && it.remoteId == remoteId) ||
                            (TrackMetadataCleaner.coreTitleKey(it.title) == TrackMetadataCleaner.coreTitleKey(title) &&
                                TrackMetadataCleaner.artistsMatch(it.artist, artist))
                    } ?: continue
                    val pos = playlistDao.nextPosition(pid)
                    playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(pid, match.id, pos))
                }
            }
            restoredCount
        }
    }

    suspend fun exportPlaylistM3u8ToUri(
        context: Context,
        destUri: Uri,
        playlistWithTracks: PlaylistWithTracks
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val content = buildString {
                appendLine("#EXTM3U")
                appendLine("#PLAYLIST:${playlistWithTracks.playlist.name}")
                playlistWithTracks.tracks.forEach { t ->
                    val sec = (t.durationMs / 1000).coerceAtLeast(0)
                    appendLine("#EXTINF:$sec,${t.artist} - ${t.title}")
                    appendLine(t.filePath.ifBlank { t.uri })
                }
            }
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: error("Не удалось сохранить плейлист")
            playlistWithTracks.tracks.size
        }
    }
}
