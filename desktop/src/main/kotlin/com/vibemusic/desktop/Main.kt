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

fun main() = application {
    val windowState = rememberWindowState(width = 1340.dp, height = 880.dp)
    val isStaging = System.getProperty("vibemusic.staging") == "true"
    val windowTitle = if (isStaging) {
        "VibeMusic Desktop STAGING"
    } else {
        "VibeMusic Desktop — плеер, чарты и HUD-темы"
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
