package com.wind.ggbond.classtime.widget.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

private val Context.widgetPreferences by preferencesDataStore(name = "widget_preferences")
internal object WidgetPreferencesManager {
    suspend fun showTomorrow(context: Context, id: Int, legacyDefault: Boolean = false): Boolean =
        observeShowTomorrow(context, id, legacyDefault).first()
    fun observeShowTomorrow(context: Context, id: Int, legacyDefault: Boolean = false) =
        context.widgetPreferences.data.map { it[booleanPreferencesKey("after_classes_$id")] ?: legacyDefault }.distinctUntilChanged()
    suspend fun setShowTomorrow(context: Context, id: Int, enabled: Boolean) {
        context.widgetPreferences.edit { it[booleanPreferencesKey("after_classes_$id")] = enabled }
    }
    suspend fun remove(context: Context, id: Int) {
        context.widgetPreferences.edit { it.remove(booleanPreferencesKey("after_classes_$id")) }
    }
    /** 清空全部小组件偏好，用于「清除所有数据」。 */
    suspend fun clear(context: Context) {
        context.widgetPreferences.edit { it.clear() }
    }
}
