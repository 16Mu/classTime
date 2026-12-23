package com.wind.ggbond.classtime.util

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import com.wind.ggbond.classtime.service.CourseReminderNotifications

/**
 * 课程通知诊断工具
 * 用于检查课程通知功能可能存在的问题
 */
object ReminderDiagnostic {

    data class DiagnosticResult(
        val item: String,
        val status: Boolean,
        val description: String,
        val suggestion: String,
    )

    /**
     * 执行完整的通知诊断
     */
    fun runDiagnostic(context: Context): List<DiagnosticResult> {
        return listOf(
            checkNotificationPermission(context),
            checkNotificationChannel(context),
            checkExactTriggerPermission(context),
            checkBatteryOptimization(context),
            checkDozeMode(context),
            checkBackgroundRestriction(context),
        )
    }

    /**
     * 检查通知权限
     */
    private fun checkNotificationPermission(context: Context): DiagnosticResult {
        val hasPermission = NotificationManagerCompat.from(context).areNotificationsEnabled()

        return DiagnosticResult(
            item = "通知权限",
            status = hasPermission,
            description = if (hasPermission) "应用已获得通知权限" else "应用未获得通知权限",
            suggestion = if (hasPermission) "" else "请在系统设置中开启通知权限",
        )
    }

    /**
     * 检查通知渠道状态（横幅渠道、普通渠道与 Android 16+ 实时通知渠道）
     */
    private fun checkNotificationChannel(context: Context): DiagnosticResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return DiagnosticResult(
                item = "通知渠道",
                status = true,
                description = "系统版本低于 Android 8.0，无需通知渠道",
                suggestion = "",
            )
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val headsUpChannel = notificationManager.getNotificationChannel(CourseReminderNotifications.CHANNEL_ID)
        val quietChannel = notificationManager.getNotificationChannel(CourseReminderNotifications.SILENT_CHANNEL_ID)
        val liveChannel = if (Build.VERSION.SDK_INT >= 36) {
            notificationManager.getNotificationChannel(CourseReminderNotifications.LIVE_CHANNEL_ID)
        } else {
            null
        }

        val standardChannels = listOfNotNull(headsUpChannel, quietChannel)
        val allChannels = listOfNotNull(headsUpChannel, quietChannel, liveChannel)

        if (allChannels.isEmpty()) {
            return DiagnosticResult(
                item = "通知渠道",
                status = true,
                description = "尚未触发过课程通知，将在发送通知时自动创建通知渠道",
                suggestion = "",
            )
        }

        val enabledStandard = standardChannels.any { it.importance != NotificationManager.IMPORTANCE_NONE }
        val enabledLive = liveChannel != null && liveChannel.importance >= NotificationManager.IMPORTANCE_HIGH
        val disabledNames = buildList {
            if (headsUpChannel != null && headsUpChannel.importance == NotificationManager.IMPORTANCE_NONE) {
                add("横幅通知渠道")
            }
            if (quietChannel != null && quietChannel.importance == NotificationManager.IMPORTANCE_NONE) {
                add("普通通知渠道")
            }
            if (liveChannel != null && liveChannel.importance < NotificationManager.IMPORTANCE_HIGH) {
                add("实时通知渠道")
            }
        }

        val isHealthy = enabledStandard || enabledLive || (standardChannels.isEmpty() && liveChannel != null && liveChannel.importance != NotificationManager.IMPORTANCE_NONE)
        val description = when {
            !isHealthy -> "已创建的课程通知渠道均被禁用或受限：${disabledNames.joinToString("、")}"
            disabledNames.isNotEmpty() -> "通知渠道可用，但以下渠道受限：${disabledNames.joinToString("、")}"
            else -> "课程通知渠道状态正常"
        }
        val suggestion = if (disabledNames.isEmpty()) {
            ""
        } else {
            "请在系统通知设置中检查并启用对应的课程通知渠道"
        }

