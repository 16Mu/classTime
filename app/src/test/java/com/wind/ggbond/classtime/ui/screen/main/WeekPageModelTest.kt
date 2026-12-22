package com.wind.ggbond.classtime.ui.screen.main

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import com.wind.ggbond.classtime.ui.screen.main.components.grid.GridLayoutCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class WeekPageModelTest {
    private val monday = LocalDate.of(2026, 3, 2)
    private val schedule = Schedule(
        id = 1L,
        name = "测试学期",
        startDate = monday,
        endDate = monday.plusWeeks(20),
        totalWeeks = 20,
    )
    private val classTimes = (1..12).map {
        ClassTime(
            sectionNumber = it,
            startTime = LocalTime.of(8, 0).plusMinutes((it - 1) * 50L),
            endTime = LocalTime.of(8, 45).plusMinutes((it - 1) * 50L),
        )
    }

    @Test
    fun 预计算周模型与网格布局计算器和旧逻辑完全等价() {
        val c1 = Course(
            id = 1L, courseName = "高等数学", classroom = "A101", teacher = "张老师",
            dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1, 2), scheduleId = 1L,
        )
        val c2 = Course(
            id = 2L, courseName = "大学物理", classroom = "B202", teacher = "李老师",
            dayOfWeek = 6, startSection = 3, sectionCount = 3, weeks = listOf(1), scheduleId = 1L,
        )
        val adjustment = CourseAdjustment(
            id = 10L, originalCourseId = 1L, scheduleId = 1L,
            originalWeekNumber = 2, originalDayOfWeek = 1, originalStartSection = 1, originalSectionCount = 2,
            newWeekNumber = 1, newDayOfWeek = 3, newStartSection = 5, newSectionCount = 2,
            newClassroom = "C303",
        )
        val exam = Exam(
            id = 99L, courseId = 1L, courseName = "高等数学", examType = "期中",
            weekNumber = 1, dayOfWeek = 4, startSection = 7, sectionCount = 2,
        )
        val resolver = TimetableResolver(schedule, listOf(c1, c2), listOf(adjustment), classTimes)
        val page = WeekPageModel.build(1, resolver, classTimes, listOf(exam))

        assertEquals(7, page.weekDates.size)
        assertEquals(monday, page.weekDates.first())
        assertEquals(monday.plusDays(6), page.weekDates.last())
        assertEquals(12, page.maxSection)
        assertEquals(setOf(1, 2, 3, 4, 5, 6), page.sectionsWithCourses)
        assertEquals(setOf(1, 3, 6), page.daysWithCourses7)
        assertEquals(setOf(1, 3), page.daysWithCourses5)
        assertEquals("08:00\n08:45", page.sectionTimeLabels[1])

        // 7 天布局：3 门课 (含调入周三第5-6节) + 1 场考试 (周四第7-8节)
        val plan7 = page.layoutPlan(showWeekend = true)
        assertEquals(4, plan7.contentSlots.size)
        // 被覆盖节次：c1(2), c2(4,5), adj(6), exam(8) = 5 格；内容起始格 4 格；总格 84 -> 空 75 格
        assertEquals(75, plan7.emptySlots.size)
        assertFalse(plan7.isEmptySlot(1, 1))
        assertFalse(plan7.isEmptySlot(1, 2))
        assertTrue(plan7.isEmptySlot(1, 3))
        assertFalse(plan7.isEmptySlot(3, 5))
        assertFalse(plan7.isEmptySlot(3, 6))
        assertFalse(plan7.isEmptySlot(4, 7))
        assertFalse(plan7.isEmptySlot(4, 8))

        val movedSlot = plan7.contentSlots.first { it.dayOfWeek == 3 && it.section == 5 }
        assertNotNull(movedSlot.resolvedCourse?.adjustment)
        assertEquals("C303", movedSlot.resolvedCourse?.course?.classroom)

        // 5 天布局排除周六课程
        val plan5 = page.layoutPlan(showWeekend = false)
        assertEquals(3, plan5.contentSlots.size)
        // 60 - 3 内容起始 - 3 覆盖格(1-2, 3-6, 4-8) = 54
        assertEquals(54, plan5.emptySlots.size)

        // 验证 fromPrecomputed 与主构造完全等价
        val legacyCalc = GridLayoutCalculator(page.coursesByDay, classTimes, showWeekend = true, compactModeEnabled = true, weekNumber = 1)
        val fastCalc = GridLayoutCalculator.fromPrecomputed(true, page.maxSection, page.sectionsWithCourses, page.daysWithCourses7)
        assertEquals(legacyCalc.maxSection, fastCalc.maxSection)
        assertEquals(legacyCalc.sectionsWithCourses, fastCalc.sectionsWithCourses)
        assertEquals(legacyCalc.daysWithCourses, fastCalc.daysWithCourses)
        assertEquals(
            legacyCalc.dayBoundariesPx(1080, 120, 54f, 1f),
            fastCalc.dayBoundariesPx(1080, 120, 54f, 1f),
        )
    }
}
