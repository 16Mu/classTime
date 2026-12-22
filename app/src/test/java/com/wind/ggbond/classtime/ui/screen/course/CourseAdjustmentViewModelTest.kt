package com.wind.ggbond.classtime.ui.screen.course

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.CourseAdjustmentRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.usecase.AdjustmentUseCase
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CourseAdjustmentViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val course = Course(
        id = 1L, scheduleId = 7L, courseName = "高等数学", dayOfWeek = 1, startSection = 3, weeks = listOf(20)
    )
    private var schedule = Schedule(id = course.scheduleId, name = "春季", totalWeeks = 22)
    private val adjustments = mockk<CourseAdjustmentRepository>(relaxed = true)
    private val alarms = mockk<IAlarmScheduler>(relaxed = true)
    private lateinit var viewModel: CourseAdjustmentViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val courses = mockk<CourseRepository>()
        val schedules = mockk<ScheduleRepository>()
        coEvery { courses.getCourseById(course.id) } returns course
        coEvery { schedules.getScheduleById(course.scheduleId) } answers { schedule }
        every { courses.getAllCoursesBySchedule(course.scheduleId) } returns flowOf(listOf(course))
        every { adjustments.getAdjustmentsBySchedule(course.scheduleId) } returns flowOf(emptyList())
        coEvery { adjustments.checkNewTimeConflict(any(), any(), any(), any(), any(), any()) } returns emptyList()
        viewModel = CourseAdjustmentViewModel(courses, AdjustmentUseCase(adjustments, courses, alarms, schedules))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `未传总周数时按所属课表默认选中并保存第21周`() = runTest(dispatcher) {
        viewModel.loadCourse(course.id, 20)
        advanceUntilIdle()
        assertEquals(21, viewModel.newWeekNumber.value)

        viewModel.saveAdjustment()
        advanceUntilIdle()

        assertTrue(viewModel.saveState.value is CourseAdjustmentViewModel.SaveState.Success)
        coVerify(exactly = 1) { adjustments.saveAdjustment(match {
            it.scheduleId == course.scheduleId && it.originalWeekNumber == 20 && it.newWeekNumber == 21
        }) }
        coVerify(exactly = 1) { alarms.rescheduleAllReminders() }
    }

    @Test
    fun `打开对话框后课表缩短时按保存时的实际周数拒绝调课`() = runTest(dispatcher) {
        viewModel.loadCourse(course.id, 20, schedule.totalWeeks)
        advanceUntilIdle()
        schedule = schedule.copy(totalWeeks = 20)

        viewModel.saveAdjustment()
        advanceUntilIdle()

        assertTrue(viewModel.saveState.value is CourseAdjustmentViewModel.SaveState.Error)
        coVerify(exactly = 0) { adjustments.saveAdjustment(any()) }
        coVerify(exactly = 0) { adjustments.cancelAdjustment(any()) }
        coVerify(exactly = 0) { alarms.rescheduleAllReminders() }
    }
}
