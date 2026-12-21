package com.vibemusic.app.data.prefs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
fun rememberScreenLayoutConfig(): ScreenLayoutConfig {
    val context = LocalContext.current
    val store = remember(context) { ScreenLayoutPreferences(context) }
    val config by store.config.collectAsState()
    return config
}
