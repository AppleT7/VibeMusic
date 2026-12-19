package com.vibemusic.desktop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * User-owned media collection stored independently from settings and login state.
 * Local file paths are retained only on this device and are never uploaded.
 */
@Serializable
data class DesktopTrackRecord(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkSource: String? = null,
    val localPath: String? = null,
    val webpageUrl: String? = null,
    val source: String = "",
    val provider: String? = null,
    val providerTrackId: String? = null
) {
    val canReplay: Boolean
        get() = (!localPath.isNullOrBlank() && File(localPath).isFile) || !webpageUrl.isNullOrBlank()
}

@Serializable
data class DesktopPlaylist(
    val id: String,
    val name: String,
    val tracks: List<DesktopTrackRecord> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class DesktopLibraryData(
    val favorites: List<DesktopTrackRecord> = emptyList(),
    val playlists: List<DesktopPlaylist> = emptyList(),
    val history: List<DesktopTrackRecord> = emptyList()
)

class DesktopLibraryStore(
    private val file: File = File(System.getProperty("user.home"), ".vibemusic/library.json")
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun load(): DesktopLibraryData {
        if (!file.isFile) return DesktopLibraryData()
        return runCatching {
            json.decodeFromString<DesktopLibraryData>(file.readText(Charsets.UTF_8))
        }.getOrElse { DesktopLibraryData() }
    }

    @Synchronized
    fun save(data: DesktopLibraryData): DesktopLibraryData {
        val temp = File(file.parentFile ?: File("."), file.name + ".tmp")
        file.parentFile?.mkdirs()
        temp.writeText(json.encodeToString(DesktopLibraryData.serializer(), data), Charsets.UTF_8)
        runCatching {
            Files.move(
                temp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }.getOrElse {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        return data
    }
}
