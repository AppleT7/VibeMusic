package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.DesktopAppPaths
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Downloads official, checksum-verified command-line tools into the per-user VibeMusic
 * directory. No administrator rights, PATH edits, installers or registry writes.
 */
object RuntimeToolInstaller {
    private val lock = Any()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val binDir: File
        get() = File(DesktopAppPaths.toolsDir, "bin").apply { mkdirs() }

    fun findYtDlp(): File? {
        val windows = isWindows()
        val name = if (windows) "yt-dlp.exe" else "yt-dlp"
        val installed = File(binDir, name)
        if (installed.isFile) return installed
        val env = System.getenv("VIBEMUSIC_YTDLP")?.takeIf { it.isNotBlank() }?.let(::File)
        if (env?.isFile == true) return env
        return System.getenv("PATH").orEmpty().split(File.pathSeparatorChar)
            .asSequence().map { File(it, name) }.firstOrNull { it.isFile }
    }

    fun findFfmpeg(): File? {
        val name = if (isWindows()) "ffmpeg.exe" else "ffmpeg"
        val installed = File(binDir, name)
        if (installed.isFile) return installed
        val env = System.getenv("VIBEMUSIC_FFMPEG")?.takeIf { it.isNotBlank() }?.let(::File)
        if (env?.isFile == true) return env
        return System.getenv("PATH").orEmpty().split(File.pathSeparatorChar)
            .asSequence().map { File(it, name) }.firstOrNull { it.isFile }
    }

    suspend fun ensureYtDlp(): File = withContext(Dispatchers.IO) {
        findYtDlp() ?: synchronized(lock) {
            findYtDlp() ?: installYtDlp()
        }
    }

    suspend fun ensureFfmpeg(): File = withContext(Dispatchers.IO) {
        findFfmpeg() ?: synchronized(lock) {
            findFfmpeg() ?: installFfmpeg()
        }
    }

    private fun installYtDlp(): File {
        val os = System.getProperty("os.name").lowercase(Locale.ROOT)
        val arch = System.getProperty("os.arch").lowercase(Locale.ROOT)
        val asset = when {
            os.contains("win") && (arch.contains("aarch64") || arch.contains("arm64")) -> "yt-dlp_arm64.exe"
            os.contains("win") && arch.contains("86") && !arch.contains("64") -> "yt-dlp_x86.exe"
            os.contains("win") -> "yt-dlp.exe"
            os.contains("mac") || os.contains("darwin") -> "yt-dlp_macos"
            arch.contains("aarch64") || arch.contains("arm64") -> "yt-dlp_linux_aarch64"
            os.contains("linux") -> "yt-dlp_linux"
            else -> error("Автоматическая установка yt-dlp пока не поддерживает эту систему: $os / $arch")
        }
        val (downloadUrl, checksum) = githubReleaseAsset("yt-dlp/yt-dlp", "latest", asset)
        val destination = File(binDir, if (os.contains("win")) "yt-dlp.exe" else "yt-dlp")
        downloadVerified(downloadUrl, destination, checksum, 70L * 1024L * 1024L)
        if (!os.contains("win")) destination.setExecutable(true, false)
        verifyExecutable(destination, "--version")
        return destination
    }

    private fun installFfmpeg(): File {
        val os = System.getProperty("os.name").lowercase(Locale.ROOT)
        val arch = System.getProperty("os.arch").lowercase(Locale.ROOT)
        val windows = os.contains("win")
        val archiveName = when {
            windows && (arch.contains("aarch64") || arch.contains("arm64")) ->
                "ffmpeg-master-latest-winarm64-lgpl-shared.zip"
            windows -> "ffmpeg-master-latest-win64-lgpl-shared.zip"
            os.contains("linux") && (arch.contains("aarch64") || arch.contains("arm64")) ->
                "ffmpeg-master-latest-linuxarm64-lgpl.tar.xz"
            os.contains("linux") -> "ffmpeg-master-latest-linux64-lgpl.tar.xz"
            else -> error("Автоматическая установка FFmpeg пока не поддерживает эту систему: $os / $arch")
        }
        val (downloadUrl, checksum) = githubReleaseAsset("FFmpeg-Builds/FFmpeg-Builds", "tags/latest", archiveName)
        val archive = File(DesktopAppPaths.toolsDir, archiveName)
        val max = if (windows) 140L * 1024L * 1024L else 110L * 1024L * 1024L
        downloadVerified(downloadUrl, archive, checksum, max)

        val destination = File(binDir, if (windows) "ffmpeg.exe" else "ffmpeg")
        if (windows) extractWindowsFfmpeg(archive) else extractUnixFfmpeg(archive, destination)
        archive.delete()
        if (!windows) destination.setExecutable(true, false)
        verifyExecutable(destination, "-version")
        return destination
    }

