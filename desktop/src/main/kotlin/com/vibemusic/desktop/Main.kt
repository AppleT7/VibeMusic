package com.vibemusic.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.vibemusic.desktop.ui.AppController
import com.vibemusic.desktop.ui.DesktopRoot
import com.vibemusic.desktop.ui.VibeDesktopTheme
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

fun main() {
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
            val dir = File(System.getProperty("user.home"), ".vibemusic")
            dir.mkdirs()
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            File(dir, "desktop-error.log").appendText(
                "[${Instant.now()}] thread=${thread.name}\n$sw\n"
            )
        }
    }
    application {
    val windowState = rememberWindowState(width = 1340.dp, height = 880.dp)
    val isStaging = System.getProperty("vibemusic.staging") == "true"
    val windowTitle = if (isStaging) {
        "VibeMusic Desktop STAGING"
    } else {
        "VibeMusic Desktop — музыка и плейлисты"
    }
    Window(
        onCloseRequest = {
            exitApplication()
        },
        title = windowTitle,
        state = windowState
    ) {
        val controller = remember { AppController() }
        DisposableEffect(Unit) {
            val shutdownHook = Thread { controller.purgeStreamCacheFiles() }
            runCatching { Runtime.getRuntime().addShutdownHook(shutdownHook) }
            onDispose {
                runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
                controller.stopGoogleOAuthServer()
                controller.cancelSleepTimer()
                controller.ambientMixer.release()
                controller.cleanupStreamCache()
                controller.audio.release()
            }
        }
        val pal = controller.palette
        VibeDesktopTheme(pal) {
            DesktopRoot(controller)
        }
    }
}
}
