package com.wind.ggbond.classtime.ui.screen.settings

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.edit
import com.wind.ggbond.classtime.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.service.contract.IDataExporter
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.util.BackgroundPermissionHelper
import com.wind.ggbond.classtime.util.ReminderDiagnostic
import com.wind.ggbond.classtime.widget.WidgetRefreshHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.wind.ggbond.classtime.util.AppLogger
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
        private val OS_LABELS = mapOf(
            "coloros" to "ColorOS (OPPO / realme)", "hyperos" to "HyperOS / MIUI (小米)",
            "miui" to "MIUI (小米)", "harmonyos" to "HarmonyOS (华为)",
            "originos" to "OriginOS / FuntouchOS (vivo)", "oneui" to "OneUI (三星)", "flyme" to "Flyme (魅族)"
        )
        private val SETTING_NAMES = mapOf(
            "coloros" to "允许横幅通知", "hyperos" to "悬浮通知/横幅通知",
            "miui" to "悬浮通知/横幅通知", "harmonyos" to "横幅通知",
            "originos" to "悬浮通知/横幅通知", "oneui" to "简要弹出通知/浮动通知",
            "flyme" to "悬浮通知通知"
        )
    }

    private fun <T> settingFlow(initial: T) = MutableStateFlow(initial)
    private inline fun <T> settingUpdate(flow: MutableStateFlow<T>, value: T, crossinline setter: suspend (T) -> Unit) {
        viewModelScope.launch { setter(value); flow.value = value }
    }

    val reminderEnabled = settingFlow(false); val defaultReminderMinutes = settingFlow(10)
    val showClearDataDialog = settingFlow(false); val compactModeEnabled = settingFlow(false)
    val headsUpNotificationEnabled = settingFlow(true); val showWeekendEnabled = settingFlow(true)
    val backgroundStatus = settingFlow(BackgroundPermissionHelper.checkBackgroundStatus(context))
    val disclaimerAccepted = settingFlow<Boolean?>(null); val onboardingCompleted = settingFlow<Boolean?>(null)
    val exportResult = settingFlow<IDataExporter.ExportResult?>(null)
    val showNotificationPermissionDialog = settingFlow(false)
    val showDisclaimerDialog = settingFlow(false)
    val showReminderTestDialog = settingFlow(false)

    init {
        loadSettings()
        observeSetting(settingsRepository::observeCompactModeEnabled, compactModeEnabled)
        observeSetting(settingsRepository::observeShowWeekendEnabled, showWeekendEnabled)
    }

    private fun <T> observeSetting(observer: () -> kotlinx.coroutines.flow.Flow<T>, flow: MutableStateFlow<T>) {
        viewModelScope.launch { observer().distinctUntilChanged().collect { flow.value = it } }
    }


    private fun loadSettings() {
        viewModelScope.launch {
            reminderEnabled.value = settingsRepository.isReminderEnabled()
            defaultReminderMinutes.value = settingsRepository.getDefaultReminderMinutes()
            compactModeEnabled.value = settingsRepository.isCompactModeEnabled()
            val headsUp = settingsRepository.isHeadsUpNotificationEnabled()
            headsUpNotificationEnabled.value = headsUp
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean("heads_up_notification_enabled", headsUp).apply()
            disclaimerAccepted.value = settingsRepository.isDisclaimerAccepted()
            onboardingCompleted.value = settingsRepository.isOnboardingCompleted()
            showWeekendEnabled.value = settingsRepository.isShowWeekendEnabled()
        }
    }

    fun updateReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { applyReminderEnabledChange(enabled) }
        if (enabled) viewModelScope.launch {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) showNotificationPermissionDialog.value = true
        }
    }

    fun hideNotificationPermissionDialog() { showNotificationPermissionDialog.value = false }
    private suspend fun applyReminderEnabledChange(enabled: Boolean) {
        settingsRepository.setReminderEnabled(enabled); reminderEnabled.value = enabled
        val schedule = scheduleRepository.getCurrentSchedule() ?: return
        if (enabled) try {
            val minutes = settingsRepository.getDefaultReminderMinutes()
            val count = courseRepository.enableAllCoursesReminder(schedule.id, minutes)
            reminderScheduler.scheduleAllCourseReminders(schedule.id)
            toast("已为 $count 门课程开启提醒")
        } catch (e: Exception) { toast("开启课程提醒失败：${e.message}") }
        else try {
            val count = courseRepository.disableAllCoursesReminder(schedule.id)
            reminderScheduler.cancelAllCourseReminders(schedule.id)
            toast("已关闭所有课程提醒")
        } catch (e: Exception) { toast("关闭课程提醒失败：${e.message}") }
    }

    fun updateDefaultReminderMinutes(minutes: Int) { settingUpdate(defaultReminderMinutes, minutes) { settingsRepository.setDefaultReminderMinutes(it) } }
    fun updateHeadsUpNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setHeadsUpNotificationEnabled(enabled)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean("heads_up_notification_enabled", enabled).apply()
            headsUpNotificationEnabled.value = enabled
        }
    }

    suspend fun isHeadsUpNotificationEnabled(): Boolean = settingsRepository.isHeadsUpNotificationEnabled()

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
                // 先撤销提醒，再清空数据，避免清空过程中仍有闹钟触发
                reminderScheduler.cancelAllReminders()
                // 删除全部课表；课程、调课记录、考试、提醒由外键级联删除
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
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "清除所有数据失败", e)
                toast("清除失败：${e.message ?: "未知错误"}")
            }
        }
    }

    fun updateCompactModeEnabled(enabled: Boolean) { settingUpdate(compactModeEnabled, enabled) { settingsRepository.setCompactModeEnabled(it) } }
    fun updateShowWeekendEnabled(enabled: Boolean) { settingUpdate(showWeekendEnabled, enabled) { settingsRepository.setShowWeekendEnabled(it) } }

    private fun hasNotificationPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else NotificationManagerCompat.from(context).areNotificationsEnabled()

    private val phoneBrand: String get() = Build.MANUFACTURER.lowercase()

    private val osName: String get() {
        val display = Build.DISPLAY.lowercase(); val brand = phoneBrand
        return when {
            display.contains("coloros") -> "coloros"; display.contains("hyperos") -> "hyperos"
            display.contains("miui") -> "miui"; display.contains("harmony") -> "harmonyos"
            display.contains("originos") -> "originos"; display.contains("flyme") -> "flyme"
            display.contains("oneui") || display.contains("one ui") -> "oneui"
            brand.contains("oppo") || brand.contains("realme") -> "coloros"
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> "hyperos"
            brand.contains("huawei") || brand.contains("honor") -> "harmonyos"
            brand.contains("vivo") || brand.contains("iqoo") -> "originos"
            brand.contains("samsung") -> "oneui"; else -> "android"
        }
    }

    fun sendHeadsUpNotificationTest() {
        viewModelScope.launch {
            try {
                if (!hasNotificationPermission()) { toast("未授予通知权限"); return@launch }
                sendUnifiedNotification()
            } catch (e: Exception) { toast("发送失败: ${e.message}") }
        }
    }

    private fun sendUnifiedNotification() {
        val os = osName; val osLabel = OS_LABELS[os] ?: "原生 Android"
        val settingName = SETTING_NAMES[os] ?: "悬浮通知/横幅通知"

        android.app.AlertDialog.Builder(context).setTitle("开启悬浮通知")
            .setMessage(buildString {
                append("要让通知从屏幕顶部弹出，需要开启系统权限。\n\n检测到系统：$osLabel\n\n")
                append("开启方法：\n1. 点击「前往设置」按钮，打开本应用的通知设置\n")
                append("2. 在通知设置中开启「$settingName」\n3. 返回应用，点击「发送测试通知」\n\n")
                append("开启后，通知将以横幅形式从顶部弹出。")
            }).setPositiveButton("前往设置") { _, _ -> openNotificationSettings() }
            .setNegativeButton("发送测试通知") { _, _ -> sendNormalNotification() }
            .setNeutralButton("取消", null).show()
    }

    fun refreshBackgroundStatus() { backgroundStatus.value = BackgroundPermissionHelper.checkBackgroundStatus(context) }
    fun requestExactAlarmPermission(activity: android.app.Activity, requestCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BackgroundPermissionHelper.requestExactAlarmPermission(activity, requestCode)
    }
    fun requestBatteryOptimizationWhitelist(activity: android.app.Activity, requestCode: Int) {
        BackgroundPermissionHelper.requestBatteryOptimizationWhitelist(activity, requestCode)
    }
    fun openBatteryOptimizationSettings() { BackgroundPermissionHelper.openBatteryOptimizationSettings(context) }


    fun openNotificationSettings() {
        try {
            val intent = Intent().apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    action = Settings.ACTION_APP_NOTIFICATION_SETTINGS; putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                } else { action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS; data = Uri.fromParts("package", context.packageName, null) }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent); toast("请在通知设置中开启「悬浮通知」或「横幅」")
        } catch (_: Exception) { toast("无法打开设置页面，请手动前往：系统设置 > 通知") }
    }

    fun sendTestNotification() {
        viewModelScope.launch {
            try {
                if (!hasNotificationPermission()) { toast("未授予通知权限，请先授予通知权限"); return@launch }
                if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) { toast("通知已被禁用，请在系统设置中开启"); return@launch }
                sendTestNotificationInternal()
            } catch (e: Exception) { toast("发送测试通知失败：${e.message}") }
        }
    }

    private fun sendTestNotificationInternal() {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "course_reminder"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (notificationManager.getNotificationChannel(channelId) == null) {
                notificationManager.createNotificationChannel(NotificationChannel(channelId, context.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.reminder_channel_description); enableVibration(true)
                    vibrationPattern = longArrayOf(0, 250, 250, 250); enableLights(true); lightColor = android.graphics.Color.BLUE
                    setSound(Settings.System.DEFAULT_NOTIFICATION_URI, AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
                })
            }
            if (notificationManager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE) { toast("通知渠道已被禁用，请在系统设置中开启"); return }
        }

        val intent = Intent(context, com.wind.ggbond.classtime.MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK }
        val pendingIntent = PendingIntent.getActivity(context, System.currentTimeMillis().toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val headsUpEnabled = try { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("heads_up_notification_enabled", true) } catch (_: Exception) { true }
        val fullScreenIntent = if (headsUpEnabled) PendingIntent.getActivity(context, System.currentTimeMillis().toInt() + 10000, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) else null

        val builder = NotificationCompat.Builder(context, channelId).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("测试课程：高等数学").setContentText("地点：A101 | 张老师")
            .setStyle(NotificationCompat.BigTextStyle().bigText("上课地点：A101\n任课教师：张老师\n时间：周一 第1-2节\n\n这是一条测试通知"))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setContentIntent(pendingIntent).setAutoCancel(true).setDefaults(NotificationCompat.DEFAULT_ALL)

        if (headsUpEnabled && fullScreenIntent != null) builder.setFullScreenIntent(fullScreenIntent, true).setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_MESSAGE).setShowWhen(true).setWhen(System.currentTimeMillis())

        try {
            notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
            toast("测试通知已发送 | 弹窗：${if (headsUpEnabled) "开" else "关"}")
        } catch (_: SecurityException) { toast("发送通知失败：缺少通知权限") } catch (e: Exception) { toast("发送通知失败：${e.message}") }
    }

    private fun sendNormalNotification() { sendTestNotificationInternal() }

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

    fun showReminderTestDialog() { showReminderTestDialog.value = true }
    fun hideReminderTestDialog() { showReminderTestDialog.value = false }

    private suspend fun testReminderCore(isNextCourse: Boolean, label: String): Boolean {
        val schedule = scheduleRepository.getCurrentSchedule() ?: run { toast("未找到当前课表"); return false }
        val courses = courseRepository.getAllCoursesBySchedule(schedule.id).first()
        if (courses.isEmpty()) { toast("当前课表没有课程"); return false }
        val target = if (isNextCourse && courses.size >= 2) courses[1] else courses[0]
        return reminderScheduler.scheduleTestAlarm(target.id, 1, System.currentTimeMillis() + 5000, isNextCourse, target.courseName, false)
    }

    private suspend fun testReminderAndToast(action: suspend () -> Boolean, successMsg: String, failMsg: String) {
        toast(if (action()) successMsg else failMsg)
    }

    fun testImmediateReminder() { viewModelScope.launch { testReminderAndToast({ testReminderCore(false, "立即") }, "立即提醒测试成功，5秒后收到通知", "立即提醒测试失败") } }
    fun testNextClassReminder() {
        viewModelScope.launch {
            val schedule = scheduleRepository.getCurrentSchedule() ?: run { toast("未找到当前课表"); return@launch }
            if (courseRepository.getAllCoursesBySchedule(schedule.id).first().size < 2) { toast("至少需要2门课程才能测试下节课提醒"); return@launch }
            testReminderAndToast({ testReminderCore(true, "下节") }, "下节课提醒测试成功，5秒后收到通知", "下节课提醒测试失败")
        }
    }
    fun testCourseStartReminder() { viewModelScope.launch { testReminderAndToast({ testReminderCore(false, "上课") }, "上课提醒测试成功，5秒后收到通知", "上课提醒测试失败") } }
    fun testCourseEndReminder() {
        viewModelScope.launch {
            try {
                val schedule = scheduleRepository.getCurrentSchedule() ?: run { toast("未找到当前课表"); return@launch }
                val courses = courseRepository.getAllCoursesBySchedule(schedule.id).first()
                if (courses.isEmpty()) { toast("当前课表没有课程"); return@launch }
                val target = courses[0]
                val success = reminderScheduler.scheduleTestAlarm(target.id, 1, System.currentTimeMillis() + 5000, false, "", false, true)
                toast(if (success) "下课提醒测试成功，5秒后收到通知" else "下课提醒测试失败")
            } catch (e: Exception) { toast("下课提醒测试失败: ${e.message}") }
        }
    }

    fun testAllReminders() {
        viewModelScope.launch {
            try {
                toast("开始测试所有提醒功能...")
                kotlinx.coroutines.delay(1000); testImmediateReminder()
                kotlinx.coroutines.delay(2000); testNextClassReminder()
                kotlinx.coroutines.delay(2000); testCourseStartReminder()
                kotlinx.coroutines.delay(2000); toast("所有提醒测试完成")
            } catch (e: Exception) { toast("批量测试失败: ${e.message}") }
        }
    }

    fun runReminderDiagnostic() {
        viewModelScope.launch {
            try {
                val results = ReminderDiagnostic.runDiagnostic(context)
                val summary = ReminderDiagnostic.getDiagnosticSummary(results)
                val report = buildString {
                    appendLine("🔍 $summary").appendLine()
                    results.forEach { r ->
                        appendLine("${if (r.status) "✅" else "❌"} ${r.item}").appendLine("   ${r.description}")
                        if (r.suggestion.isNotEmpty()) appendLine("   💡 建议：${r.suggestion}")
                        appendLine()
                    }
                    appendLine(if (ReminderDiagnostic.hasCriticalIssues(results)) "⚠️ 发现严重问题" else "✅ 未发现严重问题")
                }
                toast(summary)
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("提醒诊断报告", report))
                toast("详细报告已复制到剪贴板")
            } catch (e: Exception) { toast("诊断失败: ${e.message}") }
        }
    }


    private fun toast(msg: String) { viewModelScope.launch { _messageEvent.emit(msg) } }
}
