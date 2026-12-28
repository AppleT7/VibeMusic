package com.vibemusic.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.vibemusic.desktop.core.DesktopShortcutRouter
import com.vibemusic.desktop.ui.AppController
import java.awt.KeyboardFocusManager
import javax.swing.text.JTextComponent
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
    val controller = remember { AppController() }
    Window(
        onCloseRequest = {
            exitApplication()
        },
        title = windowTitle,
        state = windowState,
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) return@Window false
            val awtFocus = runCatching {
                KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
            }.getOrNull()
            val textInputFocused = awtFocus is JTextComponent
            val actionKey = when (event.key) {
                Key.P -> "P"
                Key.DirectionRight -> "RIGHT"
                Key.DirectionLeft -> "LEFT"
                Key.DirectionUp -> "UP"
                Key.DirectionDown -> "DOWN"
                Key.M -> "M"
                Key.L -> "L"
                Key.F -> "F"
                else -> ""
            }
            when {
                event.key == Key.Escape -> when {
                    controller.showHudEditor -> { controller.showHudEditor = false; true }
                    controller.showAmbientDialog -> { controller.showAmbientDialog = false; true }
                    controller.currentScreen == "player" || controller.currentScreen == "artist" -> { controller.navigate("home"); true }
                    else -> false
                }
                DesktopShortcutRouter.shouldHandleCtrlShortcut(actionKey, event.isCtrlPressed, textInputFocused) -> when (actionKey) {
                    "P" -> { controller.togglePlay(); true }
                    "RIGHT" -> { controller.next(); true }
                    "LEFT" -> { controller.previous(); true }
                    "UP" -> { controller.setVolume(controller.audio.state.value.volume + 5); true }
                    "DOWN" -> { controller.setVolume(controller.audio.state.value.volume - 5); true }
                    "M" -> { controller.toggleMute(); true }
                    "L" -> {
                        if (controller.showLyrics) controller.showLyrics = false else controller.loadLyrics()
                        true
                    }
                    "F" -> { controller.navigate("search"); true }
                    else -> false
                }
                else -> false
            }
        }
    ) {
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
