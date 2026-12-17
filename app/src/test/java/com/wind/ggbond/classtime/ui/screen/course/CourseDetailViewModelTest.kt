package com.wind.ggbond.classtime.ui.screen.course

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ExamRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.usecase.CourseUseCase
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.Called
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CourseDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val context = mockk<Context>(relaxed = true)
    private val courseRepository = mockk<CourseRepository>()
    private val scheduleRepository = mockk<ScheduleRepository>()
    private val examRepository = mockk<ExamRepository>()
    private val alarmScheduler = mockk<IAlarmScheduler>(relaxed = true)
    private val course = Course(id = 41L, courseName = "高等数学", dayOfWeek = 1, startSection = 1)
    private val exam = Exam(
        courseId = course.id, courseName = course.courseName, examType = "期末考试", weekNumber = 12,
        dayOfWeek = 3, startSection = 5, location = "东楼 208", seat = "16", note = "开卷", reminderDays = 5
    )
    private lateinit var courseRows: MutableStateFlow<Course?>
    private lateinit var examRows: MutableStateFlow<List<Exam>>
    private lateinit var viewModel: CourseDetailViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        courseRows = MutableStateFlow(course)
        examRows = MutableStateFlow(emptyList())
        every { scheduleRepository.getCurrentScheduleFlow() } returns flowOf(null)
        every { courseRepository.getCourseByIdFlow(course.id) } returns courseRows
        coEvery { courseRepository.detectConflictWithWeeks(any(), any(), any(), any(), any(), any()) } returns emptyList()
        every { examRepository.getExamsByCourse(course.id) } returns examRows
        viewModel = CourseDetailViewModel(
            context = context,
            courseRepository = courseRepository,
            courseUseCase = CourseUseCase(courseRepository),
            scheduleRepository = scheduleRepository,
            examRepository = examRepository,
            alarmScheduler = alarmScheduler
        )
        viewModel.loadCourse(course.id)
    }

    @After
    fun cleanup() {
        viewModel.viewModelScope.cancel()
        dispatcher.scheduler.runCurrent()
        Dispatchers.resetMain()
    }

    private fun state() = requireNotNull(viewModel.writeState.value)
    private fun updateCourse(name: String = course.courseName): Boolean = viewModel.updateCourse(
        courseName = name,
        teacher = course.teacher,
        classroom = course.classroom,
        note = course.note,
        dayOfWeek = course.dayOfWeek,
        startSection = course.startSection,
        sectionCount = course.sectionCount,
        weeks = listOf(1, 2),
        color = course.color,
        credit = course.credit,
        courseCode = course.courseCode,
        reminderEnabled = course.reminderEnabled,
        reminderMinutes = course.reminderMinutes
    )

    @Test
    fun `删除只调用一次课程入口且空行先回传也要等待提交成功`() = runTest(dispatcher) {
        val finishDelete = CompletableDeferred<Unit>()
        coEvery { courseRepository.deleteCourse(course) } coAnswers {
            courseRows.value = null
            finishDelete.await()
        }

        runCurrent()
        viewModel.showDeleteDialog()
        viewModel.deleteCourse()
        viewModel.deleteCourse()
        viewModel.hideDeleteDialog()
        assertEquals(DetailWriteStatus.Saving, state().status)
        runCurrent()

        assertNull(viewModel.course.value)
        assertTrue(viewModel.showDeleteDialog.value)
        assertFalse(viewModel.consumeSuccess(state()))
        coVerify(exactly = 1) { courseRepository.deleteCourse(course) }

        finishDelete.complete(Unit)
        advanceUntilIdle()

        val result = state()
        assertEquals(DetailWriteState(course.id, DetailAction.DeleteCourse, DetailWriteStatus.Succeeded), result)
        assertFalse(viewModel.showDeleteDialog.value)
        viewModel.loadCourse(course.id)
        assertTrue(viewModel.consumeSuccess(result))
        assertFalse(viewModel.consumeSuccess(result))
        assertNull(viewModel.writeState.value)
        verify { alarmScheduler wasNot Called }
    }

    @Test
    fun `删除失败保留课程和确认状态并允许重试`() = runTest(dispatcher) {
        coEvery { courseRepository.deleteCourse(course) } throws IllegalStateException("数据库暂不可用")

        runCurrent()
        viewModel.showDeleteDialog()
        viewModel.deleteCourse()
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Failed, state().status)
        assertFalse(viewModel.consumeSuccess(state()))
        assertEquals(course, viewModel.course.value)
        assertTrue(viewModel.showDeleteDialog.value)
        coVerify(exactly = 1) { courseRepository.deleteCourse(course) }

        coEvery { courseRepository.deleteCourse(course) } returns Unit
        viewModel.deleteCourse()
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Succeeded, state().status)
        coVerify(exactly = 2) { courseRepository.deleteCourse(course) }
        verify { alarmScheduler wasNot Called }
    }

    @Test
    fun `新增考试时重复确认和重建均不重复插入且成功只消费一次`() = runTest(dispatcher) {
        val finishInsert = CompletableDeferred<Long>()
        coEvery { examRepository.insert(exam) } coAnswers {
            val id = finishInsert.await()
            examRows.value = listOf(exam.copy(id = id))
            id
        }

        runCurrent()
        viewModel.showAddExamDialog()
        viewModel.saveExam(exam)
        viewModel.saveExam(exam)
        viewModel.hideAddExamDialog()
        viewModel.showDeleteDialog()
        viewModel.deleteCourse()
        viewModel.loadCourse(course.id)
        runCurrent()

        assertEquals(DetailWriteState(course.id, DetailAction.AddExam, DetailWriteStatus.Saving, exam), state())
        assertTrue(viewModel.showAddExamDialog.value)
        assertFalse(viewModel.showDeleteDialog.value)
        coVerify(exactly = 0) { courseRepository.deleteCourse(any()) }
        verify(exactly = 1) { courseRepository.getCourseByIdFlow(course.id) }

        finishInsert.complete(103L)
        advanceUntilIdle()

        val result = state()
        assertEquals(DetailWriteStatus.Succeeded, result.status)
        assertEquals(listOf(exam.copy(id = 103L)), viewModel.exams.value)
        assertFalse(viewModel.showAddExamDialog.value)
        viewModel.loadCourse(course.id)
        viewModel.saveExam(exam)
        assertTrue(viewModel.consumeSuccess(result))
        assertFalse(viewModel.consumeSuccess(result))
        runCurrent()
        coVerify(exactly = 1) { examRepository.insert(any()) }
    }

    @Test
    fun `考试写入失败不关闭弹窗并保留重试机会`() = runTest(dispatcher) {
        coEvery { examRepository.insert(exam) } throws IllegalStateException("写入失败")

        runCurrent()
        viewModel.showAddExamDialog()
        viewModel.saveExam(exam)
        advanceUntilIdle()

        val failure = state()
        assertEquals(DetailWriteStatus.Failed, failure.status)
        assertEquals(exam, failure.examDraft)
        assertFalse(viewModel.consumeSuccess(failure))
        assertTrue(viewModel.showAddExamDialog.value)
        assertTrue(viewModel.exams.value.isEmpty())

        assertTrue(viewModel.resumeExamEditing(failure))
        viewModel.loadCourse(course.id)
        assertEquals(exam, state().examDraft)
        val revised = exam.copy(location = "南楼 201")
        coEvery { examRepository.insert(revised) } returns 104L
        viewModel.saveExam(revised)
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Succeeded, state().status)
        coVerify(exactly = 1) { examRepository.insert(revised) }
    }

    @Test
    fun `考试删除等待数据库完成且失败后可重试`() = runTest(dispatcher) {
        val persistedExam = exam.copy(id = 99L)
        val finishDelete = CompletableDeferred<Unit>()
        examRows.value = listOf(persistedExam)
        coEvery { examRepository.deleteById(persistedExam.id) } coAnswers {
            finishDelete.await()
            examRows.value = emptyList()
        }

        runCurrent()
        viewModel.showDeleteExamDialog(persistedExam.id)
        viewModel.deleteExam(persistedExam.id)
        viewModel.deleteExam(persistedExam.id)
        runCurrent()

        assertEquals(DetailAction.DeleteExam, state().action)
        assertEquals(persistedExam.id, state().examId)
        assertEquals(DetailWriteStatus.Saving, state().status)
        assertEquals(listOf(persistedExam), viewModel.exams.value)
        coVerify(exactly = 1) { examRepository.deleteById(persistedExam.id) }

        finishDelete.complete(Unit)
        advanceUntilIdle()
        assertEquals(DetailWriteStatus.Succeeded, state().status)
        assertTrue(viewModel.exams.value.isEmpty())

        viewModel.showDeleteExamDialog(persistedExam.id)
        assertTrue(viewModel.consumeSuccess(state()))
        assertNull(viewModel.writeState.value)

        examRows.value = listOf(persistedExam)
        coEvery { examRepository.deleteById(persistedExam.id) } throws IllegalStateException("数据库暂不可用")
        runCurrent()
        viewModel.showDeleteExamDialog(persistedExam.id)
        viewModel.deleteExam(persistedExam.id)
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Failed, state().status)
        assertEquals(listOf(persistedExam), viewModel.exams.value)
        coVerify(exactly = 2) { examRepository.deleteById(persistedExam.id) }
    }

    @Test
    fun `未返回新增行编号不报成功且取消后清空本次输入`() = runTest(dispatcher) {
        coEvery { examRepository.insert(exam) } returns -1L
        runCurrent()
        viewModel.showAddExamDialog()
        viewModel.saveExam(exam)
        advanceUntilIdle()
        assertEquals(DetailWriteStatus.Failed, state().status)
        assertTrue(viewModel.showAddExamDialog.value)
        viewModel.hideAddExamDialog()
        viewModel.showAddExamDialog()
        assertNull(state().examDraft)
        assertEquals(DetailWriteStatus.Editing, state().status)
    }

    @Test
    fun `考试写入协程取消不伪报成功且弹窗仍可重试`() = runTest(dispatcher) {
        coEvery { examRepository.insert(exam) } throws CancellationException("取消写入")

        runCurrent()
        viewModel.showAddExamDialog()
        viewModel.saveExam(exam)
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Editing, state().status)
        assertEquals(exam, state().examDraft)
        assertTrue(viewModel.showAddExamDialog.value)

        coEvery { examRepository.insert(exam) } returns 105L
        viewModel.saveExam(exam)
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Succeeded, state().status)
        coVerify(exactly = 2) { examRepository.insert(exam) }
    }

    @Test
    fun `删除协程被取消时即使仓库正常返回也不退出`() = runTest(dispatcher) {
        coEvery { courseRepository.deleteCourse(course) } coAnswers { currentCoroutineContext().cancel() }
        runCurrent()
        viewModel.showDeleteDialog()
        viewModel.deleteCourse()
        advanceUntilIdle()
        assertEquals(DetailWriteStatus.Editing, state().status)
        assertTrue(viewModel.showDeleteDialog.value)
        assertFalse(viewModel.consumeSuccess(state()))
        viewModel.hideDeleteDialog()
        assertNull(viewModel.writeState.value)
    }

    @Test
    fun `课程保存等待数据库完成且双击只写入一次`() = runTest(dispatcher) {
        val finishUpdate = CompletableDeferred<Unit>()
        coEvery { courseRepository.updateCourse(any()) } coAnswers { finishUpdate.await() }

        runCurrent()
        assertTrue(updateCourse("改名后的课程"))
        assertFalse(updateCourse("重复提交"))
        assertEquals(DetailAction.UpdateCourse, state().action)
        assertEquals(DetailWriteStatus.Saving, state().status)
        runCurrent()

        assertEquals("改名后的课程", state().courseDraft?.courseName)
        assertEquals("1-2周", state().courseDraft?.weekExpression)
        coVerify(exactly = 1) { courseRepository.updateCourse(any()) }
        assertFalse(viewModel.consumeSuccess(state()))

        finishUpdate.complete(Unit)
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Succeeded, state().status)
        assertTrue(viewModel.consumeSuccess(state()))
    }

    @Test
    fun `课程保存失败保留编辑状态并允许重试`() = runTest(dispatcher) {
        coEvery { courseRepository.updateCourse(any()) } throws IllegalStateException("数据库暂不可用")

        runCurrent()
        assertTrue(updateCourse("待重试的课程"))
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Failed, state().status)
        assertEquals("待重试的课程", state().courseDraft?.courseName)
        assertFalse(viewModel.consumeSuccess(state()))
        coVerify(exactly = 1) { courseRepository.updateCourse(any()) }

        coEvery { courseRepository.updateCourse(any()) } returns Unit
        assertTrue(updateCourse("待重试的课程"))
        advanceUntilIdle()

        assertEquals(DetailWriteStatus.Succeeded, state().status)
        coVerify(exactly = 2) { courseRepository.updateCourse(any()) }
    }

    @Test
    fun `换课后拒绝旧回调且切回原课程也不接收迟到的结果`() = runTest(dispatcher) {
        val other = course.copy(id = 42L, courseName = "大学物理")
        every { courseRepository.getCourseByIdFlow(other.id) } returns flowOf(other)
        every { examRepository.getExamsByCourse(other.id) } returns flowOf(emptyList())
        val pending = CompletableDeferred<Long>()
        coEvery { examRepository.insert(exam) } coAnswers { pending.await() }
        runCurrent()
        viewModel.showAddExamDialog()
        viewModel.saveExam(exam)
        runCurrent()

        viewModel.loadCourse(other.id)
        runCurrent()
        assertNull(viewModel.writeState.value)
        viewModel.showAddExamDialog()
        viewModel.saveExam(exam)
        assertEquals(DetailWriteState(other.id, DetailAction.AddExam), state())
        viewModel.hideAddExamDialog()
        viewModel.showDeleteDialog()
        viewModel.deleteCourse(course.id)
        assertEquals(DetailWriteState(other.id, DetailAction.DeleteCourse), state())

        viewModel.loadCourse(course.id)
        runCurrent()
        viewModel.showAddExamDialog()
        pending.complete(106L)
        advanceUntilIdle()
        assertEquals(DetailWriteState(course.id, DetailAction.AddExam), state())
        coVerify(exactly = 1) { examRepository.insert(any()) }
        coVerify(exactly = 0) { courseRepository.deleteCourse(any()) }
    }
}
