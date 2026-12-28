import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "com.vibemusic"
version = "1.3.9"
val appVersion = "1.3.9"
val stagingDistribution = providers.gradleProperty("vibemusicStaging").orNull == "true"
val appDistributionName = if (stagingDistribution) "VibeMusic-Staging" else "VibeMusic"
val desktopPackageName = if (stagingDistribution) "vibemusic-staging" else "vibemusic"

kotlin {
    jvmToolchain(21)
}

val rootLocal = Properties().apply {
    val f = rootProject.file("../local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val bundledSupabaseUrl = (rootLocal.getProperty("supabase.url") ?: "").trim()
val bundledSupabaseKey = (rootLocal.getProperty("supabase.anonKey") ?: "").trim()

val generatedConfigDir = layout.buildDirectory.dir("generated/vibeconfig")
val generateDesktopConfig by tasks.registering {
    val out = generatedConfigDir.map { it.file("vibemusic-desktop.properties") }
    outputs.file(out)
    val url = bundledSupabaseUrl
    val key = bundledSupabaseKey
    val version = appVersion
    doLast {
        val file = out.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            buildString {
                appendLine("# Generated at build time. Never committed.")
                appendLine("supabase.url=$url")
                appendLine("supabase.anonKey=$key")
                appendLine("app.version=$version")
            }
        )
    }
}

sourceSets {
    main {
        resources.srcDir(generatedConfigDir)
    }
}

tasks.named("processResources") {
    dependsOn(generateDesktopConfig)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Full-format playback + 10-band equalizer on Windows/Linux through libVLC.
    implementation("uk.co.caprica:vlcj:4.8.3")
    // Tag & duration reader for the local library.
    implementation("net.jthink:jaudiotagger:3.0.1")
    // Pure-Java MP3 fallback if VLC is not installed.
    implementation("com.googlecode.soundlibs:jlayer:1.0.1.4")
    // Streamed archive extraction for checksum-verified per-user FFmpeg tool setup.
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.13")
}

compose.desktop {
    application {
        mainClass = "com.vibemusic.desktop.MainKt"

        jvmArgs += listOf(
            "-Dfile.encoding=UTF-8",
            "-Dapple.awt.application.name=${if (stagingDistribution) "VibeMusic STAGING" else "VibeMusic"}"
        )
        if (stagingDistribution) {
            jvmArgs += "-Dvibemusic.staging=true"
        }

        nativeDistributions {
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.AppImage
            )
            packageName = appDistributionName
            packageVersion = appVersion
            description = "VibeMusic — free music player with cloud accounts, charts, yt-dlp and HUD themes"
            copyright = "© 2026 VibeMusic"
            vendor = "VibeMusic"
            modules("java.sql", "java.naming", "jdk.unsupported", "java.management", "java.instrument", "jdk.httpserver")

            windows {
                iconFile.set(project.file("src/main/resources/vibemusic.ico"))
                menuGroup = "VibeMusic"
                upgradeUuid = "9f1c4f2e-6a87-4c1f-b4f1-6c1d6f7a2b10"
                dirChooser = true
                perUserInstall = true
                shortcut = true
            }

            linux {
                iconFile.set(project.file("src/main/resources/vibemusic.png"))
                packageName = desktopPackageName
                debMaintainer = "support@vibemusic.local"
                menuGroup = "AudioVideo"
                appCategory = "AudioVideo"
                shortcut = true
            }
        }
    }
}

