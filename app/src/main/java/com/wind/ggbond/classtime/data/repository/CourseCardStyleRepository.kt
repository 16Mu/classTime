package com.wind.ggbond.classtime.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleCodec
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.data.model.normalized
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AppearanceTarget(val mode: CourseCardMode, val overview: Boolean)

@Singleton
class CourseCardStyleRepository private constructor(
    private val dataStore: DataStore<Preferences>,
    private val timeStore: DataStore<Preferences> = dataStore,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        DataStoreManager.getSettingsDataStore(context), DataStoreManager.getClassTimeDataStore(context),
    )

    val target = combine(timeStore.data, dataStore.data) { time, settings ->
        val keys = DataStoreManager.ClassTimeKeys
        val overview = time[keys.DISPLAY_MODE_KEY] ?: keys.DEFAULT_DISPLAY_MODE_ADAPTIVE
        val focus = settings[DataStoreManager.SettingsKeys.COMPACT_MODE_ENABLED_KEY] ?: false
        val mode = if ((time[keys.VIEW_MODE_KEY] ?: 0) == 0) CourseCardMode.gridMode(overview, focus)
            else CourseCardMode.SCROLL
        AppearanceTarget(mode, overview)
    }.distinctUntilChanged()

    private fun key(mode: CourseCardMode) = with(DataStoreManager.SettingsKeys) {
        when (mode) {
            CourseCardMode.GRID -> TIMETABLE_GRID_CARD_STYLE_KEY
            CourseCardMode.GRID_SCROLL -> SCROLLING_GRID_STYLE_KEY
            CourseCardMode.FOCUS -> FOCUS_STYLE_KEY
            CourseCardMode.SCROLL -> TIMETABLE_SCROLL_CARD_STYLE_KEY
        }
    }

    private data class RawCardStylePrefs(
        val grid: String?,
        val scroll: String?,
        val hasScrollingGrid: Boolean,
        val scrollingGrid: String?,
        val focus: String?,
    )

    val styles: Flow<TimetableCardStyles> = dataStore.data
        .map { preferences ->
            RawCardStylePrefs(
                grid = preferences[key(CourseCardMode.GRID)],
                scroll = preferences[key(CourseCardMode.SCROLL)],
                hasScrollingGrid = preferences.contains(key(CourseCardMode.GRID_SCROLL)),
                scrollingGrid = preferences[key(CourseCardMode.GRID_SCROLL)],
                focus = preferences[key(CourseCardMode.FOCUS)],
            )
        }
        .distinctUntilChanged()
        .map { raw ->
            val grid = CourseCardStyleCodec.decode(raw.grid, CourseCardMode.GRID)
            TimetableCardStyles(
                grid = grid,
                scroll = CourseCardStyleCodec.decode(raw.scroll, CourseCardMode.SCROLL),
                scrollingGrid = if (raw.hasScrollingGrid) {
                    CourseCardStyleCodec.decode(raw.scrollingGrid, CourseCardMode.GRID_SCROLL)
                } else grid,
                focus = CourseCardStyleCodec.decode(raw.focus, CourseCardMode.FOCUS),
            )
        }
        .distinctUntilChanged()

    val widths: Flow<Map<Long, CourseCardWidth>> = dataStore.data
        .map { it[widthsKey] }
        .distinctUntilChanged()
        .map(::decodeWidths)
        .distinctUntilChanged()

    suspend fun saveWidth(courseId: Long, width: CourseCardWidth) {
        dataStore.edit { preferences ->
            val widths = decodeWidths(preferences[widthsKey]).toMutableMap()
            val normalized = width.normalized()
            if (normalized == CourseCardWidth.Full) widths.remove(courseId) else widths[courseId] = normalized
            preferences[widthsKey] = gson.toJson(widths)
        }
    }

    private fun decodeWidths(value: String?): Map<Long, CourseCardWidth> {
        if (value.isNullOrBlank()) return emptyMap()
        return runCatching { gson.fromJson<Map<Long, CourseCardWidth>>(value, widthMapType).mapValues { it.value.normalized() } }
            .getOrDefault(emptyMap())
    }

    suspend fun save(mode: CourseCardMode, style: CourseCardStyle) {
        dataStore.edit { preferences ->
            // 旧版只有一份周课表。首次改写总览前，冻结滚动模式原有配置。
            val scrolling = key(CourseCardMode.GRID_SCROLL)
            if (mode == CourseCardMode.GRID && !preferences.contains(scrolling)) {
                preferences[scrolling] = preferences[key(mode)]
                    ?: CourseCardStyleCodec.encode(TimetableCardStyles.Default.scrollingGrid, CourseCardMode.GRID_SCROLL)
            }
            preferences[key(mode)] = CourseCardStyleCodec.encode(style, mode)
        }
    }

    suspend fun saveAll(styles: TimetableCardStyles) {
        dataStore.edit { preferences ->
            CourseCardMode.entries.forEach { mode ->
                preferences[key(mode)] = CourseCardStyleCodec.encode(styles.forMode(mode), mode)
            }
        }
    }

    suspend fun setCompactModeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[DataStoreManager.SettingsKeys.COMPACT_MODE_ENABLED_KEY] = enabled
        }
    }

    suspend fun setDisplayModeAdaptive(adaptive: Boolean) {
        timeStore.edit { preferences ->
            preferences[DataStoreManager.ClassTimeKeys.DISPLAY_MODE_KEY] = adaptive
        }
    }

    companion object {
        private val gson = Gson()
        private val widthMapType = object : TypeToken<Map<Long, CourseCardWidth>>() {}.type
        private val widthsKey = stringPreferencesKey("timetable_course_card_widths")
        internal fun withDataStore(dataStore: DataStore<Preferences>) = CourseCardStyleRepository(dataStore)
    }
}
