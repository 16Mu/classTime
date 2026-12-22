package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class GridHeightPolicyTest {
    private val times = (1..12).map {
        ClassTime(sectionNumber = it, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45))
    }
    private val course = Course(
        id = 1, courseName = "课程", teacher = "", classroom = "",
        dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1),
    )

    @Test
    fun 总览在聚焦中间帧与极短视口中保持单屏总高() {
        val calculator = GridLayoutCalculator(mapOf(1 to listOf(course)), times, true, false, 1)
        for (height in listOf(72f, 240f, 720f)) {
            for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val rows = calculator.calculateAllRowHeights(height.dp, progress)
                assertEquals(12, rows.size)
                assertEquals("聚焦不能改变总览总高", height, rows.sumOf { it.value.toDouble() }.toFloat(), 0.001f)
                assertTrue("每节必须保留有效高度", rows.all { it.value > 0f })
            }
        }
    }

    @Test
    fun 无课周开启聚焦仍均分完整视口() {
        val calculator = GridLayoutCalculator(emptyMap(), times, true, true, 1)
        val rows = calculator.calculateAllRowHeights(600.dp, 1f)
        assertEquals(List(12) { 50.dp }, rows)
    }

    @Test
    fun 滚动模式保留行高且聚焦只收缩空行() {
        val calculator = GridLayoutCalculator(mapOf(1 to listOf(course)), times, true, true, 1)
        val normal = calculator.calculateAllRowHeights(240.dp, 0f, adaptive = false)
        val focused = calculator.calculateAllRowHeights(240.dp, 1f, adaptive = false)
        assertEquals(List(12) { 80.dp }, normal)
        assertEquals(listOf(80.dp, 80.dp), focused.take(2))
        assertEquals(List(10) { 18.dp }, focused.drop(2))
    }

    @Test
    fun 超出作息表的末尾课程也纳入单屏分配() {
        val lastCourse = course.copy(startSection = 15)
        val calculator = GridLayoutCalculator(mapOf(1 to listOf(lastCourse)), times, true, false, 1)
        val rows = calculator.calculateAllRowHeights(640.dp, 0f)
        assertEquals(16, calculator.maxSection)
        assertEquals(List(16) { 40.dp }, rows)
    }

    @Test
    fun 七天总览的最后一列抵达右边界() {
        val calculator = GridLayoutCalculator(emptyMap(), times, true, false, 1)
        val boundaries = calculator.dayBoundariesPx(width = 411, sectionWidth = 40, compactWidth = 18f, compactProgress = 0f)
        assertEquals(8, boundaries.size)
        assertEquals(40f, boundaries.first(), .001f)
        assertEquals(411f, boundaries.last(), .001f)
        assertTrue(boundaries.zipWithNext().all { (left, right) -> right > left })
    }

    @Test
    fun 五天及聚焦中间帧保持单调并覆盖完整宽度() {
        val monday = course.copy(id = 1, dayOfWeek = 1)
        val friday = course.copy(id = 2, dayOfWeek = 5)
        val calculator = GridLayoutCalculator(mapOf(1 to listOf(monday), 5 to listOf(friday)), times,
            showWeekend = false, compactModeEnabled = true, weekNumber = 1)
        for (progress in listOf(0f, .25f, .5f, .75f, 1f)) {
            val boundaries = calculator.dayBoundariesPx(320, 40, 18f, progress)
            assertEquals(6, boundaries.size)
            assertEquals(40f, boundaries.first(), .001f)
            assertEquals(320f, boundaries.last(), .001f)
            assertTrue("第 ${progress * 100}% 帧的列不能反向或重叠：$boundaries",
                boundaries.zipWithNext().all { (left, right) -> right > left })
        }
    }
}
