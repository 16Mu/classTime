package com.wind.ggbond.classtime.widget

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class WidgetClockPlanTest {
    private val monday = LocalDate.of(2026, 12, 7)
    private fun resolver() = TimetableResolver(
        Schedule(id = 1, name = "测试课表", startDate = monday, endDate = monday.plusWeeks(20)),
        listOf(Course(id = 1, scheduleId = 1, courseName = "第一门", dayOfWeek = 1, startSection = 1,
            sectionCount = 2, weeks = listOf(1), customStartTime = LocalTime.of(8, 0), customEndTime = LocalTime.of(9, 0)),
            Course(id = 2, scheduleId = 1, courseName = "第二门", dayOfWeek = 1, startSection = 3,
                sectionCount = 2, weeks = listOf(1), customStartTime = LocalTime.of(9, 5), customEndTime = LocalTime.of(10, 0))),
        emptyList(), emptyList())

    @Test fun 课前只等待边界不轮询倒计时() {
        val plan = widgetClockPlan(resolver(), monday.atTime(7, 55))
        assertEquals(monday.atTime(8, 0), plan.boundary)
        assertNull(plan.progress)
        assertEquals(monday.atTime(8, 0), plan.countdownTarget)
    }
    @Test fun 下课时刻立即切到下一门而不保留上一门进度() {
        val plan = widgetClockPlan(resolver(), monday.atTime(9, 0))
        assertEquals(monday.atTime(9, 5), plan.boundary)
        assertNull(plan.progress)
        assertEquals(monday.atTime(9, 5), plan.countdownTarget)
        assertEquals("第二门", resolver().next(monday.atTime(9, 0))!!.course.courseName)
    }
    @Test fun 上课时下一门卡片先显示但计时课程仍是当前课() {
        val timetable = resolver()
        val now = monday.atTime(8, 55)
        assertEquals("第一门", timetable.next(now)!!.course.courseName)
        assertEquals("第二门", timetable.nextWidgetCard(now)!!.course.courseName)
        assertEquals(monday.atTime(9, 0), widgetClockPlan(timetable, now).countdownTarget)
        assertEquals(WidgetProgress(monday.atTime(8, 0), monday.atTime(9, 0)), widgetClockPlan(timetable, now).progress)

        val afterCurrentEnds = monday.atTime(9, 1)
        assertEquals("第二门", timetable.next(afterCurrentEnds)!!.course.courseName)
        assertEquals("第二门", timetable.nextWidgetCard(afterCurrentEnds)!!.course.courseName)
    }
    @Test fun 只在上课区间安排下一分钟且不越过下课() {
        val plan = widgetClockPlan(resolver(), monday.atTime(8, 20, 45))
        assertEquals(monday.atTime(9, 0), plan.boundary)
        val start = plan.progress!!.start.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val end = plan.progress.end.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(end, plan.countdownTarget!!.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
        assertEquals(monday.atTime(8, 21).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            nextWidgetProgressTick(monday.atTime(8, 20, 45).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), end))
        assertNull(nextWidgetProgressTick(monday.atTime(8, 59, 20).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), end))
        assertTrue(start < end)
    }
    @Test fun 全部下课和未设置课表只等待日期切换() {
        for (data in listOf(resolver(), null)) {
            val plan = widgetClockPlan(data, monday.atTime(10, 0))
            assertEquals(monday.plusDays(1).atStartOfDay(), plan.boundary)
            assertNull(plan.progress)
        }
    }
    @Test fun 进度按墙上时间重算而非累计定时器次数() {
        assertEquals(0, widgetProgressValue(1000, 11000, 500))
        assertEquals(0, widgetProgressValue(1000, 11000, 1000))
        assertEquals(500, widgetProgressValue(1000, 11000, 6000))
        assertEquals(1000, widgetProgressValue(1000, 11000, 15000))
    }

    @Test fun 分钟倒计时向上取整且不会显示负数() {
        assertEquals(44, widgetCountdownMinutes(0, 44 * 60_000L))
        assertEquals(45, widgetCountdownMinutes(0, 44 * 60_000L + 1))
        assertEquals(1, widgetCountdownMinutes(59_999, 60_000))
        assertEquals(0, widgetCountdownMinutes(60_000, 59_999))
    }
}
