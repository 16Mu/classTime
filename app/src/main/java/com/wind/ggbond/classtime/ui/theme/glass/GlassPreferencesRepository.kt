package com.wind.ggbond.classtime.ui.theme.glass

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 玻璃外观配置仓库：
 * - [preferences] 仅监听 [DataStoreManager.SettingsKeys.GLASS_PREFERENCES_JSON_KEY]，
 *   并在 JSON 解码前先执行 [distinctUntilChanged]，避免无关设置写入触发重复反序列化。
 * - [livePreferences] 合并内存态预览流，在强度滑块拖动时提供 60–120fps 零磁盘 I/O 实时反馈。
 */
@Singleton
class GlassPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        DataStoreManager.getSettingsDataStore(context),
    )

    private val previewState = MutableStateFlow<GlassPreferences?>(null)

    val preferences: Flow<GlassPreferences> = dataStore.data
        .map { prefs -> prefs[DataStoreManager.SettingsKeys.GLASS_PREFERENCES_JSON_KEY] }
        .distinctUntilChanged()
        .map(::decodeGlassPreferences)
        .distinctUntilChanged()

    val livePreferences: Flow<GlassPreferences> = combine(preferences, previewState) { saved, preview ->
        preview ?: saved
    }.distinctUntilChanged()

    /**
     * 内存态实时预览（不落盘），用于设置页拖动滑块或临时预览。
     */
    fun preview(prefs: GlassPreferences) {
        previewState.value = prefs.normalized()
    }

    /**
     * 放弃未提交的内存态预览，恢复持久化状态。
     */
    fun clearPreview() {
        previewState.value = null
    }

    /**
     * 将当前内存态预览落盘到 DataStore，提交完成后仅在无更新预览时清空预览态。
     */
    suspend fun commitPreview() {
        val pending = previewState.value ?: return
        val normalized = pending.normalized()
        dataStore.edit { mutablePrefs ->
            mutablePrefs[DataStoreManager.SettingsKeys.GLASS_PREFERENCES_JSON_KEY] =
                encodeGlassPreferences(normalized)
        }
        previewState.compareAndSet(pending, null)
    }

    /**
     * 持久化指定配置，并清除过期的预览态。
     */
    suspend fun save(prefs: GlassPreferences) {
        val normalized = prefs.normalized()
        dataStore.edit { mutablePrefs ->
            mutablePrefs[DataStoreManager.SettingsKeys.GLASS_PREFERENCES_JSON_KEY] =
                encodeGlassPreferences(normalized)
        }
        previewState.value = null
    }

    /**
     * 原子读取当前持久化配置、应用转换并写回 DataStore。
     */
    suspend fun update(transform: (GlassPreferences) -> GlassPreferences) {
        dataStore.edit { mutablePrefs ->
            val current = decodeGlassPreferences(
                mutablePrefs[DataStoreManager.SettingsKeys.GLASS_PREFERENCES_JSON_KEY],
            )
            val updated = transform(current).normalized()
            mutablePrefs[DataStoreManager.SettingsKeys.GLASS_PREFERENCES_JSON_KEY] =
                encodeGlassPreferences(updated)
        }
        previewState.value = null
    }

    /**
     * 重置玻璃外观为默认配置。
     */
    suspend fun reset() {
        previewState.value = null
        dataStore.edit { mutablePrefs ->
            mutablePrefs.remove(DataStoreManager.SettingsKeys.GLASS_PREFERENCES_JSON_KEY)
        }
    }
}
