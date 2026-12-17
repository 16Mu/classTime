package com.wind.ggbond.classtime.domain

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.repository.CourseAdjustmentRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.domain.usecase.ClipboardUseCase
import com.wind.ggbond.classtime.util.TextCourseParser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalTime

class ClipboardUseCaseTest {
    private val repository = mockk<CourseRepository>()
    private val adjustments = mockk<CourseAdjustmentRepository>()
    private val clipboard = ClipboardUseCase(repository, mockk<TextCourseParser>(), adjustments)
    private val course = Course(id = 12, scheduleId = 4, courseName = "高等数学", teacher = "测试教师",
        classroom = "A301", dayOfWeek = 1, startSection = 1, sectionCount = 2,
        weeks = listOf(1, 2), weekExpression = "1-2周", color = "#D69E43", note = "保留备注",
        customStartTime = LocalTime.of(8, 0), customEndTime = LocalTime.of(9, 30))

    private fun destination(rows: List<Course> = emptyList(), changes: List<CourseAdjustment> = emptyList()) {
        every { repository.getAllCoursesBySchedule(any()) } returns flowOf(rows)
        every { adjustments.getAdjustmentsBySchedule(any()) } returns flowOf(changes)
        coEvery { repository.insertCourse(any()) } returns 30L
    }

    @Test fun `复制到目标周格子保留课程信息但使用目标时间`() = runTest {
        destination()
        clipboard.copyCourse(course, 1)
        assertTrue(clipboard.pasteCourse(3, 5, 7, 8))
        val saved = slot<Course>()
        coVerify(exactly = 1) { repository.insertCourse(capture(saved)) }
        assertEquals(0L, saved.captured.id)
        assertEquals(8L, saved.captured.scheduleId)
        assertEquals(listOf(3), saved.captured.weeks)
        assertEquals("", saved.captured.weekExpression)
        assertEquals(5, saved.captured.dayOfWeek)
        assertEquals(7, saved.captured.startSection)
        assertEquals(2, saved.captured.sectionCount)
        assertEquals(course.courseName, saved.captured.courseName)
        assertEquals(course.classroom, saved.captured.classroom)
        assertEquals(course.note, saved.captured.note)
        assertEquals(course.color, saved.captured.color)
        assertNull(saved.captured.customStartTime)
        assertNull(saved.captured.customEndTime)
        assertEquals(course to 1, clipboard.clipboard.value)
    }

    @Test fun `目标首格空闲但后续节次冲突时拒绝粘贴`() = runTest {
        destination(listOf(course.copy(dayOfWeek = 3, startSection = 6)))
        clipboard.copyCourse(course, 1)
        assertFalse(clipboard.pasteCourse(1, 3, 5))
        coVerify(exactly = 0) { repository.insertCourse(any()) }
    }

    @Test fun `课程调走后的空白格可以粘贴`() = runTest {
        val move = CourseAdjustment(originalCourseId = course.id, scheduleId = course.scheduleId,
            originalWeekNumber = 1, originalDayOfWeek = 1, originalStartSection = 1, originalSectionCount = 2,
            newWeekNumber = 1, newDayOfWeek = 3, newStartSection = 5, newSectionCount = 2)
        destination(listOf(course), listOf(move))
        clipboard.copyCourse(course, 1)
        assertTrue(clipboard.pasteCourse(1, 1, 1))
    }

    @Test fun `调入课程占用后续节次时拒绝粘贴`() = runTest {
        val move = CourseAdjustment(originalCourseId = course.id, scheduleId = course.scheduleId,
            originalWeekNumber = 1, originalDayOfWeek = 1, originalStartSection = 1, originalSectionCount = 2,
            newWeekNumber = 3, newDayOfWeek = 3, newStartSection = 6, newSectionCount = 2)
        destination(listOf(course), listOf(move))
        clipboard.copyCourse(course, 1)
        assertFalse(clipboard.pasteCourse(3, 3, 5))
        coVerify(exactly = 0) { repository.insertCourse(any()) }
    }

    @Test fun `写入失败返回失败且保留复制内容`() = runTest {
        destination()
        coEvery { repository.insertCourse(any()) } throws IllegalStateException("写入失败")
        clipboard.copyCourse(course, 1)
        assertFalse(clipboard.pasteCourse(2, 3, 5))
        assertEquals(course to 1, clipboard.clipboard.value)
    }

    @Test fun `取消粘贴向上传递取消状态`() = runTest {
        destination()
        coEvery { repository.insertCourse(any()) } throws CancellationException()
        clipboard.copyCourse(course, 1)
        try {
            clipboard.pasteCourse(2, 3, 5)
            fail("取消不能被当作普通失败吞掉")
        } catch (_: CancellationException) { }
    }
}
