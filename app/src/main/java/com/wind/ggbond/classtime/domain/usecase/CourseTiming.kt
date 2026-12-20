package com.wind.ggbond.classtime.domain.usecase

import androidx.compose.runtime.Immutable
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.domain.transfer.TimetableTimes
import com.wind.ggbond.classtime.util.DateUtils
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class CoursePhase { UNSCHEDULED, UPCOMING, ONGOING, FINISHED }

@Immutable
data class CourseTiming(val date: LocalDate?, val start: LocalTime?, val end: LocalTime?) {
    fun phase(now: LocalDateTime): CoursePhase {
        if (date == null || start == null || end == null || end <= start) return CoursePhase.UNSCHEDULED
        return when {
            now < date.atTime(start) -> CoursePhase.UPCOMING
            now >= date.atTime(end) -> CoursePhase.FINISHED
            else -> CoursePhase.ONGOING
        }
    }
}

/** 课次日期与时间采用和提醒相同的规则；结束时刻不属于上课区间。 */
fun courseTiming(course: Course, week: Int, semesterStart: LocalDate?, times: List<ClassTime>): CourseTiming {
    val date = semesterStart?.takeIf { week > 0 && week in course.weeks }
        ?.let { DateUtils.getMondayOfWeek(it, week).plusDays((course.dayOfWeek - 1).toLong()) }
    val slots = times.associateBy(ClassTime::sectionNumber)
    return CourseTiming(date, TimetableTimes.start(course, slots), TimetableTimes.end(course, slots))
}

/** 不截断学期外日期，避免开学前或结课后被误认为学期内。 */
fun timetableWeek(start: LocalDate, date: LocalDate): Int =
    Math.floorDiv(ChronoUnit.DAYS.between(DateUtils.getMondayOfWeek(start, 1), date), 7L).toInt() + 1
