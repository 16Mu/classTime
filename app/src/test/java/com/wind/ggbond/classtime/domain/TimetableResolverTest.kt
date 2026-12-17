package com.wind.ggbond.classtime.domain

import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.domain.usecase.*
import com.wind.ggbond.classtime.domain.transfer.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class TimetableResolverTest {
    private val monday = LocalDate.of(2026, 12, 7)
    private val schedule = Schedule(id = 1, name = "验收", startDate = monday.plusDays(2), endDate = monday.plusWeeks(20), totalWeeks = 20)
    private val times = (1..12).map { ClassTime(sectionNumber = it, startTime = LocalTime.of(8, 0).plusMinutes((it - 1) * 60L), endTime = LocalTime.of(8, 45).plusMinutes((it - 1) * 60L)) }
    private val course = Course(id = 1, scheduleId = 1, courseName = "课程", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1, 3))

    @Test fun `周次以周一为边界且学期外不映射成课次`() {
        val resolver = TimetableResolver(schedule, listOf(course), emptyList(), times)
        assertEquals(2, resolver.weekNumber(monday.plusWeeks(1)))
        assertTrue(resolver.day(monday.minusWeeks(1)).isEmpty())
        assertTrue("开学前的第1周周一不应产生课次", resolver.day(monday).isEmpty())
        assertTrue(resolver.day(monday.plusWeeks(20)).isEmpty())
        assertTrue(resolver.day(monday.plusWeeks(1)).isEmpty())
        assertEquals(1, resolver.day(monday.plusWeeks(2)).size)
    }
    @Test fun `当前课及下一课的身份与倒计时保持一致`() {
        val startDay = schedule.startDate
        val startCourse = course.copy(dayOfWeek = startDay.dayOfWeek.value)
        val next = startCourse.copy(id = 2, courseName = "下一课", startSection = 3)
        val resolver = TimetableResolver(schedule, listOf(next, startCourse), emptyList(), times)
        assertEquals(1L, resolver.next(startDay.atTime(8, 0))!!.course.id)
        assertEquals(CoursePhase.ONGOING, resolver.next(startDay.atTime(8, 0))!!.phase(startDay.atTime(8, 0)))
        assertEquals(2L, resolver.next(startDay.atTime(9, 45))!!.course.id)
        assertEquals(CoursePhase.UPCOMING, resolver.next(startDay.atTime(9, 45))!!.phase(startDay.atTime(9, 45)))
        assertNull(resolver.next(startDay.atTime(11, 45)))
    }
    @Test fun `按日期作息及课程自定义时间的优先级一致`() {
        val startDay = schedule.startDate
        val startCourse = course.copy(dayOfWeek = startDay.dayOfWeek.value)
        val dates = TimetableJson.encodeDates(listOf(DatedTimeSlots(startDay.toString(), startDay.toString(), listOf(TransferTimeSlot(1, "07:30", "08:15")))))
        val resolver = TimetableResolver(schedule.copy(datedTimeSlotsJson = dates), listOf(startCourse), emptyList(), times)
        assertEquals(LocalTime.of(7, 30), resolver.day(startDay).single().timing.start)
        assertEquals(LocalTime.of(9, 45), resolver.day(startDay).single().timing.end)
        assertEquals(LocalTime.of(8, 0), resolver.times(startDay.plusDays(1)).first().startTime)
        val custom = startCourse.copy(customStartTime = LocalTime.of(6, 30), customEndTime = LocalTime.of(7, 15))
        assertEquals(custom.customStartTime, TimetableResolver(schedule.copy(datedTimeSlotsJson = dates), listOf(custom), emptyList(), times).day(startDay).single().timing.start)
    }
    @Test fun `跨周调课保留身份且不重复原课次`() {
        val startDay = schedule.startDate
        val startCourse = course.copy(dayOfWeek = startDay.dayOfWeek.value)
        val change = CourseAdjustment(originalCourseId = 1, scheduleId = 1, originalWeekNumber = 1, originalDayOfWeek = startDay.dayOfWeek.value,
            originalStartSection = 1, originalSectionCount = 2, newWeekNumber = 2, newDayOfWeek = 3, newStartSection = 7, newSectionCount = 4)
        val resolver = TimetableResolver(schedule, listOf(startCourse), listOf(change), times)
        assertTrue(resolver.day(startDay).isEmpty())
        val moved = resolver.day(monday.plusDays(9)).single()
        assertEquals(1L, moved.course.id)
        assertEquals(change, moved.occurrence.adjustment)
        assertEquals(7, moved.course.startSection)
        assertEquals(LocalTime.of(17, 45), moved.timing.end)
    }
    @Test fun `日课表日期切换保留今天且仅在所有课结束后切明日`() {
        val startDay = schedule.startDate
        val startCourse = course.copy(dayOfWeek = startDay.dayOfWeek.value)
        val resolver = TimetableResolver(schedule, listOf(startCourse), emptyList(), times)
        assertEquals(startDay, resolver.displayDate(startDay.atTime(8, 0), true))
        assertEquals(startDay, resolver.displayDate(startDay.atTime(20, 0), false))
        assertEquals(startDay.plusDays(1), resolver.displayDate(startDay.atTime(9, 45), true))
        assertEquals(startDay, TimetableResolver(schedule, listOf(startCourse), emptyList(), emptyList()).displayDate(startDay.atTime(20, 0), true))
    }
}
