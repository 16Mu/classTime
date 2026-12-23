package com.wind.ggbond.classtime.service.contract

interface IAlarmScheduler {
    suspend fun rescheduleAllReminders()
    suspend fun cancelAllReminders()
    suspend fun clearDismissedLive() {}
}
