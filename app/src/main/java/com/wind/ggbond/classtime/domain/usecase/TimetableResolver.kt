package com.wind.ggbond.classtime.domain.usecase

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.TimetableTimes
import com.wind.ggbond.classtime.util.DateUtils
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 显示、提醒及桌面共同使用的课次；身份与调课来源一并保留。 */
internal data class ResolvedCourse(
    val occurrence: CourseOccurrences.Occurrence,
    val week: Int,
    val timing: CourseTiming,
) {
    val course: Course get() = occurrence.course
    val date: LocalDate get() = requireNotNull(timing.date)
    fun phase(now: LocalDateTime) = timing.phase(now)
}

internal class TimetableResolver(
    val schedule: Schedule,
    private val courses: List<Course>,
    private val adjustments: List<CourseAdjustment>,
    private val baseTimes: List<ClassTime>,
) {
    private val periods = TimetableTimes.dated(schedule)
    fun weekNumber(date: LocalDate) = timetableWeek(schedule.startDate, date)
    fun times(date: LocalDate): List<ClassTime> = TimetableTimes.forDate(baseTimes, periods, date).values.sortedBy { it.sectionNumber }

    fun week(week: Int): List<ResolvedCourse> {
        if (week !in 1..schedule.totalWeeks) return emptyList()
        val monday = DateUtils.getMondayOfWeek(schedule.startDate, week)
        val byDay = (1..7).associateWith { times(monday.plusDays(it - 1L)) }
        return CourseOccurrences.inWeek(courses, adjustments, week).map { entry ->
            ResolvedCourse(entry, week, courseTiming(entry.course, week, schedule.startDate, byDay.getValue(entry.course.dayOfWeek)))
        }.filter { !it.date.isBefore(schedule.startDate) }
            .sortedWith(compareBy({ it.date }, { it.timing.start ?: LocalTime.MAX }, { it.course.startSection }, { it.course.id }))
    }

    fun day(date: LocalDate): List<ResolvedCourse> = week(weekNumber(date)).filter { it.date == date }

    fun next(now: LocalDateTime): ResolvedCourse? {
        val today = day(now.toLocalDate())
        return today.firstOrNull { it.phase(now) == CoursePhase.ONGOING }
            ?: today.firstOrNull { it.phase(now) == CoursePhase.UPCOMING }
    }

    /** 上课中的倒计时仍属于当前课，但下方卡片可以提前展示紧随其后的课程。 */
    fun nextWidgetCard(now: LocalDateTime): ResolvedCourse? {
        val timedCourse = next(now) ?: return null
        if (timedCourse.phase(now) != CoursePhase.ONGOING) return timedCourse
        val currentEnd = timedCourse.timing.end ?: return timedCourse
        return day(timedCourse.date).firstOrNull { candidate ->
            candidate.phase(now) == CoursePhase.UPCOMING &&
                candidate.timing.start?.let { start -> !start.isBefore(currentEnd) } == true
        } ?: timedCourse
    }

    fun displayDate(now: LocalDateTime, showTomorrowAfterClasses: Boolean): LocalDate {
        val date = now.toLocalDate()
        if (!showTomorrowAfterClasses) return date
        val today = day(date)
        // 未配置时间的课程仍应显示，不能误判为已经结束。
        return if (today.isEmpty() || today.all { it.phase(now) == CoursePhase.FINISHED }) date.plusDays(1) else date
    }
}
