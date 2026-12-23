package com.wind.ggbond.classtime.domain.notification

import com.wind.ggbond.classtime.data.local.entity.Course

/**
 * 仅 Debug 构建使用的课程测试通知内容构造器。
 */
internal object CourseNotificationTestContentBuilder {
    private const val ONE_MINUTE_MILLIS = 60_000L
    private const val TEST_LIVE_UPCOMING_LEAD_MILLIS = 5 * ONE_MINUTE_MILLIS
    private const val TEST_LIVE_DURATION_MILLIS = 10 * ONE_MINUTE_MILLIS

    fun buildTestContent(
        course: Course,
        kind: CourseReminderKind,
        nowMillis: Long,
        liveActive: Boolean,
    ): NotificationContent {
        val eventId = "test:${course.id}:${kind.name}"
        if (liveActive) {
            val startMillis = if (kind == CourseReminderKind.END) {
                nowMillis - ONE_MINUTE_MILLIS
            } else {
                nowMillis + TEST_LIVE_UPCOMING_LEAD_MILLIS
            }
            val endMillis = nowMillis + TEST_LIVE_DURATION_MILLIS
            val isUpcoming = nowMillis < startMillis
            return NotificationContent(
                sourceId = CourseNotificationSources.LIVE,
                eventId = eventId,
                title = course.courseName,
                body = CourseNotificationDomainResolver.formatLiveBody(course, isUpcoming),
                status = if (isUpcoming) NotificationStatus.UPCOMING else NotificationStatus.ONGOING,
                startMillis = startMillis,
                endMillis = endMillis,
                countdownTargetMillis = if (isUpcoming) startMillis else endMillis,
                destination = NotificationDestination.CourseDetail(course.id),
                lifecycle = NotificationLifecycle.ONGOING_LIVE,
                dedupKey = null,
            )
        }

        val endMillis = nowMillis + TEST_LIVE_DURATION_MILLIS
        val status = when (kind) {
            CourseReminderKind.START -> NotificationStatus.UPCOMING
            CourseReminderKind.END -> NotificationStatus.ENDING_SOON
            CourseReminderKind.NEXT -> NotificationStatus.NEXT_UP
        }
        return NotificationContent(
            sourceId = CourseNotificationSources.REMINDER,
            eventId = eventId,
            title = CourseNotificationDomainResolver.formatOneShotTitle(course, kind),
            body = CourseNotificationDomainResolver.formatOneShotBody(course),
            status = status,
            startMillis = nowMillis,
            endMillis = endMillis,
            countdownTargetMillis = if (kind == CourseReminderKind.END) endMillis else nowMillis,
            destination = NotificationDestination.CourseDetail(course.id),
            lifecycle = NotificationLifecycle.ONE_SHOT,
            dedupKey = null,
        )
    }
}
