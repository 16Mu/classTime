package com.wind.ggbond.classtime.service.contract

import com.wind.ggbond.classtime.domain.notification.CourseReminderKind

interface IAlarmScheduler {
    suspend fun rescheduleAllReminders()
    suspend fun cancelAllReminders()
    suspend fun clearDismissedLive() {}
    fun scheduleTestNotification(
        courseId: Long,
        kind: CourseReminderKind = CourseReminderKind.START,
        triggerTime: Long,
    ): Boolean = false
}
