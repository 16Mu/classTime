package com.wind.ggbond.classtime.data.repository

import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {

    // ==================== 引导相关 ====================

    suspend fun isDisclaimerAccepted(): Boolean
    suspend fun setDisclaimerAccepted(accepted: Boolean)
    fun observeDisclaimerAccepted(): Flow<Boolean>

    suspend fun isOnboardingCompleted(): Boolean
    suspend fun setOnboardingCompleted(completed: Boolean)
    fun observeOnboardingCompleted(): Flow<Boolean>

    // ==================== 提醒相关 ====================

    suspend fun isReminderEnabled(): Boolean
    suspend fun setReminderEnabled(enabled: Boolean)
    fun observeReminderEnabled(): Flow<Boolean>

    suspend fun getDefaultReminderMinutes(): Int
    suspend fun setDefaultReminderMinutes(minutes: Int)
    fun observeDefaultReminderMinutes(): Flow<Int>

    suspend fun isHeadsUpNotificationEnabled(): Boolean
    suspend fun setHeadsUpNotificationEnabled(enabled: Boolean)
    fun observeHeadsUpNotificationEnabled(): Flow<Boolean>

    suspend fun isLiveNotificationEnabled(): Boolean
    suspend fun setLiveNotificationEnabled(enabled: Boolean)
    fun observeLiveNotificationEnabled(): Flow<Boolean>

    suspend fun getCourseNotificationPolicy(): CourseNotificationPolicy
    fun observeCourseNotificationPolicy(): Flow<CourseNotificationPolicy>

    // ==================== 显示模式 ====================

    suspend fun isCompactModeEnabled(): Boolean
    suspend fun setCompactModeEnabled(enabled: Boolean)
    fun observeCompactModeEnabled(): Flow<Boolean>

    suspend fun isShowWeekendEnabled(): Boolean
    suspend fun setShowWeekendEnabled(enabled: Boolean)
    fun observeShowWeekendEnabled(): Flow<Boolean>


    // ==================== 应用版本检查 ====================

    suspend fun getLastUpdateCheckTime(): Long
    suspend fun setLastUpdateCheckTime(time: Long)

}
