package com.wind.ggbond.classtime.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore

/**
 * DataStore 管理类 - 统一管理所有 DataStore 实例
 * 
 * ✅ 解决多个 DataStore 实例冲突问题
 * 使用委托属性确保每个 DataStore 文件只有一个实例
 */

// ✅ 课程时间配置 DataStore（单例）
private val Context.classTimeDataStore by preferencesDataStore(name = "class_time_settings")

// ✅ 应用设置 DataStore（单例）
private val Context.settingsDataStore by preferencesDataStore(name = "app_settings", produceMigrations = { context ->
    listOf(com.wind.ggbond.classtime.ui.theme.WallpaperPreferencesMigration(context))
})

/**
 * DataStore 管理器 - 提供统一的访问接口
 */
object DataStoreManager {
    
    /**
     * 获取课程时间配置 DataStore
     */
    fun getClassTimeDataStore(context: Context) = context.classTimeDataStore
    
    /**
     * 获取应用设置 DataStore
     */
    fun getSettingsDataStore(context: Context) = context.settingsDataStore
    
    // ==================== 课程时间配置相关的 Key ====================
    object ClassTimeKeys {
        val BREAK_DURATION_KEY = intPreferencesKey("break_duration_minutes")
        val CLASS_DURATION_KEY = intPreferencesKey("class_duration_minutes")
        val MORNING_SECTIONS_KEY = intPreferencesKey("morning_sections")
        val AFTERNOON_SECTIONS_KEY = intPreferencesKey("afternoon_sections")
        fun morningSectionsKeyForSchedule(scheduleId: Long) =
            intPreferencesKey("schedule_${scheduleId}_morning_sections")
        fun afternoonSectionsKeyForSchedule(scheduleId: Long) =
            intPreferencesKey("schedule_${scheduleId}_afternoon_sections")
        val VIEW_MODE_KEY = intPreferencesKey("timetable_view_mode")
        val DISPLAY_MODE_KEY = booleanPreferencesKey("display_mode_adaptive")
        
        // 默认值
        const val DEFAULT_BREAK_DURATION = 10 // 默认课间10分钟
        const val DEFAULT_CLASS_DURATION = 40 // 默认课程40分钟
        const val DEFAULT_MORNING_SECTIONS = 4 // 默认上午4节
        const val DEFAULT_AFTERNOON_SECTIONS = 8 // 默认下午8节
        const val DEFAULT_DISPLAY_MODE_ADAPTIVE = true // 默认自适应一屏
    }
    
    // ==================== 应用设置相关的 Key ====================
    object SettingsKeys {
        val REMINDER_ENABLED_KEY = booleanPreferencesKey("reminder_enabled")
        val DEFAULT_REMINDER_MINUTES_KEY = intPreferencesKey("default_reminder_minutes")
        val COMPACT_MODE_ENABLED_KEY = booleanPreferencesKey("compact_mode_enabled")
        val DISCLAIMER_ACCEPTED_KEY = booleanPreferencesKey("disclaimer_accepted")
        val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")  // 功能引导是否完成
        val HEADS_UP_NOTIFICATION_ENABLED_KEY = booleanPreferencesKey("heads_up_notification_enabled")
        val LIVE_NOTIFICATION_ENABLED_KEY = booleanPreferencesKey("live_notification_enabled")
        val SHOW_WEEKEND_KEY = booleanPreferencesKey("show_weekend")
        val SHOW_NON_CURRENT_WEEK_COURSES_KEY = booleanPreferencesKey("show_non_current_week_courses")
        val SCROLLING_GRID_STYLE_KEY = stringPreferencesKey("timetable_scrolling_grid_style")
        val FOCUS_STYLE_KEY = stringPreferencesKey("timetable_focus_style")
        val TIMETABLE_GRID_CARD_STYLE_KEY = stringPreferencesKey("timetable_grid_card_style")
        val TIMETABLE_SCROLL_CARD_STYLE_KEY = stringPreferencesKey("timetable_scroll_card_style")
        
        // ==================== 背景主题相关配置 ====================
        val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        val MANUAL_DARK_THEME_KEY = booleanPreferencesKey("manual_dark_theme")
        val DARK_THEME_START_KEY = intPreferencesKey("dark_theme_start_minutes")
        val DARK_THEME_END_KEY = intPreferencesKey("dark_theme_end_minutes")
        // 背景方案列表（JSON格式）
        val BACKGROUNDS_JSON_KEY = stringPreferencesKey("backgrounds_json")
        // 当前激活的背景索引
        val ACTIVE_BACKGROUND_INDEX_KEY = intPreferencesKey("active_background_index")
        // 是否使用动态主题
        val USE_DYNAMIC_THEME_KEY = booleanPreferencesKey("use_dynamic_theme")
        // 玻璃材质外观配置（JSON格式）
        val GLASS_PREFERENCES_JSON_KEY = stringPreferencesKey("glass_preferences_json")
        // 最后更新检查时间
        val LAST_UPDATE_CHECK_TIME_KEY = longPreferencesKey("last_update_check_time")
        
        // 已读公告的版本（旧版遗留 key，新逻辑改用按公告 id 记录的关闭时间）
        val LAST_READ_ANNOUNCEMENT_VERSION_KEY = stringPreferencesKey("last_read_announcement_version")

        // 公告/提醒按 id 记录的上次关闭时间（id=millis 逐行存储），用于去重与冷却频控
        val ANNOUNCEMENT_CLOSED_TIMES_KEY = stringPreferencesKey("announcement_closed_times")

        /** 是否启用莫奈课程颜色（默认关闭） */


        // 背景主题默认值
        const val DEFAULT_ACTIVE_BACKGROUND_INDEX = 0  // 默认激活第一个背景
        const val MAX_BACKGROUNDS_COUNT = 10  // 最多支持10套背景方案

        // 莫尼课程颜色默认值

    }
}



