package com.wind.ggbond.classtime.data.repository

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import com.wind.ggbond.classtime.domain.notification.NotificationPolicyProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository, NotificationPolicyProvider {

    private val ds = DataStoreManager.getSettingsDataStore(context)
    private val K = DataStoreManager.SettingsKeys

    // ==================== 通用读写方法 ====================

    private suspend fun <T> get(key: androidx.datastore.preferences.core.Preferences.Key<T>, default: T): T =
        ds.data.first()[key] ?: default

    private suspend fun <T> set(key: androidx.datastore.preferences.core.Preferences.Key<T>, value: T) {
        ds.edit { it[key] = value }
    }

    private fun <T> observe(key: androidx.datastore.preferences.core.Preferences.Key<T>, default: T): Flow<T> =
        ds.data.map { it[key] ?: default }

    private suspend fun getBool(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, default: Boolean = false): Boolean = get(key, default)
    private suspend fun setBool(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, value: Boolean) = set(key, value)
    private fun observeBool(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, default: Boolean = false): Flow<Boolean> = observe(key, default)
    private suspend fun getInt(key: androidx.datastore.preferences.core.Preferences.Key<Int>, default: Int): Int = get(key, default)
    private suspend fun setInt(key: androidx.datastore.preferences.core.Preferences.Key<Int>, value: Int) = set(key, value)
    private fun observeInt(key: androidx.datastore.preferences.core.Preferences.Key<Int>, default: Int): Flow<Int> = observe(key, default)
    private suspend fun getLong(key: androidx.datastore.preferences.core.Preferences.Key<Long>, default: Long = 0L): Long = get(key, default)
    private suspend fun setLong(key: androidx.datastore.preferences.core.Preferences.Key<Long>, value: Long) = set(key, value)

    // ==================== 引导相关 ====================

    override suspend fun isDisclaimerAccepted(): Boolean = getBool(K.DISCLAIMER_ACCEPTED_KEY)
    override suspend fun setDisclaimerAccepted(accepted: Boolean) = setBool(K.DISCLAIMER_ACCEPTED_KEY, accepted)
    override fun observeDisclaimerAccepted(): Flow<Boolean> = observeBool(K.DISCLAIMER_ACCEPTED_KEY)

    override suspend fun isOnboardingCompleted(): Boolean = getBool(K.ONBOARDING_COMPLETED_KEY)
    override suspend fun setOnboardingCompleted(completed: Boolean) = setBool(K.ONBOARDING_COMPLETED_KEY, completed)
    override fun observeOnboardingCompleted(): Flow<Boolean> = observeBool(K.ONBOARDING_COMPLETED_KEY)

    // ==================== 提醒相关 ====================

    override suspend fun isReminderEnabled(): Boolean = getBool(K.REMINDER_ENABLED_KEY)
    override suspend fun setReminderEnabled(enabled: Boolean) = setBool(K.REMINDER_ENABLED_KEY, enabled)
    override fun observeReminderEnabled(): Flow<Boolean> = observeBool(K.REMINDER_ENABLED_KEY)

    override suspend fun getDefaultReminderMinutes(): Int = getInt(K.DEFAULT_REMINDER_MINUTES_KEY, 10)
    override suspend fun setDefaultReminderMinutes(minutes: Int) = setInt(K.DEFAULT_REMINDER_MINUTES_KEY, minutes)
    override fun observeDefaultReminderMinutes(): Flow<Int> = observeInt(K.DEFAULT_REMINDER_MINUTES_KEY, 10)

    override suspend fun isHeadsUpNotificationEnabled(): Boolean = getBool(K.HEADS_UP_NOTIFICATION_ENABLED_KEY, true)
    override suspend fun setHeadsUpNotificationEnabled(enabled: Boolean) = setBool(K.HEADS_UP_NOTIFICATION_ENABLED_KEY, enabled)
    override fun observeHeadsUpNotificationEnabled(): Flow<Boolean> = observeBool(K.HEADS_UP_NOTIFICATION_ENABLED_KEY, true)

    override suspend fun isLiveNotificationEnabled(): Boolean = getBool(K.LIVE_NOTIFICATION_ENABLED_KEY, true)
    override suspend fun setLiveNotificationEnabled(enabled: Boolean) = setBool(K.LIVE_NOTIFICATION_ENABLED_KEY, enabled)
    override fun observeLiveNotificationEnabled(): Flow<Boolean> = observeBool(K.LIVE_NOTIFICATION_ENABLED_KEY, true)

    override suspend fun getCourseNotificationPolicy(): CourseNotificationPolicy =
        ds.data.first().toCourseNotificationPolicy()

    override fun observeCourseNotificationPolicy(): Flow<CourseNotificationPolicy> =
        ds.data.map { it.toCourseNotificationPolicy() }.distinctUntilChanged()

    override suspend fun readPolicy(): CourseNotificationPolicy = getCourseNotificationPolicy()

    private fun Preferences.toCourseNotificationPolicy(): CourseNotificationPolicy =
        CourseNotificationPolicy(
            enabled = this[K.REMINDER_ENABLED_KEY] ?: false,
            leadMinutes = (this[K.DEFAULT_REMINDER_MINUTES_KEY] ?: CourseNotificationPolicy.DEFAULT_LEAD_MINUTES).coerceAtLeast(0),
            headsUpEnabled = this[K.HEADS_UP_NOTIFICATION_ENABLED_KEY] ?: true,
            liveEnabled = this[K.LIVE_NOTIFICATION_ENABLED_KEY] ?: true,
        )

    // ==================== 显示模式 ====================

    override suspend fun isCompactModeEnabled(): Boolean = getBool(K.COMPACT_MODE_ENABLED_KEY)
    override suspend fun setCompactModeEnabled(enabled: Boolean) = setBool(K.COMPACT_MODE_ENABLED_KEY, enabled)
    override fun observeCompactModeEnabled(): Flow<Boolean> = observeBool(K.COMPACT_MODE_ENABLED_KEY)

    override suspend fun isShowWeekendEnabled(): Boolean = getBool(K.SHOW_WEEKEND_KEY, true)
    override suspend fun setShowWeekendEnabled(enabled: Boolean) = setBool(K.SHOW_WEEKEND_KEY, enabled)
    override fun observeShowWeekendEnabled(): Flow<Boolean> = observeBool(K.SHOW_WEEKEND_KEY, true)


    // ==================== 应用版本检查 ====================

    override suspend fun getLastUpdateCheckTime(): Long = getLong(K.LAST_UPDATE_CHECK_TIME_KEY)
    override suspend fun setLastUpdateCheckTime(time: Long) = setLong(K.LAST_UPDATE_CHECK_TIME_KEY, time)

}
