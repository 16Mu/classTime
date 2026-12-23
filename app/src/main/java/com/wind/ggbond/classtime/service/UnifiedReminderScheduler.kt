package com.wind.ggbond.classtime.service

import com.wind.ggbond.classtime.domain.notification.NotificationCoordinator
import com.wind.ggbond.classtime.domain.notification.NotificationIdentity
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UnifiedReminderScheduler @Inject constructor(
    private val coordinator: NotificationCoordinator,
) : IAlarmScheduler {

    override suspend fun rescheduleAllReminders() {
        coordinator.syncAll()
    }

    override suspend fun cancelAllReminders() {
        coordinator.cancelAll()
    }

    override suspend fun clearDismissedLive() {
        coordinator.clearDismissedLive()
    }

    internal suspend fun deliver(triggerAtMillis: Long, generation: Long) {
        coordinator.deliver(triggerAtMillis, generation)
    }

    internal suspend fun dismissLive(
        identity: NotificationIdentity,
        expiresAtMillis: Long,
        dedupKey: String?,
    ) {
        coordinator.dismissLive(
            identity = identity,
            expiresAtMillis = expiresAtMillis,
            dedupKey = dedupKey,
        )
    }
}
