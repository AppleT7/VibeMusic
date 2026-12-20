package com.vibemusic.desktop.audio

import com.vibemusic.desktop.core.DesktopAppPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Installs the official VideoLAN portable archive into the current user's VibeMusic
 * tools directory. It does not run an MSI/EXE installer or require administrator access.
 */
object BundledVlcInstaller {
    private const val VERSION = "3.0.24"
    private val ARCHIVE_URLS = listOf(
        "https://get.dc3.videolan.org/vlc/last/win64/vlc-3.0.24-win64.zip",
        "https://mirror.csclub.uwaterloo.ca/vlc/vlc/3.0.24/win64/vlc-3.0.24-win64.zip",
        "https://mirrors.ocf.berkeley.edu/videolan-ftp/vlc/3.0.24/win64/vlc-3.0.24-win64.zip",
        "https://mirrors.middlendian.com/videolan/vlc/3.0.24/win64/vlc-3.0.24-win64.zip",
        "https://plug-mirror.rcac.purdue.edu/vlc/vlc/3.0.24/win64/vlc-3.0.24-win64.zip"
    )
    private const val ARCHIVE_SHA256 =
        "fcf30850371ad10c9373cc4f0f4501e7dee49e3e9ae9f20c72fb2661a1ca6323"
    private val lock = Any()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun installedDirectory(): File {
        return File(DesktopAppPaths.toolsDir, "vlc/win64")
    }

    suspend fun ensureInstalled(): File = withContext(Dispatchers.IO) {
        installedDirectory().takeIf(::isValidInstallation) ?: synchronized(lock) {
            installedDirectory().takeIf(::isValidInstallation) ?: install()
        }
    }

    private fun isValidInstallation(directory: File): Boolean =
        File(directory, "libvlc.dll").isFile &&
            File(directory, "libvlccore.dll").isFile &&
            File(directory, "plugins").isDirectory

    private fun install(): File {
        val root = File(DesktopAppPaths.toolsDir, "vlc")
        root.mkdirs()
        val archive = File(root, "vlc-$VERSION-win64.zip.part")
        val staging = File(root, "win64.installing")
        val destination = installedDirectory()
        archive.delete()
        staging.deleteRecursively()
        staging.mkdirs()

        try {
            val downloadErrors = mutableListOf<String>()
            var verified = false
            for (url in ARCHIVE_URLS) {
                archive.delete()
                try {
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "VibeMusic Desktop")
                        .build()
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    http.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP \${response.code}")
                        val body = response.body ?: error("Пустой ответ VideoLAN")
                        require(body.contentLength() <= 110L * 1024L * 1024L || body.contentLength() < 0L) {
                            "Архив VLC превышает допустимый размер"
                        }
                        BufferedInputStream(body.byteStream()).use { input ->
                            FileOutputStream(archive).use { output ->
                                val buffer = ByteArray(128 * 1024)
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    downloaded += count
                                    require(downloaded <= 110L * 1024L * 1024L) { "Архив VLC слишком большой" }
                                    digest.update(buffer, 0, count)
                                    output.write(buffer, 0, count)
                                }
                            }
                        }
                    }
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    require(actualHash.equals(ARCHIVE_SHA256, ignoreCase = true)) {
                        "Контрольная сумма архива VLC не совпала"
                    }
                    verified = true
                    break
                } catch (error: Exception) {
                    archive.delete()
                    downloadErrors += "\${url.substringAfter("://").substringBefore("/")}: \${error.message ?: error.javaClass.simpleName}"
                }
            }
            check(verified && archive.isFile) {
                "Не удалось получить проверенный архив VLC ни с одного зеркала. \${downloadErrors.joinToString("; ")}"
            }

            var extractedBytes = 0L
            ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val normalized = entry.name.replace(92.toChar(), '/')
                    val parts = normalized.split('/').filter { it.isNotBlank() && it != "." }
                    val rootIndex = parts.indexOfFirst { it.startsWith("vlc-$VERSION") }
                    if (rootIndex >= 0 && rootIndex < parts.lastIndex) {
                        val relative = parts.drop(rootIndex + 1).joinToString("/")
                        val safe = relative.split('/').all { it != ".." }
                        val basename = parts.last()
                        val isRequired = basename.lowercase().endsWith(".dll") ||
                            relative.startsWith("plugins/") ||
                            relative.startsWith("share/") ||
                            relative.startsWith("lua/")
                        if (safe && isRequired) {
                            val outputFile = File(staging, relative)
                            if (entry.isDirectory) {
                                outputFile.mkdirs()
                            } else {
                                outputFile.parentFile?.mkdirs()
                                FileOutputStream(outputFile).use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        val count = zip.read(buffer)
                                        if (count < 0) break
                                        extractedBytes += count
                                        require(extractedBytes <= 600L * 1024L * 1024L) {
                                            "Распакованный VLC превышает допустимый размер"
                                        }
                                        output.write(buffer, 0, count)
                                    }
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            check(isValidInstallation(staging)) {
                "В официальном архиве VLC не найдены libvlc.dll, libvlccore.dll или plugins"
            }
            destination.deleteRecursively()
            destination.parentFile?.mkdirs()
            check(staging.renameTo(destination)) { "Не удалось установить переносимый VLC" }
            check(isValidInstallation(destination)) { "Переносимый VLC не прошёл проверку" }
            return destination
        } catch (error: Throwable) {
            staging.deleteRecursively()
            throw error
        } finally {
            archive.delete()
        }
    }
}
