package com.wind.ggbond.classtime.ui.theme

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.JsonParser
import java.io.File

internal class WallpaperPreferencesMigration(private val context: Context) : DataMigration<Preferences> {
    private val version = intPreferencesKey("wallpaper_schema_version")
    private val images = stringPreferencesKey("backgrounds_json")
    private val activeId = stringPreferencesKey("active_background_id")
    private val legacyIndex = intPreferencesKey("active_background_index")
    private val enabled = booleanPreferencesKey("use_dynamic_theme")
    private val obsoleteFiles = mutableListOf<File>()
    override suspend fun shouldMigrate(currentData: Preferences): Boolean = (currentData[version] ?: 0) < 1

    override suspend fun migrate(currentData: Preferences): Preferences {
        val library = WallpaperLibrary.read(currentData[images], currentData[activeId], currentData[legacyIndex] ?: 0,
            currentData[enabled] ?: false, legacyBlur = currentData[intPreferencesKey("blur_radius")] ?: 0)
        return currentData.toMutablePreferences().apply {
            this[images] = BackgroundScheme.toJsonArray(library.images)
            library.selectedId?.let { this[activeId] = it }
            this[enabled] = library.enabled
            remove(legacyIndex)
            listOf("seed_color", "blur_radius", "dim_amount", "course_color_saturation").forEach { remove(intPreferencesKey(it)) }
            listOf("glass_effect_enabled", "desktop_mode_enabled", "monet_course_colors_enabled").forEach { remove(booleanPreferencesKey(it)) }
            listOf("background_type", "custom_background_uri").forEach { remove(stringPreferencesKey(it)) }
            this[version] = 1
        }.also {
            val records = runCatching { JsonParser.parseString(currentData[images] ?: "[]").asJsonArray }.getOrNull()
            val retained = library.images.map { it.uri }.toSet()
            val directory = File(context.filesDir, "backgrounds").canonicalFile
            records?.forEach { record ->
                runCatching {
                    val obj = if (record.isJsonPrimitive) JsonParser.parseString(record.asString).asJsonObject else record.asJsonObject
                    val uri = obj.get("uri")?.asString ?: return@runCatching
                    if (uri !in retained) {
                        val parsed = Uri.parse(uri)
                        if (parsed.scheme == "file") parsed.path?.let(::File)?.let { file ->
                            if (file.canonicalFile.parentFile == directory) obsoleteFiles += file
                        }
                    }
                }
            }
        }
    }
    override suspend fun cleanUp() {
        obsoleteFiles.forEach { it.delete() }
        obsoleteFiles.clear()
    }
}