// Wraps the Compose/jpackage app-image into a real distributable .AppImage file.
// Compose's `packageAppImage` target produces an app-image directory; AppImageTool
// turns it into the single-file executable expected in GitHub Releases.
tasks.register("packageAppImageFile") {
    group = "compose desktop"
    description = "Builds a single-file .AppImage from the Compose desktop app-image"
    dependsOn("packageAppImage")
    doLast {
        val mainDir = layout.buildDirectory.dir("compose/binaries/main").get().asFile
        val sourceAppDir = listOf(
            File(mainDir, "app/$appDistributionName"),
            File(mainDir, "app/VibeMusic"),
            File(mainDir, "app/$desktopPackageName")
        ).firstOrNull { it.isDirectory }
            ?: error("App image not found in $mainDir/app (run packageAppImage first)")

        val outDir = File(mainDir, "appimage")
        outDir.mkdirs()
        val appDir = File(outDir, "$appDistributionName.AppDir")
        appDir.deleteRecursively()
        val sourcePath = sourceAppDir.toPath()
        Files.walk(sourcePath).use { paths ->
            paths.forEach { src ->
                val dst = appDir.toPath().resolve(sourcePath.relativize(src))
                if (Files.isDirectory(src)) {
                    Files.createDirectories(dst)
                } else {
                    Files.createDirectories(dst.parent)
                    Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
                }
            }
        }
        val launcher = listOf(
            File(appDir, "bin/$appDistributionName"),
            File(appDir, "bin/$desktopPackageName"),
            File(appDir, "bin/VibeMusic")
        ).firstOrNull { it.isFile } ?: error("Launcher missing in app image: $appDir/bin")

        launcher.setExecutable(true, false)

        val appRun = File(appDir, "AppRun")
        appRun.writeText(
            "#!/bin/sh\n" +
                "HERE=\"\$(dirname \"\$(readlink -f \"\$0\")\")\"\n" +
                "exec \"\$HERE/bin/${launcher.name}\" \"\$@\"\n"
        )
        appRun.setExecutable(true)

        File(appDir, "vibemusic.desktop").writeText(
            """
            [Desktop Entry]
            Type=Application
            Name=$appDistributionName
            Comment=$appDistributionName — free music player with cloud accounts, charts, yt-dlp and HUD themes
            Exec=${launcher.name} %U
            Icon=vibemusic
            Terminal=false
            Categories=AudioVideo;Audio;Player;
            StartupWMClass=$appDistributionName
            """.trimIndent() + "\n"
        )

        val iconSource = project.file("src/main/resources/vibemusic.png")
        iconSource.copyTo(File(appDir, "vibemusic.png"), overwrite = true)
        val hicolor = File(appDir, "usr/share/icons/hicolor/256x256/apps")
        hicolor.mkdirs()
        iconSource.copyTo(File(hicolor, "vibemusic.png"), overwrite = true)

        val tool = File(layout.buildDirectory.dir("tools").get().asFile, "appimagetool-x86_64.AppImage")
        if (!tool.isFile) {
            tool.parentFile.mkdirs()
            val url = URI(
                "https://github.com/AppImage/AppImageKit/releases/download/continuous/appimagetool-x86_64.AppImage"
            ).toURL()
            url.openStream().use { input ->
                tool.outputStream().use { output -> input.copyTo(output) }
            }
        }
        tool.setExecutable(true)

        val outputFile = File(outDir, "$appDistributionName-${appVersion}-x86_64.AppImage")
        if (outputFile.exists()) outputFile.delete()
        val process = ProcessBuilder(
            tool.absolutePath, "--no-appstream", appDir.absolutePath, outputFile.absolutePath
        )
            .directory(projectDir)
            .inheritIO()
            .also {
                it.environment()["ARCH"] = "x86_64"
                it.environment()["APPIMAGE_EXTRACT_AND_RUN"] = "1"
            }
            .start()
        val code = process.waitFor()
        check(code == 0) { "appimagetool exited with code $code" }
        if (!outputFile.isFile) error("AppImage was not created at $outputFile")
        logger.lifecycle("AppImage: ${outputFile.absolutePath}")
    }
}

// Local end-to-end smoke checks for the desktop core (scanner, VLC, charts, yt-dlp, VM2).
tasks.register<JavaExec>("smokeTest") {
    group = "verification"
    description = "Runs headless desktop core smoke checks"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.SmokeTestKt")
    workingDir = projectDir
}