        return DiagnosticResult(
            item = "通知渠道",
            status = isHealthy,
            description = description,
            suggestion = suggestion,
        )
    }

    /**
     * 检查准时触发权限
     */
    private fun checkExactTriggerPermission(context: Context): DiagnosticResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return DiagnosticResult(
                item = "准时触发权限",
                status = true,
                description = "系统版本低于 Android 12，无需额外准时触发权限",
                suggestion = "",
            )
        }

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val canScheduleExact = alarmManager.canScheduleExactAlarms()

        return DiagnosticResult(
            item = "准时触发权限",
            status = canScheduleExact,
            description = if (canScheduleExact) {
                "应用已获得准时触发权限，可按时推送课程通知"
            } else {
                "未获得准时触发权限，省电状态下通知可能延迟"
            },
            suggestion = if (canScheduleExact) "" else "请在系统设置中开启准时触发权限以提高通知时效",
        )
    }

    /**
     * 检查电池优化
     */
    private fun checkBatteryOptimization(context: Context): DiagnosticResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return DiagnosticResult(
                item = "电池优化",
                status = true,
                description = "系统版本低于 Android 6.0，无需检查电池优化",
                suggestion = "",
            )
        }

        val powerManager = context.getSystemService(PowerManager::class.java)
        val isIgnoringOptimizations = powerManager.isIgnoringBatteryOptimizations(context.packageName)

        return DiagnosticResult(
            item = "电池优化",
            status = isIgnoringOptimizations,
            description = if (isIgnoringOptimizations) "应用已豁免电池优化" else "应用受到电池优化限制",
            suggestion = if (isIgnoringOptimizations) "" else "请在电池设置中将应用加入白名单",
        )
    }

    /**
     * 检查 Doze 模式
     */
    private fun checkDozeMode(context: Context): DiagnosticResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return DiagnosticResult(
                item = "Doze 模式",
                status = true,
                description = "系统版本低于 Android 6.0，无需检查 Doze 模式",
                suggestion = "",
            )
        }

        val powerManager = context.getSystemService(PowerManager::class.java)
        val isIgnoringOptimizations = powerManager.isIgnoringBatteryOptimizations(context.packageName)

        return DiagnosticResult(
            item = "Doze 模式影响",
            status = isIgnoringOptimizations,
            description = if (isIgnoringOptimizations) "应用可在 Doze 模式下按时唤醒" else "Doze 模式可能延迟后台通知触发",
            suggestion = if (isIgnoringOptimizations) "" else "建议将应用加入电池优化白名单",
        )
    }

    /**
     * 检查后台运行限制
     */
    private fun checkBackgroundRestriction(context: Context): DiagnosticResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return DiagnosticResult(
                item = "后台运行限制",
                status = true,
                description = "系统版本低于 Android 9.0，无需检查后台限制",
                suggestion = "",
            )
        }

        val activityManager = context.getSystemService(android.app.ActivityManager::class.java)
        val isRestricted = activityManager.isBackgroundRestricted

        return DiagnosticResult(
            item = "后台运行限制",
            status = !isRestricted,
            description = if (isRestricted) "系统已限制应用后台运行，可能影响课程通知" else "应用未被系统限制后台运行",
            suggestion = if (isRestricted) "请在系统电池或应用管理中允许应用后台运行" else "",
        )
    }

    /**
     * 获取诊断摘要
     */
    fun getDiagnosticSummary(results: List<DiagnosticResult>): String {
        val passedCount = results.count { it.status }
        val totalCount = results.size

        return "诊断完成：$passedCount/$totalCount 项检查通过"
    }

    /**
     * 检查是否有严重问题
     */
    fun hasCriticalIssues(results: List<DiagnosticResult>): Boolean {
        val criticalItems = listOf("通知权限", "通知渠道")
        return results.any {
            it.item in criticalItems && !it.status
        }
    }
}
