package com.wind.ggbond.classtime.service

import androidx.room.withTransaction
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.domain.notification.CourseNotificationDomainResolver
import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import com.wind.ggbond.classtime.domain.notification.CourseNotificationSources
import com.wind.ggbond.classtime.domain.notification.NotificationCapabilities
import com.wind.ggbond.classtime.domain.notification.NotificationSource
import com.wind.ggbond.classtime.domain.notification.NotificationSourceEvaluation
import com.wind.ggbond.classtime.domain.notification.TimetableSnapshot
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CourseTimetableNotificationSource @Inject constructor(
    private val database: CourseDatabase,
) : NotificationSource {

    override val sourceIds: Set<String> = setOf(
        CourseNotificationSources.REMINDER,
        CourseNotificationSources.LIVE,
    )

    override suspend fun evaluate(
        nowMillis: Long,
        zone: ZoneId,
        policy: CourseNotificationPolicy,
        capabilities: NotificationCapabilities,
    ): List<NotificationSourceEvaluation> {
        val snapshot = database.withTransaction {
            val schedule = database.scheduleDao().getCurrentSchedule() ?: return@withTransaction null
            val courses = database.courseDao().getAllCoursesByScheduleSync(schedule.id)
            val adjustments = database.courseAdjustmentDao().getAdjustmentsByScheduleSync(schedule.id)
            val baseTimes = database.classTimeDao().getClassTimesByConfigSync(schedule.classTimeConfigName)
            TimetableSnapshot(
                schedule = schedule,
                courses = courses,
                adjustments = adjustments,
                baseTimes = baseTimes,
            )
        } ?: return listOf(
            NotificationSourceEvaluation(sourceId = CourseNotificationSources.REMINDER),
            NotificationSourceEvaluation(sourceId = CourseNotificationSources.LIVE),
        )

        return CourseNotificationDomainResolver.evaluate(
            snapshot = snapshot,
            nowMillis = nowMillis,
            zone = zone,
            policy = policy,
            capabilities = capabilities,
        )
    }
}
