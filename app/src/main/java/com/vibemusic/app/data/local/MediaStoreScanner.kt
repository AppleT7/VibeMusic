package com.vibemusic.app.data.local

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MediaStoreScanner(private val context: Context) {

    private val excludedPathFragments = listOf(
        "/music/samsung/",
        "/alarms/",
        "/ringtones/",
        "/notifications/",
        "/recordings/",
        "/whatsapp/",
        "/telegram/",
        "/music/telegram/",
        "/flm user files/",
        "/fl studio/",
        "/beats/",
        "/samples/",
        "/loops/",
        "/android/media/",
        "/system/"
    )

    private val beatTitleRegex = Regex(
        "\\b\\d{2,3}\\s?bpm\\b|type beat|\\binstrumental\\b|\\bминус\\b|\\bbeat\\b.*\\bv\\d+",
        RegexOption.IGNORE_CASE
    )

    suspend fun scanDeviceAudio(): List<TrackEntity> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<TrackEntity>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.IS_MUSIC,
            MediaStore.Audio.Media.IS_ALARM,
            MediaStore.Audio.Media.IS_RINGTONE,
            MediaStore.Audio.Media.IS_NOTIFICATION
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
            "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND " +
            "${MediaStore.Audio.Media.DURATION} >= 25000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val filePath = cursor.getString(dataCol).orEmpty()
                    val lowerPath = filePath.lowercase()
                    if (lowerPath.endsWith(".wav") ||
                        lowerPath.endsWith(".aiff") ||
                        excludedPathFragments.any { lowerPath.contains(it) }
                    ) {
                        continue
                    }

                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val displayName = cursor.getString(displayNameCol).orEmpty()
                    var title = cursor.getString(titleCol)?.trim().orEmpty()
                    if (beatTitleRegex.containsMatchIn(title) || beatTitleRegex.containsMatchIn(displayName)) {
                        continue
                    }
                    var artist = cursor.getString(artistCol)?.trim().orEmpty()
                    var album = cursor.getString(albumCol)?.trim().orEmpty()
                    val duration = cursor.getLong(durationCol)

                    if (artist.equals("<unknown>", ignoreCase = true)) artist = ""

                    val coverFile = File(coversDir, "local_${id}.jpg")
                    var artworkUri: String? = if (coverFile.exists() && coverFile.length() > 0) {
                        coverFile.toURI().toString()
                    } else null

                    // Read embedded ID3/MP4 metadata & cover art if missing
                    if (artist.isBlank() || artworkUri == null) {
                        val mmr = MediaMetadataRetriever()
                        runCatching {
                            if (filePath.isNotBlank() && File(filePath).canRead()) {
                                mmr.setDataSource(filePath)
                            } else {
                                mmr.setDataSource(context, contentUri)
                            }

                            if (artist.isBlank()) {
                                artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                                    ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                                    ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR)
                                    ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                                    ?: ""
                                artist = artist.trim()
                            }
                            if (title.isBlank()) {
                                title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty()
                            }
                            if (album.isBlank()) {
                                album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim().orEmpty()
                            }

                            if (artworkUri == null) {
                                val picBytes = mmr.embeddedPicture
                                if (picBytes != null && picBytes.isNotEmpty()) {
                                    coverFile.writeBytes(picBytes)
                                    artworkUri = coverFile.toURI().toString()
                                }
                            }
                        }
                        runCatching { mmr.release() }
                    }

                    // Fallback thumbnail via ContentResolver (Android 10+)
                    if (artworkUri == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        runCatching {
                            val bmp = context.contentResolver.loadThumbnail(contentUri, Size(512, 512), null)
                            FileOutputStream(coverFile).use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                            }
                            artworkUri = coverFile.toURI().toString()
                        }
                    }

                    // Fallback: parse "Artist - Title" from title or filename
                    val baseName = displayName.substringBeforeLast('.').trim()
                    if (title.isBlank()) title = baseName.ifBlank { "Без названия" }

                    if (artist.isBlank() || artist.equals("<unknown>", ignoreCase = true)) {
                        val candidate = if (title.contains(" - ")) title else if (baseName.contains(" - ")) baseName else ""
                        if (candidate.isNotBlank()) {
                            val parts = candidate.split(" - ", limit = 2)
                            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                                artist = parts[0].trim()
                                title = parts[1].trim()
                            }
                        }
                    }

                    if (artist.isBlank() || artist.equals("<unknown>", ignoreCase = true)) {
                        artist = "Неизвестный исполнитель"
                    }

                    tracks.add(
                        TrackEntity(
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = duration,
                            uri = contentUri.toString(),
                            filePath = filePath,
                            artworkUri = artworkUri,
                            source = TrackSource.LOCAL
                        )
                    )
                }
            }
        }
        tracks
    }
}
