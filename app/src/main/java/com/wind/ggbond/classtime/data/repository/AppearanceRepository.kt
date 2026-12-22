package com.wind.ggbond.classtime.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import com.wind.ggbond.classtime.ui.theme.ThemeMode
import com.wind.ggbond.classtime.ui.theme.ThemePreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppearanceRepository @Inject constructor(@ApplicationContext context: Context) {
    private val dataStore = DataStoreManager.getSettingsDataStore(context)

    val preferences = dataStore.data.map { prefs ->
        val defaults = ThemePreferences()
        ThemePreferences(
            mode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE_KEY] } ?: defaults.mode,
            manualDark = prefs[Keys.MANUAL_DARK_THEME_KEY] ?: defaults.manualDark,
            darkStart = prefs[Keys.DARK_THEME_START_KEY]?.let { LocalTime.ofSecondOfDay(it * 60L) } ?: defaults.darkStart,
            darkEnd = prefs[Keys.DARK_THEME_END_KEY]?.let { LocalTime.ofSecondOfDay(it * 60L) } ?: defaults.darkEnd,
        )
    }.distinctUntilChanged()

    suspend fun setMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE_KEY] = mode.name }
    }

    suspend fun selectManualTheme(dark: Boolean) {
        dataStore.edit {
            it[Keys.MANUAL_DARK_THEME_KEY] = dark
            it[Keys.THEME_MODE_KEY] = ThemeMode.MANUAL.name
        }
    }

    suspend fun setDarkPeriod(start: LocalTime, end: LocalTime) {
        val startMinute = start.hour * 60 + start.minute
        val endMinute = end.hour * 60 + end.minute
        require(startMinute != endMinute) { "开始和结束时间不能相同" }
        dataStore.edit {
            it[Keys.DARK_THEME_START_KEY] = startMinute
            it[Keys.DARK_THEME_END_KEY] = endMinute
        }
    }
}
