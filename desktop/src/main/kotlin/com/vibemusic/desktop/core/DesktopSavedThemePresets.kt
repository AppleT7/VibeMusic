package com.vibemusic.desktop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class DesktopSavedThemePreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val vm2Code: String,
    val homeLayoutConfig: String = "",
    val visualizerStudioJson: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

object DesktopSavedThemePresetStore {
    const val MAX_PRESETS = 24
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(DesktopSavedThemePreset.serializer())

    fun parse(raw: String): List<DesktopSavedThemePreset> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
            .filter { it.id.isNotBlank() && it.name.isNotBlank() && it.vm2Code.isNotBlank() }
            .take(MAX_PRESETS)
    }

    fun encode(presets: List<DesktopSavedThemePreset>): String =
        json.encodeToString(serializer, presets.take(MAX_PRESETS))

    fun save(
        presets: List<DesktopSavedThemePreset>,
        name: String,
        vm2Code: String,
        homeLayoutConfig: String = "",
        visualizerStudioJson: String = "",
        id: String = UUID.randomUUID().toString(),
        nowMs: Long = System.currentTimeMillis()
    ): List<DesktopSavedThemePreset> {
        val cleanName = name.trim().take(48).ifBlank { "Моё оформление" }
        val entry = DesktopSavedThemePreset(
            id = id.ifBlank { UUID.randomUUID().toString() },
            name = cleanName,
            vm2Code = vm2Code.trim(),
            homeLayoutConfig = homeLayoutConfig,
            visualizerStudioJson = visualizerStudioJson,
            createdAt = nowMs
        )
        val filtered = presets.filterNot { it.id == entry.id }
        return (listOf(entry) + filtered).take(MAX_PRESETS)
    }

    fun rename(
        presets: List<DesktopSavedThemePreset>,
        id: String,
        newName: String
    ): List<DesktopSavedThemePreset> {
        val clean = newName.trim().take(48)
        if (clean.isBlank()) return presets
        return presets.map { if (it.id == id) it.copy(name = clean) else it }
    }

    fun duplicate(
        presets: List<DesktopSavedThemePreset>,
        id: String,
        newId: String = UUID.randomUUID().toString(),
        nowMs: Long = System.currentTimeMillis()
    ): List<DesktopSavedThemePreset> {
        val source = presets.firstOrNull { it.id == id } ?: return presets
        val suffix = " (копия)"
        val baseMax = (48 - suffix.length).coerceAtLeast(1)
        val copyName = source.name.trim().take(baseMax) + suffix
        val copy = source.copy(id = newId, name = copyName, createdAt = nowMs)
        return (listOf(copy) + presets).take(MAX_PRESETS)
    }

    fun delete(
        presets: List<DesktopSavedThemePreset>,
        id: String
    ): List<DesktopSavedThemePreset> = presets.filterNot { it.id == id }
}
