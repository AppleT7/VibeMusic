package com.vibemusic.app.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists the app-wide layout and publishes changes to every screen currently in composition.
 * The layout model itself remains Android-free and can be exercised by JVM unit tests.
 */
class ScreenLayoutPreferences(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    val config: StateFlow<ScreenLayoutConfig>
        get() = sharedConfig.asStateFlow()

    init {
        // Re-read on construction so a newly-created store reflects the saved value.
        sharedConfig.value = load()
    }

    fun load(): ScreenLayoutConfig =
        ScreenLayoutConfig.deserialize(preferences.getString(KEY_CONFIG, null))

    fun save(config: ScreenLayoutConfig) {
        val normalized = config.normalized()
        preferences.edit().putString(KEY_CONFIG, normalized.serialize()).apply()
        sharedConfig.value = normalized
    }

    fun reset() = save(ScreenLayoutConfig())

    companion object {
        private const val PREFERENCES_NAME = "screen_layout_config"
        private const val KEY_CONFIG = "config_v1"
        private val sharedConfig = MutableStateFlow(ScreenLayoutConfig())
    }
}
