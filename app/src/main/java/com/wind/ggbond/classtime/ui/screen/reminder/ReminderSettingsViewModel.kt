package com.wind.ggbond.classtime.ui.screen.reminder

import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import com.wind.ggbond.classtime.service.CourseReminderNotifications
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * 权限类型枚举
 * 标识各类提醒所需权限
 */
enum class PermissionType {
    /** 通知权限 */
    NOTIFICATION,
    /** 准时提醒权限 (Android 12+) */
    EXACT_ALARM,
    LIVE_NOTIFICATION,
    LIVE_BANNER
}

/**
 * 权限状态数据类
 * 描述单个权限的当前状态
 */
data class PermissionState(
    val type: PermissionType,       // 权限类型
    val name: String,               // 显示名称
    val description: String,        // 简短描述
    val isGranted: Boolean?         // null 表示厂商未提供公开查询接口，需要用户在系统设置中确认
)

/**
 * 课程提醒设置页面 ViewModel
 * 管理提醒开关、偏好配置、实时通知和权限状态
 */
@HiltViewModel
class ReminderSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val reminderScheduler: IAlarmScheduler,
) : ViewModel() {

    private val modeLock = Mutex()

    /** 当前设备是否支持 Android 16+ 实时通知。 */
    val supportsLiveNotification: Boolean = CourseReminderNotifications.isLiveNotificationSupported()

    // 提醒总开关状态
    private val _reminderEnabled = MutableStateFlow(false)
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled.asStateFlow()

    // 提前提醒分钟数
    private val _defaultReminderMinutes = MutableStateFlow(CourseNotificationPolicy.DEFAULT_LEAD_MINUTES)
    val defaultReminderMinutes: StateFlow<Int> = _defaultReminderMinutes.asStateFlow()

    // 悬浮通知开关状态
    private val _headsUpNotificationEnabled = MutableStateFlow(true)
    val headsUpNotificationEnabled: StateFlow<Boolean> = _headsUpNotificationEnabled.asStateFlow()

    // 实时通知开关状态（Android 16+ 默认开启）
    private val _liveNotificationEnabled = MutableStateFlow(true)
    val liveNotificationEnabled: StateFlow<Boolean> = _liveNotificationEnabled.asStateFlow()

    // 实时通知所需系统权限是否已就绪
    private val _liveNotificationReady = MutableStateFlow(false)
    val liveNotificationReady: StateFlow<Boolean> = _liveNotificationReady.asStateFlow()

    // 权限状态列表
    private val _permissionStates = MutableStateFlow<List<PermissionState>>(emptyList())
    val permissionStates: StateFlow<List<PermissionState>> = _permissionStates.asStateFlow()

    // 提前时间选择器对话框状态
    private val _showMinutesSelector = MutableStateFlow(false)
    val showMinutesSelector: StateFlow<Boolean> = _showMinutesSelector.asStateFlow()

    // 实时通知权限引导对话框状态
    private val _showLivePermissionDialog = MutableStateFlow(false)
    val showLivePermissionDialog: StateFlow<Boolean> = _showLivePermissionDialog.asStateFlow()

    private val _messageEvent = MutableSharedFlow<String>()
    val messageEvent = _messageEvent.asSharedFlow()

    private suspend fun showMessage(message: String) {
        _messageEvent.emit(message)
    }

    fun postMessage(message: String) {
        viewModelScope.launch {
            _messageEvent.emit(message)
        }
    }

    init {
        observePolicy()
        refreshPermissionStates()
    }

    private fun observePolicy() {
        viewModelScope.launch {
            settingsRepository.observeCourseNotificationPolicy().collect { policy ->
                val permissionRelevantChanged =
                    _reminderEnabled.value != policy.enabled ||
                        _liveNotificationEnabled.value != policy.liveEnabled
                _reminderEnabled.value = policy.enabled
                _defaultReminderMinutes.value = policy.leadMinutes
                _headsUpNotificationEnabled.value = policy.headsUpEnabled
                _liveNotificationEnabled.value = policy.liveEnabled
                if (permissionRelevantChanged) refreshPermissionStates()
            }
        }
    }

    fun onResume() {
        viewModelScope.launch {
            try {
                modeLock.withLock {
                    val policy = settingsRepository.getCourseNotificationPolicy()
                    _reminderEnabled.value = policy.enabled
                    _defaultReminderMinutes.value = policy.leadMinutes
                    _headsUpNotificationEnabled.value = policy.headsUpEnabled
                    _liveNotificationEnabled.value = policy.liveEnabled
                    refreshPermissionStates()
                    if (policy.enabled) {
                        reminderScheduler.rescheduleAllReminders()
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("ReminderSettings", "刷新课程提醒失败", error)
                showMessage("刷新课程提醒失败，请重试")
            }
        }
    }

    /** 刷新提醒设置页展示的必需权限状态。 */
    fun refreshPermissionStates() {
        val states = mutableListOf<PermissionState>()

        // 1. 通知权限（所有设备）
        val hasNotification = NotificationManagerCompat.from(context).areNotificationsEnabled()
        states.add(
            PermissionState(
                type = PermissionType.NOTIFICATION,
                name = "通知权限",
                description = "允许应用发送课程提醒通知",
                isGranted = hasNotification,
            )
        )

        // 2. 实时通知专项权限（支持实时通知的 Android 16+ 设备，且实时通知开关开启时展示）
        if (supportsLiveNotification) {
            CourseReminderNotifications.ensureLiveChannel(context)
            val canPromote = CourseReminderNotifications.canPromote(context)
            val channelAllowed = CourseReminderNotifications.hasLiveChannelPermission(context)
            _liveNotificationReady.value = hasNotification && canPromote && channelAllowed
            if (_liveNotificationEnabled.value) {
                states.add(
                    PermissionState(
                        type = PermissionType.LIVE_NOTIFICATION,
                        name = "实时通知权限",
                        description = "允许持续展示课程倒计时",
                        isGranted = canPromote,
                    )
                )
                states.add(
                    PermissionState(
                        type = PermissionType.LIVE_BANNER,
                        name = "实时通知横幅权限",
                        description = if (CourseReminderNotifications.needsBannerConfirmation()) {
                            "须在系统设置中同时开启横幅通知和实时通知"
                        } else {
                            "允许课程实时通知显示横幅"
                        },
                        isGranted = if (channelAllowed && CourseReminderNotifications.needsBannerConfirmation()) null else channelAllowed,
                    )
                )
            }
        } else {
            _liveNotificationReady.value = false
        }

        // 3. 准时提醒权限 (Android 12+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            val canExactAlarm = alarmManager.canScheduleExactAlarms()
            states.add(
                PermissionState(
                    type = PermissionType.EXACT_ALARM,
                    name = "准时提醒权限",
                    description = "确保通知能在精确的时间送达",
                    isGranted = canExactAlarm,
                )
            )
        }

        _permissionStates.value = states
    }

    /**
     * 切换提醒总开关
     */
    fun updateReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                modeLock.withLock {
                    settingsRepository.setReminderEnabled(enabled)
                    _reminderEnabled.value = enabled
                    refreshPermissionStates()
                    if (enabled) reminderScheduler.rescheduleAllReminders()
                    else reminderScheduler.cancelAllReminders()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("ReminderSettings", "切换课程提醒失败", error)
                showMessage("更新课程提醒失败，请重试")
            }
        }
    }

    /**
     * 更新提前提醒分钟数（5–60 分钟）
     */
    fun updateDefaultReminderMinutes(minutes: Int) {
        viewModelScope.launch {
            try {
                modeLock.withLock {
                    val safeMinutes = minutes.coerceIn(
                        CourseNotificationPolicy.MIN_UI_LEAD_MINUTES,
                        CourseNotificationPolicy.MAX_UI_LEAD_MINUTES,
                    )
                    settingsRepository.setDefaultReminderMinutes(safeMinutes)
                    _defaultReminderMinutes.value = safeMinutes
                    if (settingsRepository.isReminderEnabled()) {
                        reminderScheduler.rescheduleAllReminders()
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("ReminderSettings", "更新提前提醒时间失败", error)
                showMessage("更新提前提醒时间失败，请重试")
            }
        }
    }

    /**
     * 切换实时通知开关（仅 Android 16+ 支持设备显示）
     */
    fun updateLiveNotificationEnabled(enabled: Boolean) {
        if (!supportsLiveNotification) return
        viewModelScope.launch {
            try {
                modeLock.withLock {
                    settingsRepository.setLiveNotificationEnabled(enabled)
                    _liveNotificationEnabled.value = enabled
                    refreshPermissionStates()
                    _showLivePermissionDialog.value = enabled && _permissionStates.value.any {
                        it.type != PermissionType.EXACT_ALARM && it.isGranted != true
                    }
                    if (settingsRepository.isReminderEnabled()) {
                        reminderScheduler.rescheduleAllReminders()
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("ReminderSettings", "更新实时通知失败", error)
                showMessage("更新实时通知失败，请重试")
            }
        }
    }

    /**
     * 更新悬浮通知开关
     */
    fun updateHeadsUpNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                modeLock.withLock {
                    settingsRepository.setHeadsUpNotificationEnabled(enabled)
                    _headsUpNotificationEnabled.value = enabled
                    CourseReminderNotifications.ensureReminderChannel(context, enabled)
                    refreshPermissionStates()
                    reminderScheduler.rescheduleAllReminders()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (e: Exception) {
                AppLogger.e("ReminderSettings", "更新悬浮通知设置失败", e)
                showMessage("更新横幅通知失败，请重试")
            }
        }
    }

    // ==================== 对话框控制 ====================

    /** 显示提前时间选择器 */
    fun showMinutesSelector() {
        _showMinutesSelector.value = true
    }

    /** 隐藏提前时间选择器 */
    fun hideMinutesSelector() {
        _showMinutesSelector.value = false
    }

    /** 隐藏实时通知权限引导弹窗 */
    fun hideLivePermissionDialog() {
        _showLivePermissionDialog.value = false
    }
}
