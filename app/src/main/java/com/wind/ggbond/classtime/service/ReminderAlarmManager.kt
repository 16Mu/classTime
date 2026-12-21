package com.wind.ggbond.classtime.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.wind.ggbond.classtime.domain.notification.CourseReminderKind
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderAlarmManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    companion object {
        private const val TAG = "ReminderAlarmManager"

        fun generateTestRequestCode(
            courseId: Long,
            kind: CourseReminderKind = CourseReminderKind.START,
            triggerTime: Long = 0L,
        ): Int = "test|$courseId|${kind.name}|$triggerTime".hashCode() and 0x7FFFFFFF
    }

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun createPendingIntent(requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun setAlarmWithFallback(triggerTime: Long, pendingIntent: PendingIntent): Boolean {
        return try {
            ReminderAlarmSchedulingPolicy.schedule(
                canScheduleExact = { ReminderAlarmSchedulingPolicy.canScheduleExact(alarmManager) },
                exact = { setExactAlarm(triggerTime, pendingIntent) },
                inexactAllowWhileIdle = { setInexactAlarm(triggerTime, pendingIntent) },
                inexact = { alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent) },
            )
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "设置定时触发失败", e)
            false
        }
    }

    fun setAlarm(requestCode: Int, intent: Intent, triggerTime: Long): Boolean {
        return setAlarmWithFallback(triggerTime, createPendingIntent(requestCode, intent))
    }

    private fun setExactAlarm(triggerTime: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi)
        } else {
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pi)
        }
    }

    private fun setInexactAlarm(triggerTime: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerTime, pi)
        }
    }
}
