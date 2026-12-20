package com.vibemusic.desktop.core

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.security.MessageDigest

object LibraryScanner {
    private val extensions = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "webm", "wma", "aiff", "aif")

    fun scan(folders: List<String>): List<LocalTrack> {
        val out = mutableListOf<LocalTrack>()
        val cacheDir = File(System.getProperty("user.home"), ".vibemusic/artwork").apply { mkdirs() }
        folders.map { File(it) }.filter { it.exists() }.forEach { root ->
            root.walkTopDown()
                .onEnter { dir -> !dir.name.startsWith(".") }
                .filter { it.isFile && it.extension.lowercase() in extensions }
                .take(5000)
                .forEach { file ->
                    out += readTrack(file, cacheDir)
                }
        }
        return out.distinctBy { it.path }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist + " " + it.title })
    }

    private fun readTrack(file: File, cacheDir: File): LocalTrack {
        val fallback = file.nameWithoutExtension
        val dash = fallback.indexOf(" - ")
        val fallbackArtist = if (dash > 0) fallback.substring(0, dash).trim() else "Неизвестный исполнитель"
        val fallbackTitle = if (dash > 0) fallback.substring(dash + 3).trim() else fallback.trim()
        var title = fallbackTitle
        var artist = fallbackArtist
        var album = ""
        var durationMs = 0L
        var artworkPath: String? = null
        runCatching {
            val af = AudioFileIO.read(file)
            val tag = af.tag
            if (tag != null) {
                tag.getFirst(FieldKey.TITLE).takeIf { it.isNotBlank() }?.let { title = it.trim() }
                tag.getFirst(FieldKey.ARTIST).takeIf { it.isNotBlank() }?.let { artist = it.trim() }
                tag.getFirst(FieldKey.ALBUM).takeIf { it.isNotBlank() }?.let { album = it.trim() }
                val art = runCatching { tag.firstArtwork }.getOrNull()
                if (art != null && art.binaryData != null && art.binaryData.isNotEmpty()) {
                    val ext = when (art.mimeType?.lowercase()) {
                        "image/png" -> "png"
                        else -> "jpg"
                    }
                    val hash = md5(art.binaryData)
                    val artFile = File(cacheDir, "$hash.$ext")
                    if (!artFile.exists()) runCatching { artFile.writeBytes(art.binaryData) }
                    if (artFile.exists()) artworkPath = artFile.absolutePath
                }
            }
            durationMs = (af.audioHeader?.trackLength ?: 0) * 1000L
        }
        return LocalTrack(
            id = "local:" + md5(file.absolutePath.toByteArray()),
            path = file.absolutePath,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkPath = artworkPath
        )
    }

    private fun md5(bytes: ByteArray): String {
        val d = MessageDigest.getInstance("MD5").digest(bytes)
        return d.joinToString("") { "%02x".format(it) }
    }
}
