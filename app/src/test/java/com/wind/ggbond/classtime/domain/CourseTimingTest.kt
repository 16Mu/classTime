package com.wind.ggbond.classtime.domain

import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.domain.usecase.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CourseTimingTest {
    private val monday = LocalDate.of(2026, 12, 7)
    private val course = Course(id = 1, courseName = "嵌入式技术及应用", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1, 2))
    private val times = listOf(
        ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 30), endTime = LocalTime.of(9, 10)),
        ClassTime(sectionNumber = 2, startTime = LocalTime.of(9, 20), endTime = LocalTime.of(10, 0)),
        ClassTime(sectionNumber = 7, startTime = LocalTime.of(14, 30), endTime = LocalTime.of(15, 10)),
        ClassTime(sectionNumber = 8, startTime = LocalTime.of(15, 20), endTime = LocalTime.of(16, 0)))

    @Test fun `同一天不同课程不共享正在上课状态`() {
        val morning = courseTiming(course, 1, monday, times)
        val afternoon = courseTiming(course.copy(startSection = 7), 1, monday, times)
        assertEquals(CoursePhase.ONGOING, morning.phase(monday.atTime(9, 0)))
        assertEquals(CoursePhase.UPCOMING, afternoon.phase(monday.atTime(9, 0)))
        assertEquals(CoursePhase.FINISHED, morning.phase(monday.atTime(10, 3)))
        assertEquals(CoursePhase.UPCOMING, afternoon.phase(monday.atTime(10, 3)))
    }

    @Test fun `开始包含结束排除且不同周次不误标`() {
        val timing = courseTiming(course, 1, monday, times)
        assertEquals(CoursePhase.UPCOMING, timing.phase(monday.atTime(8, 29, 59)))
        assertEquals(CoursePhase.ONGOING, timing.phase(monday.atTime(8, 30)))
        assertEquals(CoursePhase.FINISHED, timing.phase(monday.atTime(10, 0)))
        assertEquals(CoursePhase.UPCOMING, courseTiming(course, 2, monday, times).phase(monday.atTime(9, 0)))
        assertEquals(CoursePhase.UNSCHEDULED, courseTiming(course, 3, monday, times).phase(monday.atTime(9, 0)))
    }

    @Test fun `自定义时间优先且缺失时间不猜测`() {
        val custom = course.copy(customStartTime = LocalTime.of(11, 0), customEndTime = LocalTime.of(12, 0))
        assertEquals(CoursePhase.UPCOMING, courseTiming(custom, 1, monday, times).phase(monday.atTime(9, 0)))
        assertEquals(CoursePhase.ONGOING, courseTiming(custom, 1, monday, emptyList()).phase(monday.atTime(11, 30)))
        assertEquals(CoursePhase.UNSCHEDULED, courseTiming(course, 1, monday, emptyList()).phase(monday.atTime(9, 0)))
    }

    @Test fun `调课按目标周日期节次和教室生效`() {
        val change = CourseAdjustment(originalCourseId = 1, scheduleId = 1, originalWeekNumber = 1, originalDayOfWeek = 1,
            originalStartSection = 1, originalSectionCount = 2, newWeekNumber = 2, newDayOfWeek = 2,
            newStartSection = 7, newSectionCount = 2, newClassroom = "新教室")
        assertTrue(CourseOccurrences.inWeek(listOf(course), listOf(change), 1).isEmpty())
        val moved = CourseOccurrences.inWeek(listOf(course), listOf(change), 2).first { it.adjustment != null }.course
        val timing = courseTiming(moved, 2, monday, times)
        assertEquals(monday.plusDays(8), timing.date)
        assertEquals(CoursePhase.ONGOING, timing.phase(monday.plusDays(8).atTime(15, 0)))
        assertEquals("新教室", moved.classroom)
    }

    @Test fun `周次和周一日期互为对应且学期外不截断`() {
        assertEquals(0, timetableWeek(monday, monday.minusDays(1)))
        assertEquals(2, timetableWeek(monday.plusDays(2), monday.plusWeeks(1)))
        assertEquals(31, timetableWeek(monday, monday.plusWeeks(30)))
    }
}
