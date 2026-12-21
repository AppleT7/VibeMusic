package com.vibemusic.app.data.prefs

import android.content.Context

class ScreenLayoutPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("screen_layout_config", Context.MODE_PRIVATE)

    fun load(): ScreenLayoutConfig = ScreenLayoutConfig.deserialize(preferences.getString(KEY_CONFIG, null))

    fun save(config: ScreenLayoutConfig) {
        preferences.edit().putString(KEY_CONFIG, config.normalized().serialize()).apply()
    }

    companion object { private const val KEY_CONFIG = "config_v1" }
}
