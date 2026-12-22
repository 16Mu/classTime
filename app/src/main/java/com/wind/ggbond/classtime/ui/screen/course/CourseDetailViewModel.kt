package com.wind.ggbond.classtime.ui.screen.course

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.domain.usecase.CourseUseCase
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.DateUtils
import com.wind.ggbond.classtime.util.WeekParser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class DetailAction { DeleteCourse, DeleteExam, AddExam, UpdateCourse }

internal enum class DetailWriteStatus { Editing, Saving, Failed, Succeeded }

internal data class DetailWriteState(
    val courseId: Long,
    val action: DetailAction,
    val status: DetailWriteStatus = DetailWriteStatus.Editing,
    val examDraft: Exam? = null,
    val examId: Long? = null,
    val courseDraft: Course? = null
) {
    val canSubmit: Boolean get() = status == DetailWriteStatus.Editing || status == DetailWriteStatus.Failed
}

/**
 * 课程详情 ViewModel
 */
@HiltViewModel
class CourseDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val courseRepository: CourseRepository,
    private val courseUseCase: CourseUseCase,
    private val scheduleRepository: com.wind.ggbond.classtime.data.repository.ScheduleRepository,
    private val examRepository: com.wind.ggbond.classtime.data.repository.ExamRepository
) : ViewModel() {

    companion object {
        private const val TAG = "CourseDetailViewModel"
    }

    private val _course = MutableStateFlow<Course?>(null)
    val course: StateFlow<Course?> = _course.asStateFlow()

    private val _writeState = MutableStateFlow<DetailWriteState?>(null)
    internal val writeState = _writeState.asStateFlow()

    // 底部弹层也使用这些入口。保存中仍显示原对话框，直到数据库确认成功。
    private fun dialogVisible(action: DetailAction) = writeState.map {
        it?.action == action && it.status != DetailWriteStatus.Succeeded
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val showDeleteDialog = dialogVisible(DetailAction.DeleteCourse)
    val showAddExamDialog = dialogVisible(DetailAction.AddExam)

    private val _showAdjustmentDialog = MutableStateFlow(false)
    val showAdjustmentDialog: StateFlow<Boolean> = _showAdjustmentDialog.asStateFlow()

    private val _currentSchedule = MutableStateFlow<com.wind.ggbond.classtime.data.local.entity.Schedule?>(null)
    val currentSchedule: StateFlow<com.wind.ggbond.classtime.data.local.entity.Schedule?> = _currentSchedule.asStateFlow()

    private val _currentWeekNumber = MutableStateFlow(1)
    val currentWeekNumber: StateFlow<Int> = _currentWeekNumber.asStateFlow()

    // 当前课程的考试列表
    private val _exams = MutableStateFlow<List<com.wind.ggbond.classtime.data.local.entity.Exam>>(emptyList())
    val exams: StateFlow<List<com.wind.ggbond.classtime.data.local.entity.Exam>> = _exams.asStateFlow()

    // 当前正在加载的课程 id，用于丢弃上一门课程的旧数据
    private var loadedCourseId: Long? = null
    private var loadJob: Job? = null

    fun loadCourse(courseId: Long) {
        // 配置变更重新进入同一详情时，保留进行中的写入、表单和待消费的结果。
        if (loadedCourseId == courseId && loadJob?.isActive == true) return
        // 取消上一轮 course/schedule/exams collector，避免旧课程数据回填覆盖
        loadJob?.cancel()
        if (loadedCourseId != courseId) {
            loadedCourseId = courseId
            _course.value = null
            _exams.value = emptyList()
            _writeState.value = null
            _showAdjustmentDialog.value = false
        }

        loadJob = viewModelScope.launch {
            launch {
                courseRepository.getCourseByIdFlow(courseId).collect {
                    if (loadedCourseId != courseId) return@collect
                    _course.value = it
                    it?.let { course ->
                        AppLogger.d(TAG, "✅ 课程已加载：${course.courseName}")
                    }
                }
            }

            // 从课表加载学期时间信息和当前周次
            launch {
                scheduleRepository.getCurrentScheduleFlow().collect { schedule ->
                    if (loadedCourseId != courseId) return@collect
                    _currentSchedule.value = schedule
                    schedule?.let {
                        _currentWeekNumber.value = DateUtils.calculateWeekNumber(it.startDate)
                    }
                }
            }

            // 加载该课程的考试列表
            launch {
                try {
                    examRepository.getExamsByCourse(courseId)
                        .catch { e ->
                            AppLogger.e("CourseDetailViewModel", "Error loading exams for course $courseId", e)
                            emit(emptyList())
                        }
                        .collect { examList ->
                            if (loadedCourseId != courseId) return@collect
                            _exams.value = examList
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.e("CourseDetailViewModel", "Error in exam collection", e)
                    if (loadedCourseId == courseId) {
                        _exams.value = emptyList()
                    }
                }
            }
        }
    }

    fun showAddExamDialog() = showDialog(DetailAction.AddExam)
    fun hideAddExamDialog() = dismissDialog(DetailAction.AddExam)
    fun showDeleteDialog() = showDialog(DetailAction.DeleteCourse)
    fun hideDeleteDialog() = dismissDialog(DetailAction.DeleteCourse)
    fun showDeleteExamDialog(examId: Long) {
        if (_exams.value.none { it.id == examId }) return
        showDialog(DetailAction.DeleteExam, examId)
    }
    fun hideDeleteExamDialog() = dismissDialog(DetailAction.DeleteExam)
    fun cancelCourseUpdate() = dismissDialog(DetailAction.UpdateCourse)

    private fun showDialog(action: DetailAction, examId: Long? = null) {
        val course = _course.value?.takeIf { it.id == loadedCourseId } ?: return
        val previous = _writeState.value
        if (previous != null && previous.status != DetailWriteStatus.Succeeded) return
        _writeState.value = DetailWriteState(course.id, action, examId = examId)
    }

    private fun dismissDialog(action: DetailAction) {
        val current = _writeState.value ?: return
        if (current.action == action && current.canSubmit) _writeState.value = null
    }

    fun deleteExam(examId: Long) {
        val courseId = _course.value?.id ?: return
        submit(DetailAction.DeleteExam, courseId, examId = examId) {
            examRepository.deleteById(examId)
        }
    }

    fun saveExam(exam: Exam) {
        submit(DetailAction.AddExam, exam.courseId, exam) {
            check(examRepository.insert(exam) > 0L) { "未取得新增考试的记录编号" }
        }
    }

    fun deleteCourse(courseId: Long? = loadedCourseId) {
        val course = _course.value?.takeIf { it.id == courseId } ?: return
        submit(DetailAction.DeleteCourse, course.id) { courseUseCase.deleteCourse(course) }
    }

    private fun submit(
        action: DetailAction,
        courseId: Long,
        examDraft: Exam? = null,
        examId: Long? = null,
        courseDraft: Course? = null,
        persist: suspend () -> Unit
    ) {
        val current = _writeState.value ?: return
        if (current.courseId != courseId || current.action != action || current.examId != examId || !current.canSubmit) return
        if (loadedCourseId != courseId || _course.value?.id != courseId) return

        // 点击时即锁定本次提交，不等界面重组或协程开始执行。
        val saving = current.copy(status = DetailWriteStatus.Saving, examDraft = examDraft, courseDraft = courseDraft)
        _writeState.value = saving
        viewModelScope.launch {
            val status = try {
                persist()
                ensureActive()
                DetailWriteStatus.Succeeded
            } catch (e: CancellationException) {
                if (_writeState.value === saving) {
                    _writeState.value = saving.copy(status = DetailWriteStatus.Editing)
                }
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, when (action) {
                    DetailAction.DeleteCourse -> "删除课程失败"
                    DetailAction.DeleteExam -> "删除考试失败"
                    DetailAction.AddExam -> "添加考试失败"
                    DetailAction.UpdateCourse -> "保存课程失败"
                }, e)
                DetailWriteStatus.Failed
            }
            // 切到别的课程再切回来时，即使课程编号相同也不能接收上次详情的结果。
            if (_writeState.value === saving) _writeState.value = saving.copy(status = status)
        }
    }

    internal fun consumeSuccess(result: DetailWriteState): Boolean {
        if (result.status != DetailWriteStatus.Succeeded || _writeState.value !== result) return false
        _writeState.value = null
        return true
    }

    internal fun resumeExamEditing(result: DetailWriteState): Boolean {
        if (result.action != DetailAction.AddExam || result.status != DetailWriteStatus.Failed ||
            _writeState.value !== result
        ) return false
        _writeState.value = result.copy(status = DetailWriteStatus.Editing)
        return true
    }

    fun showAdjustmentDialog() {
        _showAdjustmentDialog.value = true
    }

    fun hideAdjustmentDialog() {
        _showAdjustmentDialog.value = false
    }

    /**
     * 更新课程信息（全字段保存）
     * @return 是否接受本次提交；最终写入结果由 writeState 提供。
     */
    fun updateCourse(
        courseName: String,
        teacher: String,
        classroom: String,
        note: String,
        dayOfWeek: Int,
        startSection: Int,
        sectionCount: Int,
        weeks: List<Int>,
        color: String,
        credit: Float,
        courseCode: String
    ): Boolean {
        // 只更新当前已加载课程的数据，避免保存到上一门课程
        val currentCourse = _course.value?.takeIf { it.id == loadedCourseId } ?: return false
        val activeWrite = _writeState.value
        if (activeWrite != null && (activeWrite.action != DetailAction.UpdateCourse || !activeWrite.canSubmit)) return false

        // 验证必填字段
        if (courseName.isBlank()) {
            AppLogger.w(TAG, "⚠️ 课程名称不能为空")
            return false
        }
        // 验证时间范围
        if (dayOfWeek !in 1..7) {
            AppLogger.w(TAG, "⚠️ 星期必须在1-7之间")
            return false
        }
        if (startSection < 1) {
            AppLogger.w(TAG, "⚠️ 开始节次必须大于等于1")
            return false
        }
        if (sectionCount < 1) {
            AppLogger.w(TAG, "⚠️ 持续节数必须大于等于1")
            return false
        }
        val maxSec = com.wind.ggbond.classtime.util.Constants.Course.MAX_SECTION_NUMBER
        if (startSection > maxSec || (startSection + sectionCount - 1) > maxSec) {
            AppLogger.w(TAG, "⚠️ 节次范围超出限制（最大${maxSec}节）")
            return false
        }
        if (weeks.isEmpty()) {
            AppLogger.w(TAG, "⚠️ 周次不能为空")
            return false
        }

        // 修改节次/星期时清空旧自定义时钟，避免换节后残留错位的上下课时间
        val timingChanged = currentCourse.dayOfWeek != dayOfWeek ||
            currentCourse.startSection != startSection ||
            currentCourse.sectionCount != sectionCount

        // 创建更新后的课程对象（全字段）
        val updatedCourse = currentCourse.copy(
            courseName = courseName,
            teacher = teacher,
            classroom = classroom,
            note = note,
            dayOfWeek = dayOfWeek,
            startSection = startSection,
            sectionCount = sectionCount,
            weeks = weeks,
            weekExpression = WeekParser.formatWeekList(weeks),
            color = color,
            credit = credit,
            courseCode = courseCode,
            customStartTime = if (timingChanged) null else currentCourse.customStartTime,
            customEndTime = if (timingChanged) null else currentCourse.customEndTime,
            updatedAt = System.currentTimeMillis()
        )

        if (activeWrite == null) {
            _writeState.value = DetailWriteState(currentCourse.id, DetailAction.UpdateCourse)
        }
        submit(DetailAction.UpdateCourse, currentCourse.id, courseDraft = updatedCourse) {
            // 冲突仍只作提示，不改变原先允许重叠课程的保存契约。
            if (checkTimeConflict(currentCourse.id, dayOfWeek, startSection, sectionCount, weeks)) {
                AppLogger.w(TAG, "⚠️ 检测到时间冲突，但仍允许保存")
            }
            courseUseCase.updateCourse(updatedCourse)
        }

        return true
    }

    /**
     * 检查时间冲突
     * @return 是否有冲突
     */
    private suspend fun checkTimeConflict(
        courseId: Long,
        dayOfWeek: Int,
        startSection: Int,
        sectionCount: Int,
        weeks: List<Int>
    ): Boolean {
        return try {
            // 获取当前课程信息以获取scheduleId
            val currentCourse = _course.value ?: return false

            // 使用CourseRepository的detectConflictWithWeeks方法检测冲突
            val conflicts = courseRepository.detectConflictWithWeeks(
                scheduleId = currentCourse.scheduleId,
                dayOfWeek = dayOfWeek,
                startSection = startSection,
                sectionCount = sectionCount,
                weeks = weeks,
                excludeCourseId = courseId
            )

            if (conflicts.isNotEmpty()) {
                AppLogger.w(TAG, "⚠️ 检测到时间冲突，与以下课程冲突：")
                conflicts.forEach { conflictCourse ->
                    AppLogger.w(TAG, "  - ${conflictCourse.courseName} (星期${dayOfWeek}, 第${conflictCourse.startSection}-${conflictCourse.startSection + conflictCourse.sectionCount - 1}节)")
                }
                true
            } else {
                AppLogger.d(TAG, "✅ 未检测到时间冲突")
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "❌ 冲突检测失败", e)
            false
        }
    }
}
