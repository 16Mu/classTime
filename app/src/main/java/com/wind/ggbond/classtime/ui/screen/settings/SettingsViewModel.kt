package com.wind.ggbond.classtime.ui.screen.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.service.contract.IDataExporter
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.BackgroundPermissionHelper
import com.wind.ggbond.classtime.widget.WidgetRefreshHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val courseRepository: CourseRepository,
    private val scheduleRepository: ScheduleRepository,
    private val settingsRepository: SettingsRepository,
    private val classTimeRepository: ClassTimeRepository,
    private val exportService: IDataExporter,
    private val reminderScheduler: IAlarmScheduler,
    private val shiguangSessions: com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore,
    private val shiguangScheduler: com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler,
    private val shiguangPreferences: com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences
) : ViewModel() {

    private val _messageEvent = MutableSharedFlow<String>()
    val messageEvent = _messageEvent.asSharedFlow()

    companion object {
        private const val TAG = "SettingsVM"
        private const val PREFS_NAME = "app_settings"
    }

    private fun <T> settingFlow(initial: T) = MutableStateFlow(initial)
    private inline fun <T> settingUpdate(flow: MutableStateFlow<T>, value: T, crossinline setter: suspend (T) -> Unit) {
        viewModelScope.launch { setter(value); flow.value = value }
    }

    val reminderEnabled = settingFlow(false)
    val defaultReminderMinutes = settingFlow(10)
    val headsUpNotificationEnabled = settingFlow(true)
    val showClearDataDialog = settingFlow(false)
    val compactModeEnabled = settingFlow(false)
    val showWeekendEnabled = settingFlow(true)
    val backgroundStatus = settingFlow(BackgroundPermissionHelper.checkBackgroundStatus(context))
    val disclaimerAccepted = settingFlow<Boolean?>(null)
    val onboardingCompleted = settingFlow<Boolean?>(null)
    val exportResult = settingFlow<IDataExporter.ExportResult?>(null)
    val showNotificationPermissionDialog = settingFlow(false)
    val showDisclaimerDialog = settingFlow(false)

    init {
        loadSettings()
        observeSetting(settingsRepository::observeCompactModeEnabled, compactModeEnabled)
        observeSetting(settingsRepository::observeShowWeekendEnabled, showWeekendEnabled)
        observeSetting(settingsRepository::observeReminderEnabled, reminderEnabled)
        observeSetting(settingsRepository::observeDefaultReminderMinutes, defaultReminderMinutes)
        observeSetting(settingsRepository::observeHeadsUpNotificationEnabled, headsUpNotificationEnabled)
    }

    private fun <T> observeSetting(observer: () -> kotlinx.coroutines.flow.Flow<T>, flow: MutableStateFlow<T>) {
        viewModelScope.launch { observer().distinctUntilChanged().collect { flow.value = it } }
    }

    private fun loadSettings() {
        viewModelScope.launch {
            reminderEnabled.value = settingsRepository.isReminderEnabled()
            defaultReminderMinutes.value = settingsRepository.getDefaultReminderMinutes()
            headsUpNotificationEnabled.value = settingsRepository.isHeadsUpNotificationEnabled()
            compactModeEnabled.value = settingsRepository.isCompactModeEnabled()
            disclaimerAccepted.value = settingsRepository.isDisclaimerAccepted()
            onboardingCompleted.value = settingsRepository.isOnboardingCompleted()
            showWeekendEnabled.value = settingsRepository.isShowWeekendEnabled()
        }
    }

    fun updateReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { applyReminderEnabledChange(enabled) }
        if (enabled) viewModelScope.launch {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                showNotificationPermissionDialog.value = true
            }
        }
    }

    fun hideNotificationPermissionDialog() {
        showNotificationPermissionDialog.value = false
    }

    private suspend fun applyReminderEnabledChange(enabled: Boolean) {
        try {
            settingsRepository.setReminderEnabled(enabled)
            reminderEnabled.value = enabled
            if (enabled) {
                reminderScheduler.rescheduleAllReminders()
                toast("已开启课程提醒")
            } else {
                reminderScheduler.cancelAllReminders()
                toast("已关闭课程提醒")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast(if (enabled) "开启课程提醒失败：${e.message}" else "关闭课程提醒失败：${e.message}")
        }
    }

    fun updateDefaultReminderMinutes(minutes: Int) {
        viewModelScope.launch {
            val safeMinutes = minutes.coerceAtLeast(0)
            settingsRepository.setDefaultReminderMinutes(safeMinutes)
            defaultReminderMinutes.value = safeMinutes
            if (reminderEnabled.value) {
                reminderScheduler.rescheduleAllReminders()
            }
        }
    }

    fun updateHeadsUpNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHeadsUpNotificationEnabled(enabled)
            headsUpNotificationEnabled.value = enabled
            if (reminderEnabled.value) {
                reminderScheduler.rescheduleAllReminders()
            }
        }
    }

    fun exportSchedule(format: IDataExporter.ExportFormat) {
        viewModelScope.launch {
            val schedule = scheduleRepository.getCurrentSchedule() ?: return@launch toast("未找到当前课表")
            exportResult.value = exportService.export(schedule.id, format)
        }
    }

    fun shareExportedFile(format: IDataExporter.ExportFormat) {
        viewModelScope.launch {
            val schedule = scheduleRepository.getCurrentSchedule() ?: return@launch toast("未找到当前课表")
            val result = exportService.export(schedule.id, format, toDownloads = false)
            val uri = result.fileUri
            if (uri != null) exportService.shareFile(uri) else toast(result.errorMessage ?: "无法分享当前课表")
        }
    }

    fun clearExportResult() { exportResult.value = null }
    fun shareFile(uri: android.net.Uri) { exportService.shareFile(uri) }

    fun showClearDataDialog() { showClearDataDialog.value = true }
    fun hideClearDataDialog() { showClearDataDialog.value = false }

    fun clearAllData() {
        viewModelScope.launch {
            try {
                // 先撤销提醒，再清空数据，避免清空过程中仍有定时触发
                reminderScheduler.cancelAllReminders()
                // 删除全部课表；课程、调课记录、考试由外键级联删除
                scheduleRepository.deleteAllSchedules()
                // class_times 没有外键，不会随课表删除；各课表的 timetable-<id> 配置也会残留，
                // 导致下次启动因 default 已存在而不再生成默认作息，用户看到的仍是旧作息。
                classTimeRepository.deleteAllConfigs()
                // 拾光绑定（含加密保存的教务账号）与自动同步任务不属于课表数据，需要单独清除。
                runCatching { shiguangSessions.clear() }
                    .onFailure { AppLogger.w(TAG, "清除拾光会话失败：${it.message}") }
                runCatching { shiguangScheduler.cancelAll() }
                    .onFailure { AppLogger.w(TAG, "取消自动同步任务失败：${it.message}") }
                runCatching { shiguangPreferences.setEnabled(false) }
                    .onFailure { AppLogger.w(TAG, "关闭自动同步失败：${it.message}") }
                // 重置应用设置（DataStore 中同时保存提醒、显示、主题与引导状态）
                DataStoreManager.getSettingsDataStore(context).edit { it.clear() }
                DataStoreManager.getClassTimeDataStore(context).edit { it.clear() }
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
                context.getSharedPreferences("course_notification_runtime", Context.MODE_PRIVATE).edit().clear().apply()
                context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE).edit().clear().apply()
                context.getSharedPreferences("shiguang_auto_sync", Context.MODE_PRIVATE).edit().clear().apply()
                context.getSharedPreferences("widget_clock", Context.MODE_PRIVATE).edit().clear().apply()
                runCatching { com.wind.ggbond.classtime.widget.preferences.WidgetPreferencesManager.clear(context) }
                    .onFailure { AppLogger.w(TAG, "清除小组件偏好失败：${it.message}") }
                // WebView 登录态保存在系统默认库及各学校独立 Profile 中，一并清理避免残留登录状态。
                runCatching { com.wind.ggbond.classtime.service.shiguang.ShiguangWebSessionIsolation.clearAll(context) }
                    .onFailure { AppLogger.w(TAG, "清除 WebView 会话数据失败：${it.message}") }

                reminderEnabled.value = false
                defaultReminderMinutes.value = 10
                compactModeEnabled.value = false
                showWeekendEnabled.value = true
                headsUpNotificationEnabled.value = true
                disclaimerAccepted.value = false
                onboardingCompleted.value = false

                WidgetRefreshHelper.refreshAllWidgets(context)
                toast("所有课程、学期和设置已清除")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "清除所有数据失败", e)
                toast("清除失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun updateCompactModeEnabled(enabled: Boolean) { settingUpdate(compactModeEnabled, enabled) { settingsRepository.setCompactModeEnabled(it) } }
    fun updateShowWeekendEnabled(enabled: Boolean) { settingUpdate(showWeekendEnabled, enabled) { settingsRepository.setShowWeekendEnabled(it) } }

    fun refreshBackgroundStatus() { backgroundStatus.value = BackgroundPermissionHelper.checkBackgroundStatus(context) }
    fun requestExactAlarmPermission(activity: android.app.Activity, requestCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BackgroundPermissionHelper.requestExactAlarmPermission(activity, requestCode)
    }
    fun requestBatteryOptimizationWhitelist(activity: android.app.Activity, requestCode: Int) {
        BackgroundPermissionHelper.requestBatteryOptimizationWhitelist(activity, requestCode)
    }
    fun openBatteryOptimizationSettings() { BackgroundPermissionHelper.openBatteryOptimizationSettings(context) }

    fun copyToClipboard(text: String, label: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
        toast("$label 已复制到剪贴板")
    }

    fun showDisclaimerDialog() { showDisclaimerDialog.value = true }
    fun hideDisclaimerDialog() { showDisclaimerDialog.value = false }
    fun acceptDisclaimer() { disclaimerAccepted.value = true; viewModelScope.launch { settingsRepository.setDisclaimerAccepted(true) } }
    fun markOnboardingCompleted() { settingUpdate(onboardingCompleted, true) { settingsRepository.setOnboardingCompleted(true) } }

    fun updateAllCoursesColor() {
        viewModelScope.launch {
            try {
                val s = scheduleRepository.getCurrentSchedule() ?: run { toast("未找到当前课表"); return@launch }
                toast("已更新 ${courseRepository.updateCoursesColor(s.id)} 门课程的颜色")
            } catch (e: Exception) { toast("更新失败: ${e.message}") }
        }
    }

    private fun toast(msg: String) { viewModelScope.launch { _messageEvent.emit(msg) } }
}
