package com.wind.ggbond.classtime.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.domain.notification.CourseNotificationTestContentBuilder
import com.wind.ggbond.classtime.domain.notification.CourseReminderKind
import com.wind.ggbond.classtime.receiver.CourseReminderReceiver
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface DebugReminderTestEntryPoint {
    fun courseDatabase(): CourseDatabase
    fun settingsRepository(): SettingsRepository
    fun notificationRenderer(): AndroidNotificationRenderer
    fun reminderAlarmManager(): ReminderAlarmManager
    fun courseRepository(): CourseRepository
    fun scheduleRepository(): ScheduleRepository
}

/**
 * 仅 Debug 构建打包的课程提醒测试调度与广播分发桥接层。
 */
internal object ReminderTestBridge {
    internal const val ACTION_TEST = BuildConfig.APPLICATION_ID + ".REMINDER_TEST"
    private const val TEST_URI_SCHEME = "classtime-notification"
    private const val TEST_URI_AUTHORITY = "test"

    internal data class TestNotificationPayload(
        val courseId: Long,
        val kind: CourseReminderKind,
    )

    fun isTestAction(action: String): Boolean = action == ACTION_TEST

    fun scheduleTestNotification(
        context: Context,
        courseId: Long,
        kind: CourseReminderKind = CourseReminderKind.START,
        triggerTime: Long,
    ): Boolean {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            DebugReminderTestEntryPoint::class.java,
        )
        val intent = Intent(context, CourseReminderReceiver::class.java).apply {
            action = ACTION_TEST
            data = buildTestNotificationUri(courseId, kind, triggerTime)
        }
        val code = ReminderAlarmManager.generateTestRequestCode(courseId, kind, triggerTime)
        return entryPoint.reminderAlarmManager().setAlarm(code, intent, triggerTime)
    }

    suspend fun handleTestBroadcast(context: Context, intent: Intent) {
        val payload = parseTestNotificationUri(intent.data) ?: return
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            DebugReminderTestEntryPoint::class.java,
        )
        val policy = entryPoint.settingsRepository().getCourseNotificationPolicy()
        if (!policy.enabled) return
        val course = entryPoint.courseDatabase().courseDao().getCourseById(payload.courseId) ?: return
        val renderer = entryPoint.notificationRenderer()
        val capabilities = renderer.capabilities(policy)
        val now = System.currentTimeMillis()
        val content = CourseNotificationTestContentBuilder.buildTestContent(
            course = course,
            kind = payload.kind,
            nowMillis = now,
            liveActive = capabilities.liveSupported,
        )
        if (capabilities.liveSupported) {
            renderer.renderLive(content, now)
        } else {
            renderer.renderOneShot(content, policy)
        }
    }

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
