package com.wind.ggbond.classtime.domain.usecase

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.local.entity.Reminder
import java.time.ZoneId

/** 实时通知复用课表的作息、周次和调课规则，只在状态边界唤醒。 */
internal object CourseLiveTimeline {
    data class Entry(val course: Course, val start: Long, val end: Long) {
        val key: String get() = "${course.id}:$start"
        fun countdownTarget(now: Long): Long = if (now < start) start else end
    }

    data class Plan(val current: Entry?, val nextChange: Long?)

    fun create(schedule: Schedule, courses: List<Course>, changes: List<CourseAdjustment>, times: List<ClassTime>,
        now: Long, zone: ZoneId, reminders: List<Reminder>? = null): Plan {
        val resolver = TimetableResolver(schedule, courses, changes, times)
        val enabledStarts = reminders?.filter { it.isEnabled && CourseReminderTimeline.kind(it) == CourseReminderTimeline.Kind.START }
            ?.map { "${it.courseId}:${it.workRequestId.substringAfterLast(':')}" }?.toSet()
        val entries = (1..schedule.totalWeeks).flatMap(resolver::week).mapNotNull { resolved ->
            if (!resolved.course.reminderEnabled) return@mapNotNull null
            val start = resolved.timing.start ?: return@mapNotNull null
            val end = resolved.timing.end ?: return@mapNotNull null
            if (end <= start) return@mapNotNull null
            Entry(resolved.course, resolved.date.atTime(start).atZone(zone).toInstant().toEpochMilli(),
                resolved.date.atTime(end).atZone(zone).toInstant().toEpochMilli())
        }.filter { it.end > now && (enabledStarts == null || it.key in enabledStarts) }
            .sortedWith(compareBy({ it.start }, { it.course.id }))
        fun Entry.appearsAt() = start - course.reminderMinutes.coerceAtLeast(0) * 60_000L
        val current = entries.firstOrNull { now >= it.start }
            ?: entries.firstOrNull { now >= it.appearsAt() }
        val nextChange = entries.flatMap { listOf(it.appearsAt(), it.start, it.end) }.filter { it > now }.minOrNull()
        return Plan(current, nextChange)
    }
}
