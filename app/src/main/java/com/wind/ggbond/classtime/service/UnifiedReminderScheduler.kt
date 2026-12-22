package com.wind.ggbond.classtime.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.domain.notification.CourseNotificationDomainResolver
import com.wind.ggbond.classtime.domain.notification.CourseReminderKind
import com.wind.ggbond.classtime.domain.notification.NotificationCoordinator
import com.wind.ggbond.classtime.domain.notification.NotificationIdentity
import com.wind.ggbond.classtime.receiver.CourseReminderReceiver
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UnifiedReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CourseDatabase,
    private val settings: SettingsRepository,
    private val coordinator: NotificationCoordinator,
    private val renderer: AndroidNotificationRenderer,
    private val testAlarmManager: ReminderAlarmManager,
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

    override fun scheduleTestNotification(
        courseId: Long,
        kind: CourseReminderKind,
        triggerTime: Long,
    ): Boolean {
        val intent = Intent(context, CourseReminderReceiver::class.java).apply {
            action = CourseReminderReceiver.ACTION_TEST
            data = buildTestNotificationUri(courseId, kind, triggerTime)
        }
        val code = ReminderAlarmManager.generateTestRequestCode(courseId, kind, triggerTime)
        return testAlarmManager.setAlarm(code, intent, triggerTime)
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

    internal suspend fun deliverTest(courseId: Long, kind: CourseReminderKind) {
        val policy = settings.getCourseNotificationPolicy()
        if (!policy.enabled) return
        val course = db.courseDao().getCourseById(courseId) ?: return
        val capabilities = renderer.capabilities(policy)
        val now = System.currentTimeMillis()
        val content = CourseNotificationDomainResolver.buildTestContent(
            course = course,
            kind = kind,
            nowMillis = now,
            liveActive = capabilities.liveSupported,
        )
        if (capabilities.liveSupported) {
            renderer.renderLive(content, now)
        } else {
            renderer.renderOneShot(content, policy)
        }
    }

    internal data class TestNotificationPayload(
        val courseId: Long,
        val kind: CourseReminderKind,
    )

    companion object {
        private const val TEST_URI_SCHEME = "classtime-notification"
        private const val TEST_URI_AUTHORITY = "test"

        internal fun buildTestNotificationUri(
            courseId: Long,
            kind: CourseReminderKind,
            triggerTime: Long,
        ): Uri = Uri.parse("$TEST_URI_SCHEME://$TEST_URI_AUTHORITY/$courseId/${kind.name}/$triggerTime")

        internal fun parseTestNotificationUri(uri: Uri?): TestNotificationPayload? {
            if (uri == null || uri.scheme != TEST_URI_SCHEME || uri.authority != TEST_URI_AUTHORITY) {
                return null
            }
            val segments = uri.pathSegments
            if (segments.size < 2) return null
            val courseId = segments[0].toLongOrNull() ?: return null
            if (courseId <= 0L) return null
            val kind = runCatching { CourseReminderKind.valueOf(segments[1]) }.getOrNull() ?: return null
            return TestNotificationPayload(courseId = courseId, kind = kind)
        }
    }
}