    private fun extractWindowsFfmpeg(archive: File) {
        val temporary = File(binDir, "ffmpeg-installing").apply {
            deleteRecursively()
            mkdirs()
        }
        var found = false
        var expanded = 0L
        ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val normalized = entry.name.replace(92.toChar(), '/')
                val segments = normalized.split('/').filter { it.isNotBlank() && it != "." }
                val binIndex = segments.indexOf("bin")
                val filename = segments.lastOrNull().orEmpty()
                val isBinary = binIndex >= 0 && binIndex == segments.size - 2 &&
                    (filename.equals("ffmpeg.exe", true) || filename.lowercase(Locale.ROOT).endsWith(".dll"))
                if (!entry.isDirectory && isBinary) {
                    val out = File(temporary, filename)
                    FileOutputStream(out).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            expanded += count
                            require(expanded <= 300L * 1024L * 1024L) { "Архив FFmpeg слишком большой" }
                            output.write(buffer, 0, count)
                        }
                    }
                    if (filename.equals("ffmpeg.exe", true)) found = true
                }
                zip.closeEntry()
            }
        }
        check(found) { "В архиве FFmpeg не найден ffmpeg.exe" }
        temporary.listFiles()?.forEach { file ->
            val destination = File(binDir, file.name)
            if (destination.exists()) destination.delete()
            check(file.renameTo(destination)) { "Не удалось установить ${file.name}" }
        }
        temporary.delete()
    }

    private fun extractUnixFfmpeg(archive: File, destination: File) {
        var found = false
        TarArchiveInputStream(XZCompressorInputStream(BufferedInputStream(FileInputStream(archive)))).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val normalized = entry.name.replace(92.toChar(), '/')
                if (!entry.isDirectory && normalized.endsWith("/bin/ffmpeg")) {
                    FileOutputStream(destination).use { output -> tar.copyTo(output) }
                    found = true
                    break
                }
            }
        }
        check(found && destination.isFile && destination.length() > 1024L) {
            "В архиве FFmpeg не найден исполняемый файл"
        }
    }

    private fun githubReleaseAsset(repository: String, release: String, name: String): Pair<String, String> {
        val endpoint = "https://api.github.com/repos/$repository/releases/$release"
        val body = downloadText(endpoint, 2 * 1024 * 1024)
        val root = Json.parseToJsonElement(body).jsonObject
        val assets = root["assets"]?.jsonArray ?: error("GitHub release не содержит списка файлов: $repository")
        val asset = assets.firstOrNull { entry ->
            entry.jsonObject["name"]?.jsonPrimitive?.contentOrNull == name
        }?.jsonObject ?: error("В официальном релизе $repository не найден файл $name")
        val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("https://github.com/") }
            ?: error("GitHub не вернул безопасную ссылку для $name")
        val digest = asset["digest"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val match = Regex("^sha256:([0-9a-fA-F]{64})$").matchEntire(digest)
            ?: error("GitHub не предоставил SHA-256 для $name")
        return url to match.groupValues[1]
    }

    private fun checksumFor(manifest: String, asset: String): String {
        val line = manifest.lineSequence().firstOrNull { row ->
            val parts = row.trim().split(Regex("""\s+"""), limit = 2)
            parts.size == 2 && parts[1].trimStart('*').substringAfterLast('/') == asset
        } ?: error("В официальном манифесте не найдена контрольная сумма $asset")
        return line.trim().split(Regex("""\s+"""), limit = 2).first()
    }

    private fun downloadText(url: String, maxBytes: Int): String {
        val request = Request.Builder().url(url).header("User-Agent", "VibeMusic Desktop").build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Не удалось получить список файлов: HTTP ${response.code}")
            val body = response.body ?: error("Пустой ответ сервера")
            require(body.contentLength() <= maxBytes || body.contentLength() < 0L) { "Список файлов слишком большой" }
            body.string().also { require(it.toByteArray().size <= maxBytes) { "Список файлов слишком большой" } }
        }
    }

    private fun downloadVerified(url: String, destination: File, expectedSha256: String, maxBytes: Long) {
        destination.parentFile?.mkdirs()
        val temporary = File(destination.parentFile, destination.name + ".part")
        temporary.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
        try {
            val request = Request.Builder().url(url).header("User-Agent", "VibeMusic Desktop").build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Загрузка инструмента завершилась с HTTP ${response.code}")
                val body = response.body ?: error("Сервер не вернул файл")
                if (body.contentLength() > maxBytes) error("Загружаемый файл превышает допустимый размер")
                BufferedInputStream(body.byteStream()).use { input ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            count += read
                            if (count > maxBytes) error("Загружаемый файл превышает допустимый размер")
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            require(actual.equals(expectedSha256, ignoreCase = true)) {
                "Контрольная сумма загруженного инструмента не совпала. Файл удалён."
            }
            if (destination.exists()) destination.delete()
            check(temporary.renameTo(destination)) { "Не удалось сохранить загруженный инструмент" }
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        }
    }

    private fun verifyExecutable(file: File, argument: String) {
        val process = ProcessBuilder(file.absolutePath, argument).redirectErrorStream(true).start()
        if (!process.waitFor(25, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("Не удалось проверить загруженный инструмент")
        }
        if (process.exitValue() != 0) error("Загруженный инструмент не запустился")
    }

    private fun isWindows(): Boolean = System.getProperty("os.name").lowercase(Locale.ROOT).contains("win")
}
