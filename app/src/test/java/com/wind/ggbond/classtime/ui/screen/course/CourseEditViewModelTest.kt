package com.wind.ggbond.classtime.ui.screen.course

import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.usecase.CourseUseCase
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class CourseEditViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val courseRepository = mockk<CourseRepository>()
    private val scheduleRepository = mockk<ScheduleRepository>()
    private val alarmScheduler = mockk<IAlarmScheduler>(relaxed = true)
    private val themes = mockk<BackgroundThemeManager>(relaxed = true)
    private val schedule = Schedule(
        id = 1L,
        name = "2026秋",
        startDate = LocalDate.of(2026, 9, 1),
        endDate = LocalDate.of(2027, 1, 15),
        totalWeeks = 20,
        isCurrent = true
    )
    private lateinit var viewModel: CourseEditViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        coEvery { scheduleRepository.getCurrentSchedule() } returns schedule
        every { scheduleRepository.getCurrentScheduleFlow() } returns flowOf(null)
        every { courseRepository.getAllCoursesBySchedule(any()) } returns flowOf(emptyList())
        coEvery { courseRepository.detectConflictWithWeeks(any(), any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { courseRepository.insertCourse(any()) } returns 101L
        viewModel = CourseEditViewModel(
            courseUseCase = CourseUseCase(courseRepository),
            courseRepository = courseRepository,
            scheduleRepository = scheduleRepository,
            reminderScheduler = alarmScheduler,
            themes = themes
        )
    }

    @After
    fun cleanup() {
        viewModel.viewModelScope.cancel()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    @Test
    fun `applyDefaultsIfNeeded keeps hasUnsavedChanges false until user edits`() = runTest(dispatcher) {
        viewModel.applyDefaultsIfNeeded(
            dayOfWeek = 2,
            startSection = 3,
            sectionCount = 2,
            weekNumber = 4
        )
        assertFalse(viewModel.hasUnsavedChanges.value)

        viewModel.updateCourseName("线性代数")
        assertTrue(viewModel.hasUnsavedChanges.value)

        viewModel.updateCourseName("")
        assertFalse(viewModel.hasUnsavedChanges.value)
    }

    @Test
    fun `loadCourse resets baseline and saveCourse clears unsaved changes`() = runTest(dispatcher) {
        val existing = Course(
            id = 7L,
            courseName = "高等数学",
            teacher = "李老师",
            classroom = "A101",
            dayOfWeek = 1,
            startSection = 1,
            sectionCount = 2,
            weeks = listOf(1, 2, 3),
            scheduleId = schedule.id
        )
        coEvery { courseRepository.getCourseById(7L) } returns existing
        coEvery { courseRepository.updateCourse(any()) } returns Unit

        viewModel.loadCourse(7L)
        advanceUntilIdle()
        assertFalse(viewModel.hasUnsavedChanges.value)

        viewModel.updateClassroom("B202")
        assertTrue(viewModel.hasUnsavedChanges.value)

        viewModel.saveCourse()
        advanceUntilIdle()
        assertTrue(viewModel.saveState.value is SaveState.Success)
        assertFalse(viewModel.hasUnsavedChanges.value)
        coVerify(exactly = 1) { alarmScheduler.rescheduleAllReminders() }
    }
}
