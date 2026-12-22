package com.wind.ggbond.classtime.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackgroundThemeManager @Inject constructor(@ApplicationContext context: Context) {
    companion object {
        const val DEFAULT_SEED_COLOR = BackgroundScheme.DEFAULT_SEED_COLOR
    }

    private val dataStore = DataStoreManager.getSettingsDataStore(context)
    private val activeId = stringPreferencesKey("active_background_id")
    private val defaultColors = stringPreferencesKey("default_theme_course_colors")
    private val colorMapType = object : TypeToken<Map<String, String>>() {}.type
    private val gson = Gson()

    private data class RawWallpaperPrefs(
        val json: String?,
        val selectedId: String?,
        val legacyIndex: Int,
        val enabled: Boolean,
        val defaultColorsJson: String?,
    )

    private fun extractRawPrefs(prefs: Preferences): RawWallpaperPrefs = RawWallpaperPrefs(
        json = prefs[Keys.BACKGROUNDS_JSON_KEY],
        selectedId = prefs[activeId],
        legacyIndex = prefs[Keys.ACTIVE_BACKGROUND_INDEX_KEY] ?: 0,
        enabled = prefs[Keys.USE_DYNAMIC_THEME_KEY] ?: false,
        defaultColorsJson = prefs[defaultColors],
    )

    private fun decodeLibrary(raw: RawWallpaperPrefs): WallpaperLibrary = WallpaperLibrary.read(
        json = raw.json,
        selectedId = raw.selectedId,
        legacyIndex = raw.legacyIndex,
        enabled = raw.enabled,
    ).copy(defaultCourseColors = raw.defaultColorsJson?.let {
        runCatching { gson.fromJson<Map<String, String>>(it, colorMapType) }.getOrNull()
    }.orEmpty())

    private fun readLibrary(prefs: Preferences): WallpaperLibrary = decodeLibrary(extractRawPrefs(prefs))

    private fun MutablePreferences.writeLibrary(library: WallpaperLibrary) {
        this[Keys.BACKGROUNDS_JSON_KEY] = BackgroundScheme.toJsonArray(library.images)
        this[Keys.USE_DYNAMIC_THEME_KEY] = library.enabled
        val id = library.selectedId
        if (id == null) remove(activeId) else this[activeId] = id
        remove(Keys.ACTIVE_BACKGROUND_INDEX_KEY)
    }

    private class WallpaperPreview(val id: String, val apply: (BackgroundScheme) -> BackgroundScheme)
    private val preview = MutableStateFlow<WallpaperPreview?>(null)
    private val _isPreviewing = MutableStateFlow(false)
    internal val isPreviewing: StateFlow<Boolean> = _isPreviewing.asStateFlow()

    internal val wallpapers: Flow<WallpaperLibrary> = combine(
        dataStore.data.map(::extractRawPrefs).distinctUntilChanged().map(::decodeLibrary),
        preview
    ) { library, draft ->
        if (draft == null) library else library.copy(images = library.images.map {
            if (it.id == draft.id) draft.apply(it) else it
        })
    }.distinctUntilChanged()

    internal fun previewTransparency(id: String, dark: Boolean, value: Float) {
        val amount = value.coerceIn(0f, 1f)
        _isPreviewing.value = true
        preview.value = WallpaperPreview(id) {
            if (dark) it.copy(darkScrimTransparency = amount) else it.copy(lightScrimTransparency = amount)
        }
    }

    internal fun previewBlur(id: String, radius: Int) {
        _isPreviewing.value = true
        preview.value = WallpaperPreview(id) { it.copy(blurRadius = radius.coerceIn(0, 100)) }
    }

    internal suspend fun savePreview() {
        val draft = preview.value ?: return
        try {
            updateWallpaper(draft.id, draft.apply)
        } finally {
            if (preview.compareAndSet(draft, null)) {
                _isPreviewing.value = false
            }
        }
    }

    internal fun observeCourseTheme(scheduleId: Long): Flow<WallpaperCourseTheme> =
        wallpapers.map { it.courseTheme(scheduleId) }.distinctUntilChanged()

    fun observeManualCourseColors(scheduleId: Long): Flow<Map<String, String>> =
        observeCourseTheme(scheduleId).map { it.manualColors }.distinctUntilChanged()

    suspend fun setManualCourseColors(scheduleId: Long, changes: Map<String, String?>) {
        dataStore.edit { prefs ->
            val library = readLibrary(prefs)
            val active = library.active
            val colors = (active?.courseColors ?: library.defaultCourseColors).toMutableMap()
            val prefix = "$scheduleId:"
            changes.forEach { (name, color) ->
                if (color == null) colors.remove("$prefix$name") else colors["$prefix$name"] = color
            }
            changes.forEach { (name, color) ->
                if (color == null) return@forEach
                val conflict = colors.entries.firstOrNull { (key, saved) ->
                    key.startsWith(prefix) && key != "$prefix$name" && WallpaperCoursePalette.tooClose(color, saved)
                }
                require(conflict == null) { "${name}的颜色与${conflict?.key?.removePrefix(prefix)}太接近，请另选一种颜色" }
            }
            if (active == null) prefs[defaultColors] = gson.toJson(colors)
            else prefs.writeLibrary(library.copy(images = library.images.map {
                if (it.id == active.id) it.copy(courseColors = colors) else it
            }))
        }
    }

    internal suspend fun addWallpaper(scheme: BackgroundScheme): Boolean {
        var added = false
        dataStore.edit { prefs ->
            val library = readLibrary(prefs)
            if (library.images.size >= Keys.MAX_BACKGROUNDS_COUNT) return@edit
            prefs.writeLibrary(library.copy(images = library.images + scheme, selectedId = scheme.id, enabled = true))
            added = true
        }
        return added
    }

    internal suspend fun selectWallpaper(id: String) = updateLibrary { library ->
        if (library.images.any { it.id == id }) library.copy(selectedId = id, enabled = true) else library
    }

    internal suspend fun setWallpaperEnabled(enabled: Boolean) = updateLibrary { library ->
        library.copy(enabled = enabled && library.selected != null)
    }

    internal suspend fun updateWallpaper(id: String, change: (BackgroundScheme) -> BackgroundScheme) =
        updateLibrary { library -> library.copy(images = library.images.map { if (it.id == id) change(it) else it }) }

    internal suspend fun removeWallpaper(id: String) = updateLibrary { library ->
        val index = library.images.indexOfFirst { it.id == id }
        if (index < 0) return@updateLibrary library
        val remaining = library.images.filterNot { it.id == id }
        val selectedId = if (library.selectedId == id) remaining.getOrNull(index)?.id ?: remaining.lastOrNull()?.id
            else library.selectedId
        library.copy(images = remaining, selectedId = selectedId, enabled = library.enabled && selectedId != null)
    }

    private suspend fun updateLibrary(change: (WallpaperLibrary) -> WallpaperLibrary) {
        dataStore.edit { prefs -> prefs.writeLibrary(change(readLibrary(prefs))) }
    }

    fun generateColorScheme(seedColor: Int, dark: Boolean): ColorScheme =
        SeedTheme(seedColor).let { if (dark) it.dark else it.light }

}
