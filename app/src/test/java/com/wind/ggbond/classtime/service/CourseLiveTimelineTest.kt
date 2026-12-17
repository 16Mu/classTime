package com.wind.ggbond.classtime.service

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.usecase.CourseLiveTimeline
import com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class CourseLiveTimelineTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val monday = LocalDate.of(2026, 12, 7)
    private val schedule = Schedule(id = 1, name = "测试课表", startDate = monday, totalWeeks = 2)
    private val course = Course(id = 1, scheduleId = 1, courseName = "高等数学", classroom = "A101", dayOfWeek = 1,
        startSection = 1, sectionCount = 1, weeks = listOf(1), reminderEnabled = true, reminderMinutes = 10)
    private val times = listOf(ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)))

    private fun epoch(hour: Int, minute: Int) = monday.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    private fun plan(now: Long, courses: List<Course> = listOf(course)) =
        CourseLiveTimeline.create(schedule, courses, emptyList(), times, now, zone)

    @Test fun `开关在课前窗口内开启即显示并在上课时切换倒计时`() {
        val early = plan(epoch(7, 40))
        assertNull(early.current)
        assertEquals(epoch(7, 50), early.nextChange)
        val before = plan(epoch(7, 55))
        assertEquals("高等数学", before.current!!.course.courseName)
        assertEquals(epoch(8, 0), before.current.countdownTarget(epoch(7, 55)))
        assertEquals(epoch(8, 0), before.nextChange)
        val during = plan(epoch(8, 0))
        assertEquals(before.current.key, during.current!!.key)
        assertEquals(epoch(8, 45), during.current.countdownTarget(epoch(8, 0)))
        assertEquals(epoch(8, 45), during.nextChange)
        assertNull(plan(epoch(8, 45)).current)
        assertNull(plan(epoch(8, 45)).nextChange)
    }

    @Test fun `上课中开启和零分钟提前提醒均可立即生效`() {
        assertNotNull(plan(epoch(8, 20)).current)
        val zero = course.copy(reminderMinutes = 0)
        assertNull(plan(epoch(7, 59), listOf(zero)).current)
        assertNotNull(plan(epoch(8, 0), listOf(zero)).current)
    }

    @Test fun `当前课程优先于课前窗口重叠的下一课且下课后接续`() {
        val next = course.copy(id = 2, courseName = "大学物理", startSection = 2,
            customStartTime = LocalTime.of(8, 50), customEndTime = LocalTime.of(9, 35))
        assertEquals(1L, plan(epoch(8, 42), listOf(course, next)).current!!.course.id)
        assertEquals(2L, plan(epoch(8, 45), listOf(course, next)).current!!.course.id)
    }

    @Test fun `提醒关闭和不在有效周次的课程不会产生实时通知`() {
        assertNull(plan(epoch(8, 20), listOf(course.copy(reminderEnabled = false))).current)
        assertNull(plan(epoch(8, 20), listOf(course.copy(weeks = listOf(2)))).current)
    }

    @Test fun `自定义时间用于原课次而调课使用目标日期地点和节次作息`() {
        val moved = CourseAdjustment(originalCourseId = 1, scheduleId = 1, originalWeekNumber = 1,
            originalDayOfWeek = 1, originalStartSection = 1, originalSectionCount = 1,
            newWeekNumber = 2, newDayOfWeek = 2, newStartSection = 1, newSectionCount = 1, newClassroom = "B202")
        val custom = course.copy(customStartTime = LocalTime.of(10, 0), customEndTime = LocalTime.of(11, 0))
        val original = CourseLiveTimeline.create(schedule, listOf(custom), emptyList(), times, epoch(10, 20), zone)
        assertEquals(epoch(11, 0), original.current!!.countdownTarget(epoch(10, 20)))
        val now = monday.plusDays(8).atTime(8, 20).atZone(zone).toInstant().toEpochMilli()
        val result = CourseLiveTimeline.create(schedule, listOf(custom), listOf(moved), times, now, zone)
        assertEquals("B202", result.current!!.course.classroom)
        assertEquals(now + 25 * 60_000, result.current.countdownTarget(now))
    }

    @Test fun `单次提醒关闭或删除后实时通知停止且重新调度保留禁用状态`() {
        val now = epoch(8, 20)
        val events = CourseReminderTimeline.create(schedule, listOf(course), emptyList(), times, now, zone,
            includeActiveCourseEvents = true)
        val start = events.single { CourseReminderTimeline.kind(it) == CourseReminderTimeline.Kind.START }
        assertEquals(epoch(7, 50), start.triggerTime)
        val disabled = events.map { if (it == start) it.copy(isEnabled = false) else it }
        assertNull(CourseLiveTimeline.create(schedule, listOf(course), emptyList(), times, now, zone, disabled).current)
        assertNull(CourseLiveTimeline.create(schedule, listOf(course), emptyList(), times, now, zone, emptyList()).current)
    }
}
