package com.wind.ggbond.classtime.service

import android.app.AlarmManager
import android.os.Build

/** 课程闹钟和测试闹钟共用的精确闹钟权限策略。 */
internal object ReminderAlarmSchedulingPolicy {
    fun canScheduleExact(alarmManager: AlarmManager, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun schedule(
        canScheduleExact: () -> Boolean,
        exact: () -> Unit,
        inexactAllowWhileIdle: () -> Unit,
        inexact: () -> Unit
    ) {
        val exactAllowed = try {
            canScheduleExact()
        } catch (_: SecurityException) {
            false
        }

        if (exactAllowed) {
            try {
                exact()
                return
            } catch (_: SecurityException) {
                // 许可可能在检查与设闹之间被系统撤销。
            }
        }

        try {
            inexactAllowWhileIdle()
        } catch (_: SecurityException) {
            inexact()
        }
    }
}