// Deterministic local collection persistence test. It does not require VLC, network or user media.
tasks.register<JavaExec>("collectionTest") {
    group = "verification"
    description = "Tests Desktop favourites, playlists and history JSON persistence"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.DesktopLibraryStoreTestKt")
}

// Deterministic offline tests for unified search providers and lyrics helpers.
tasks.register<JavaExec>("searchLyricsTest") {
    group = "verification"
    description = "Tests Desktop search provider unification and lyrics normalization, scoring and parsing"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.net.DesktopSearchLyricsTestKt")
}

// Offline tests for Desktop visualizer modes, colors, normalization and preset persistence.
tasks.register<JavaExec>("visualizerStudioTest") {
    group = "verification"
    description = "Tests Desktop visualizer configuration and named preset persistence"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.StudioVisualizerConfigTestKt")
}

// Deterministic offline tests for Desktop stream-cache cleanup and audio routing policy.
tasks.register<JavaExec>("audioCleanupTest") {
    group = "verification"
    description = "Tests Desktop stream-cache cleanup and MP3/container transcode routing decisions"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.audio.DesktopAudioCleanupRoutingTestKt")
}

tasks.named("collectionTest") {
    dependsOn(tasks.named("searchLyricsTest"))
    dependsOn(tasks.named("audioCleanupTest"))
    dependsOn(tasks.named("visualizerStudioTest"))
}


tasks.register<JavaExec>("homeLayoutTest") {
    group = "verification"
    description = "Проверяет раскладки главной страницы Desktop"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.DesktopHomeLayoutConfigTestKt")
}

tasks.register<JavaExec>("waveFilterTest") {
    group = "verification"
    description = "Проверяет фильтры и историю Моей волны на Desktop"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.DesktopWaveFilterPolicyTestKt")
}

tasks.register<JavaExec>("searchLibraryStyleTest") {
    group = "verification"
    description = "Проверяет оформление Поиска и Медиатеки Desktop"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.DesktopSearchLibraryStyleTestKt")
}

tasks.register<JavaExec>("statsAndMixTest") {
    group = "verification"
    description = "Проверяет статистику Wrapped, дедупликацию артистов и генератор миксов дня"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.DesktopStatsAndMixTestKt")
}

tasks.register<JavaExec>("desktopParityToolsTest") {
    group = "verification"
    description = "Проверяет сохранённые оформления, M3U8, поиск дубликатов и генератор фоновых звуков"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.DesktopParityToolsTestKt")
}

tasks.register<JavaExec>("streamAndHudTest") {
    group = "verification"
    description = "Проверяет HLS/DRM резолвер, метаданные SoundCloud, HUD-конфиг, семена волны и инспектор треков"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.net.DesktopStreamAndHudTestKt")
}

tasks.register<JavaExec>("syncMatcherTest") {
    group = "verification"
    description = "Проверяет строгий подбор совпадений каталога при синхронизации PC ↔ Cloud ↔ Phone"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.net.DesktopSyncIdentityBackfillTestKt")
}

tasks.register<JavaExec>("resilienceAndToolsTest") {
    group = "verification"
    description = "Проверяет M3U8 BOM/пути, дубликаты, пресеты, миксы, таймер сна, шорткаты, карточки цитат и ArtworkCache"
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.vibemusic.desktop.core.DesktopResilienceAndToolsTestKt")
}

tasks.named("collectionTest") {
    dependsOn(tasks.named("homeLayoutTest"))
    dependsOn(tasks.named("waveFilterTest"))
    dependsOn(tasks.named("searchLibraryStyleTest"))
    dependsOn(tasks.named("statsAndMixTest"))
    dependsOn(tasks.named("desktopParityToolsTest"))
    dependsOn(tasks.named("streamAndHudTest"))
    dependsOn(tasks.named("syncMatcherTest"))
    dependsOn(tasks.named("resilienceAndToolsTest"))
}
