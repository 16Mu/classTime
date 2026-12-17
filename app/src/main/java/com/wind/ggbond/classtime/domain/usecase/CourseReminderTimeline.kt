package com.wind.ggbond.classtime.domain.usecase

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.TimetableTimes
import com.wind.ggbond.classtime.util.DateUtils
import java.time.ZoneId

internal object CourseReminderTimeline {
    enum class Kind { START, END, NEXT }

    fun create(schedule: Schedule, courses: List<Course>, changes: List<CourseAdjustment>, base: List<ClassTime>,
        now: Long, zone: ZoneId, includeActiveCourseEvents: Boolean = false): List<Reminder> = buildList {
        val resolver = TimetableResolver(schedule, courses, changes, base)
        for (week in 1..schedule.totalWeeks) {
            resolver.week(week).groupBy { it.date }.forEach { (_, entries) ->
                val scheduled = entries.mapNotNull { resolved ->
                    val start = resolved.timing.start ?: return@mapNotNull null
                    val end = resolved.timing.end ?: return@mapNotNull null
                    if (end <= start) return@mapNotNull null
                    TimedCourse(resolved.occurrence, week, resolved.date.atTime(start).atZone(zone).toInstant().toEpochMilli(),
                        resolved.date.atTime(end).atZone(zone).toInstant().toEpochMilli())
                }.sortedBy { it.start }
                scheduled.forEach items@{ item ->
                    val course = item.entry.course
                    if (!course.reminderEnabled || item.end <= now) return@items
                    fun addEvent(event: TimedCourse, kind: Kind, trigger: Long, minutes: Int) {
                        if (trigger > now || includeActiveCourseEvents) add(event.reminder(kind, trigger, minutes))
                    }
                    val lead = course.reminderMinutes.coerceAtLeast(0)
                    addEvent(item, Kind.START, item.start - lead * 60_000L, lead)
                    addEvent(item, Kind.END, item.end - 60_000, 1)
                    val endSection = course.startSection + course.sectionCount - 1
                    if (endSection !in ReminderUseCase.NEXT_COURSE_SECTIONS) return@items
                    val next = scheduled.firstOrNull {
                        it.entry.course.startSection == endSection + 1 && it.start > item.end && it.start - item.end < 60 * 60_000L
                    }
                    if (next != null) addEvent(next, Kind.NEXT, item.end - 60_000, 1)
                }
            }
        }
    }

    fun kind(row: Reminder): Kind = when (row.workRequestId.split(':').getOrNull(1)) {
        Kind.END.name -> Kind.END
        Kind.NEXT.name -> Kind.NEXT
        else -> Kind.START
    }

    private data class TimedCourse(val entry: CourseOccurrences.Occurrence, val week: Int, val start: Long, val end: Long) {
        fun reminder(kind: Kind, trigger: Long, minutes: Int): Reminder {
            val course = entry.course
            val originalWeek = entry.adjustment?.originalWeekNumber ?: week
            return Reminder(courseId = course.id, minutesBefore = minutes, weekNumber = week, dayOfWeek = course.dayOfWeek,
                triggerTime = trigger, workRequestId = "timeline:${kind.name}:$originalWeek:$start")
        }
    }
}
