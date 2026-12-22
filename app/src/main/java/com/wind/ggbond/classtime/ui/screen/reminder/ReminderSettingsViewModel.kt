package com.wind.ggbond.classtime.ui.screen.reminder

import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.domain.notification.CourseReminderKind
import com.wind.ggbond.classtime.service.CourseReminderNotifications
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.ReminderDiagnostic
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
 * 管理提醒开关、偏好配置和权限状态
 */
@HiltViewModel
class ReminderSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val courseRepository: CourseRepository,
    private val scheduleRepository: ScheduleRepository,
    private val settingsRepository: SettingsRepository,
    private val reminderScheduler: IAlarmScheduler
) : ViewModel() {

    private val modeLock = Mutex()

    // 提醒总开关状态
    private val _reminderEnabled = MutableStateFlow(false)
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled.asStateFlow()

    // 提前提醒分钟数
    private val _defaultReminderMinutes = MutableStateFlow(10)
    val defaultReminderMinutes: StateFlow<Int> = _defaultReminderMinutes.asStateFlow()

    // 悬浮通知开关状态
    private val _headsUpNotificationEnabled = MutableStateFlow(true)
    val headsUpNotificationEnabled: StateFlow<Boolean> = _headsUpNotificationEnabled.asStateFlow()

    // 权限状态列表
    private val _permissionStates = MutableStateFlow<List<PermissionState>>(emptyList())
    val permissionStates: StateFlow<List<PermissionState>> = _permissionStates.asStateFlow()

    // 提前时间选择器对话框状态
    private val _showMinutesSelector = MutableStateFlow(false)
    val showMinutesSelector: StateFlow<Boolean> = _showMinutesSelector.asStateFlow()

    // 提醒测试对话框状态
    private val _showReminderTestDialog = MutableStateFlow(false)
    val showReminderTestDialog: StateFlow<Boolean> = _showReminderTestDialog.asStateFlow()

    private val _messageEvent = MutableSharedFlow<String>()
    val messageEvent = _messageEvent.asSharedFlow()

    private suspend fun showMessage(message: String) {
        _messageEvent.emit(message)
    }

    init {
        observePolicy()
        refreshPermissionStates()
    }

    private fun observePolicy() {
        viewModelScope.launch {
            settingsRepository.observeCourseNotificationPolicy().collect { policy ->
                val reminderChanged = _reminderEnabled.value != policy.enabled
                _reminderEnabled.value = policy.enabled
                _defaultReminderMinutes.value = policy.leadMinutes
                _headsUpNotificationEnabled.value = policy.headsUpEnabled
                if (reminderChanged) refreshPermissionStates()
            }
        }
    }

    fun onResume() {
        viewModelScope.launch {
            try {
                modeLock.withLock {
                    refreshPermissionStates()
                    if (settingsRepository.isReminderEnabled()) {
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
                isGranted = hasNotification
            )
        )

        if (Build.VERSION.SDK_INT >= 36 && _reminderEnabled.value) {
            CourseReminderNotifications.ensureLiveChannel(context)
            states.add(
                PermissionState(
                    PermissionType.LIVE_NOTIFICATION,
                    "实时通知权限",
                    "允许持续展示课程倒计时",
                    CourseReminderNotifications.canPromote(context)
                )
            )
            val channelAllowed = CourseReminderNotifications.hasLiveChannelPermission(context)
            states.add(
                PermissionState(
                    PermissionType.LIVE_BANNER,
                    "实时通知横幅权限",
                    if (CourseReminderNotifications.needsBannerConfirmation()) {
                        "须在系统设置中同时开启横幅通知和实时通知"
                    } else {
                        "允许课程实时通知显示横幅"
                    },
                    if (channelAllowed && CourseReminderNotifications.needsBannerConfirmation()) null else channelAllowed
                )
            )
        }

        // 2. 准时提醒权限 (Android 12+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            val canExactAlarm = alarmManager.canScheduleExactAlarms()
            states.add(
                PermissionState(
                    type = PermissionType.EXACT_ALARM,
                    name = "准时提醒权限",
                    description = "确保通知能在精确的时间送达",
                    isGranted = canExactAlarm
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
            val message = try {
                modeLock.withLock {
                    if (enabled) {
                        settingsRepository.setReminderEnabled(true)
                        _reminderEnabled.value = true
                        refreshPermissionStates()
                        reminderScheduler.rescheduleAllReminders()
                        "已开启课程提醒"
                    } else {
                        settingsRepository.setReminderEnabled(false)
                        _reminderEnabled.value = false
                        reminderScheduler.cancelAllReminders()
                        refreshPermissionStates()
                        "已关闭课程提醒"
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("ReminderSettings", "切换课程提醒失败", error)
                "更新课程提醒失败，请重试"
            }
            showMessage(message)
        }
    }

    /**
     * 更新提前提醒分钟数
     */
    fun updateDefaultReminderMinutes(minutes: Int) {
        viewModelScope.launch {
            try {
                modeLock.withLock {
                    val safeMinutes = minutes.coerceAtLeast(0)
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

    /** 显示提醒测试对话框 */
    fun showReminderTestDialog() {
        _showReminderTestDialog.value = true
    }

    /** 隐藏提醒测试对话框 */
    fun hideReminderTestDialog() {
        _showReminderTestDialog.value = false
    }

    // ==================== 提醒测试功能 ====================

    /**
     * 测试立即提醒（5秒后触发）
     */
    fun testImmediateReminder() {
        viewModelScope.launch {
            scheduleTestKind(
                kind = CourseReminderKind.START,
                requireTwoCourses = false,
                successMessage = "立即提醒测试成功，5秒后收到通知",
                failMessage = "立即提醒测试失败"
            )
        }
    }

    /**
     * 测试下节课提醒（5秒后触发）
     */
    fun testNextClassReminder() {
        viewModelScope.launch {
            scheduleTestKind(
                kind = CourseReminderKind.NEXT,
                requireTwoCourses = true,
                successMessage = "下节课提醒测试成功，5秒后收到通知",
                failMessage = "下节课提醒测试失败"
            )
        }
    }

    /**
     * 测试上课提醒（5秒后触发）
     */
    fun testCourseStartReminder() {
        viewModelScope.launch {
            scheduleTestKind(
                kind = CourseReminderKind.START,
                requireTwoCourses = false,
                successMessage = "上课提醒测试成功，5秒后收到通知",
                failMessage = "上课提醒测试失败"
            )
        }
    }

    /**
     * 测试下课提醒（5秒后触发）
     */
    fun testCourseEndReminder() {
        viewModelScope.launch {
            scheduleTestKind(
                kind = CourseReminderKind.END,
                requireTwoCourses = false,
                successMessage = "下课提醒测试成功，5秒后收到通知",
                failMessage = "下课提醒测试失败"
            )
        }
    }

    private suspend fun scheduleTestKind(
        kind: CourseReminderKind,
        requireTwoCourses: Boolean,
        successMessage: String,
        failMessage: String
    ) {
        try {
            val currentSchedule = scheduleRepository.getCurrentSchedule()
            if (currentSchedule == null) {
                showMessage("未找到当前课表，请先导入课表")
                return
            }
            val courses = courseRepository.getAllCoursesBySchedule(currentSchedule.id).first()
            if (courses.isEmpty()) {
                showMessage("当前课表没有课程")
                return
            }
            if (requireTwoCourses && courses.size < 2) {
                showMessage("至少需要2门课程才能测试下节课提醒")
                return
            }
            val targetCourse = if (requireTwoCourses) courses[1] else courses[0]
            val triggerTime = System.currentTimeMillis() + 5000
            val success = reminderScheduler.scheduleTestNotification(
                courseId = targetCourse.id,
                kind = kind,
                triggerTime = triggerTime
            )
            showMessage(if (success) successMessage else failMessage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showMessage("测试失败: ${e.message}")
        }
    }

    /**
     * 测试所有提醒功能（逐个执行）
     */
    fun testAllReminders() {
        viewModelScope.launch {
            try {
                showMessage("开始测试所有提醒功能...")
                delay(1000)
                testImmediateReminder()
                delay(2000)
                testNextClassReminder()
                delay(2000)
                testCourseStartReminder()
                delay(2000)
                testCourseEndReminder()
                delay(2000)
                showMessage("所有提醒测试完成")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage("批量测试失败: ${e.message}")
            }
        }
    }

    /**
     * 运行提醒诊断，结果复制到剪贴板
     */
    fun runReminderDiagnostic() {
        viewModelScope.launch {
            try {
                val results = ReminderDiagnostic.runDiagnostic(context)
                val summary = ReminderDiagnostic.getDiagnosticSummary(results)
                // 构建诊断报告
                val report = StringBuilder()
                report.appendLine(summary)
                report.appendLine()
                results.forEach { result ->
                    val statusIcon = if (result.status) "OK" else "FAIL"
                    report.appendLine("[$statusIcon] ${result.item}")
                    report.appendLine("   ${result.description}")
                    if (result.suggestion.isNotEmpty()) {
                        report.appendLine("   建议：${result.suggestion}")
                    }
                    report.appendLine()
                }
                // 复制到剪贴板
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val clip = android.content.ClipData.newPlainText("提醒诊断报告", report.toString())
                clipboard.setPrimaryClip(clip)
                showMessage("$summary\n详细报告已复制到剪贴板")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showMessage("诊断失败: ${e.message}")
            }
        }
    }
}
