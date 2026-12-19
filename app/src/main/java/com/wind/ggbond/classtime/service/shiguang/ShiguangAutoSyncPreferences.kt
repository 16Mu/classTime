package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

internal data class ShiguangAutoSyncSettings(
    val enabled: Boolean = false,
    val intervalHours: Int = ShiguangAutoSyncPreferences.DEFAULT_INTERVAL_HOURS,
    val notifyChanges: Boolean = false,
    val requiresUserAction: Boolean = false,
    val lastSyncAt: Long = 0,
    val lastStatus: String = "",
    val lastAttemptAt: Long = 0
) {
    /**
     * 冷启动时是否应当触发自动同步：
     * 仅在已开启自动同步、未等待人工登录，且距上次同步/冷启动尝试不少于 15 分钟时返回 true。
     */
    fun shouldTriggerStartupSync(now: Long = System.currentTimeMillis()): Boolean {
        if (!enabled || requiresUserAction) return false
        val latest = maxOf(lastSyncAt, lastAttemptAt)
        if (latest <= 0L) return true
        val elapsed = now - latest
        return elapsed < 0L || elapsed >= ShiguangAutoSyncPreferences.STARTUP_COOLDOWN_MILLIS
    }
}

internal const val SHIGUANG_AUTO_SYNC_PREFERENCES = "shiguang_auto_sync"

@Singleton
internal class ShiguangAutoSyncPreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val preferences = context.getSharedPreferences(SHIGUANG_AUTO_SYNC_PREFERENCES, Context.MODE_PRIVATE)
    private val lock = Any()
    private val _settings = MutableStateFlow(read())
    val settings = _settings.asStateFlow()

    fun current(): ShiguangAutoSyncSettings = _settings.value

    suspend fun setEnabled(enabled: Boolean) = change { it.copy(enabled = enabled) }

    suspend fun setIntervalHours(hours: Int) {
        require(hours in SUPPORTED_INTERVALS_HOURS)
        change { it.copy(intervalHours = hours) }
    }

    suspend fun setNotifyChanges(enabled: Boolean) = change { it.copy(notifyChanges = enabled) }

    suspend fun setRequiresUserAction(required: Boolean) = change { it.copy(requiresUserAction = required) }

    /** 首次读取为空后复查。读取异常交给调用方处理，不能用初始值为 null 的状态流判断解绑。 */
    suspend fun disableIfStillUnbound(sessions: ShiguangSessionStore): Boolean {
        if (!current().enabled || sessions.load() != null) return false
        return withContext(Dispatchers.IO) {
            synchronized(lock) {
                val latest = current()
                // 复查结束到取得写锁之间可能已重新绑定或由用户关闭。
                if (!latest.enabled || sessions.binding.value != null) return@synchronized false
                persist(latest.copy(
                    enabled = false,
                    requiresUserAction = false,
                    lastSyncAt = 0,
                    lastAttemptAt = 0,
                    lastStatus = "未找到本机教务绑定，已关闭自动同步"
                ))
                true
            }
        }
    }

    /** 原子校验冷启动冷却窗口并记录尝试时间，避免并发或短时间内重复入队。 */
    suspend fun recordStartupAttempt(at: Long = System.currentTimeMillis()): Boolean =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val latest = current()
                if (!latest.shouldTriggerStartupSync(at)) return@synchronized false
                persist(latest.copy(lastAttemptAt = at))
                true
            }
        }

    suspend fun recordSync(
        status: String,
        at: Long = System.currentTimeMillis(),
        requiresUserAction: Boolean? = null
    ) = change {
        it.copy(
            lastSyncAt = at,
            lastStatus = status.take(MAX_STATUS_LENGTH),
            requiresUserAction = requiresUserAction ?: it.requiresUserAction
        )
    }

    private suspend fun change(transform: (ShiguangAutoSyncSettings) -> ShiguangAutoSyncSettings) {
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                persist(transform(_settings.value))
            }
        }
    }

    private fun persist(settings: ShiguangAutoSyncSettings) {
        val saved = preferences.edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putInt(KEY_INTERVAL_HOURS, settings.intervalHours)
            .putBoolean(KEY_NOTIFY_CHANGES, settings.notifyChanges)
            .putBoolean(KEY_REQUIRES_USER_ACTION, settings.requiresUserAction)
            .putLong(KEY_LAST_SYNC_AT, settings.lastSyncAt)
            .putLong(KEY_LAST_ATTEMPT_AT, settings.lastAttemptAt)
            .putString(KEY_LAST_STATUS, settings.lastStatus)
            .commit()
        if (!saved) throw IOException("无法保存教务同步设置")
        _settings.value = settings
    }

    private fun read() = ShiguangAutoSyncSettings(
        enabled = preferences.getBoolean(KEY_ENABLED, false),
        intervalHours = preferences.getInt(KEY_INTERVAL_HOURS, DEFAULT_INTERVAL_HOURS)
            .takeIf { it in SUPPORTED_INTERVALS_HOURS } ?: DEFAULT_INTERVAL_HOURS,
        notifyChanges = preferences.getBoolean(KEY_NOTIFY_CHANGES, false),
        requiresUserAction = preferences.getBoolean(KEY_REQUIRES_USER_ACTION, false),
        lastSyncAt = preferences.getLong(KEY_LAST_SYNC_AT, 0),
        lastStatus = preferences.getString(KEY_LAST_STATUS, "").orEmpty(),
        lastAttemptAt = preferences.getLong(KEY_LAST_ATTEMPT_AT, 0)
    )

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_INTERVAL_HOURS = "interval_hours"
        private const val KEY_NOTIFY_CHANGES = "notify_changes"
        private const val KEY_REQUIRES_USER_ACTION = "requires_user_action"
        private const val KEY_LAST_SYNC_AT = "last_sync_at"
        private const val KEY_LAST_ATTEMPT_AT = "last_attempt_at"
        private const val KEY_LAST_STATUS = "last_status"
        private const val MAX_STATUS_LENGTH = 240
        const val DEFAULT_INTERVAL_HOURS = 24
        const val STARTUP_COOLDOWN_MILLIS = 15L * 60L * 1000L
        val UI_INTERVALS_HOURS = listOf(6, 12, 24, 48, 72)
        val SUPPORTED_INTERVALS_HOURS = setOf(1, 3, 6, 12, 24, 48, 72)
    }
}
