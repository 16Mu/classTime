package com.wind.ggbond.classtime.service

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.usecase.ImportUseCase
import com.wind.ggbond.classtime.service.helper.FormatDetector
import com.wind.ggbond.classtime.service.helper.ImportParser
import com.wind.ggbond.classtime.service.helper.ImportValidator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ImportServiceIcsTest {
    private val courses = mockk<CourseRepository>()
    private val uri = mockk<Uri>()

    private fun service(content: String, existing: List<Course> = emptyList()): ImportService {
        val context = mockk<Context>()
        val resolver = mockk<ContentResolver>()
        every { context.contentResolver } returns resolver
        every { resolver.openInputStream(uri) } answers { content.byteInputStream() }
        every { resolver.query(uri, null, null, null, null) } returns null
        every { uri.lastPathSegment } returns "课程.ics"
        val schedules = mockk<ScheduleRepository>()
        val times = mockk<ClassTimeRepository>()
        coEvery { schedules.getScheduleById(7L) } returns Schedule(
            id = 7L, name = "秋季", startDate = LocalDate.of(2024, 9, 2), totalWeeks = 4, classTimeConfigName = "秋季作息"
        )
        coEvery { times.getClassTimesByConfigSync("秋季作息") } returns emptyList()
        every { courses.getAllCoursesBySchedule(7L) } returns flowOf(existing)
        val parser = ImportParser()
        val validator = ImportValidator()
        return ImportService(context, courses, times, schedules, parser, mockk(), validator,
            ImportUseCase(FormatDetector(), parser, validator))
    }

    @Test
    fun `重导时只补缺失的周次并反馈其余事件的跳过原因`() = runTest {
        val existing = Course(courseName = "数学", scheduleId = 7L, dayOfWeek = 1, startSection = 1, weeks = listOf(1))
        val service = service("""
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            SUMMARY:数学
            DTSTART:20240902T080000
            RRULE:FREQ=WEEKLY;COUNT=8
            END:VEVENT
            BEGIN:VEVENT
            SUMMARY:实验
            DTSTART:20240903T080000
            RRULE:FREQ=MONTHLY;COUNT=2
            END:VEVENT
            END:VCALENDAR
        """.trimIndent(), listOf(existing))
        val rows = slot<List<Course>>()
        coEvery { courses.insertCourses(capture(rows)) } returns listOf(8L)

        val result = service.importFromUri(uri, 7L)

        assertTrue(result.errorMessage, result.success)
        assertEquals("ICS", result.detectedFormat)
        assertEquals(1, result.importedCount)
        assertEquals(1, result.skippedCount)
        assertTrue(result.warnings.single().contains("RRULE"))
        val added = rows.captured.single()
        assertEquals(7L, added.scheduleId)
        assertEquals(listOf(2, 3, 4), added.weeks)
        assertEquals("2-4周", added.weekExpression)
    }

    @Test
    fun `只有无界重复时不写入首节并返回明确错误`() = runTest {
        val result = service("""
            BEGIN:VEVENT
            SUMMARY:实验
            DTSTART:20240902T080000
            RRULE:FREQ=WEEKLY
            END:VEVENT
        """.trimIndent()).importFromUri(uri, 7L)

        assertFalse(result.success)
        assertEquals(1, result.skippedCount)
        assertEquals(result.warnings.single(), result.errorMessage)
        assertTrue(result.errorMessage.orEmpty().contains("COUNT"))
        coVerify(exactly = 0) { courses.insertCourses(any()) }
    }
}
