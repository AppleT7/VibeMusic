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
    Window(
        onCloseRequest = {
            exitApplication()
        },
        title = "VibeMusic Desktop — плеер, чарты, облако и HUD-темы",
        state = windowState
    ) {
        val controller = remember { AppController() }
        DisposableEffect(Unit) {
            onDispose { controller.audio.release() }
        }
        val pal = controller.palette
        VibeDesktopTheme(pal) {
            DesktopRoot(controller)
        }
    }
}
