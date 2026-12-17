package com.wind.ggbond.classtime.ui.screen.main

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import androidx.datastore.preferences.core.edit
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseCardStyleRepository
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.usecase.AdjustmentUseCase
import com.wind.ggbond.classtime.domain.usecase.ClipboardUseCase
import com.wind.ggbond.classtime.domain.usecase.CourseUseCase
import com.wind.ggbond.classtime.domain.usecase.ExamUseCase
import com.wind.ggbond.classtime.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.wind.ggbond.classtime.util.AppLogger
import javax.inject.Inject

@Immutable
data class WeekCoursesData(
    val weekNumber: Int,
    val coursesMap: Map<Int, List<Course>>
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val courseUseCase: CourseUseCase,
    private val adjustmentUseCase: AdjustmentUseCase,
    private val examUseCase: ExamUseCase,
    private val clipboardUseCase: ClipboardUseCase,
    private val scheduleRepository: ScheduleRepository,
    private val classTimeRepository: ClassTimeRepository,
    private val cardStyleRepository: CourseCardStyleRepository,
    private val alarmScheduler: IAlarmScheduler
) : ViewModel() {
    
    companion object {
        private const val TAG = "MainViewModel"
    }
    
    private val _currentSchedule = MutableStateFlow<Schedule?>(null)
    val currentSchedule: StateFlow<Schedule?> = _currentSchedule.asStateFlow()
    
    private val _currentWeekNumber = MutableStateFlow(1)
    val currentWeekNumber: StateFlow<Int> = _currentWeekNumber.asStateFlow()
    
    private val _actualWeekNumber = MutableStateFlow(1)
    val actualWeekNumber: StateFlow<Int> = _actualWeekNumber.asStateFlow()
    
    private val _courses = MutableStateFlow<List<Course>>(emptyList())
    val courses: StateFlow<List<Course>> = _courses.asStateFlow()
    
    private val _adjustments = MutableStateFlow<List<CourseAdjustment>>(emptyList())
    val adjustments: StateFlow<List<CourseAdjustment>> = _adjustments.asStateFlow()
    
    private val _adjustmentMap = MutableStateFlow<Map<String, CourseAdjustment>>(emptyMap())
    
    val examsByWeek: StateFlow<Map<Int, List<Exam>>> = combine(
        _courses,
        examUseCase.getExamsByWeekRangeFlow(1, 30)
    ) { courses, exams ->
        val courseIds = courses.mapTo(HashSet(courses.size), Course::id)
        exams.asSequence()
            .filter { it.courseId in courseIds && it.dayOfWeek != null && it.startSection != null }
            .groupBy(Exam::weekNumber)
    }.catch { error ->
        AppLogger.e(TAG, "读取课表考试失败", error)
        emit(emptyMap())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun isAdjustedCourse(courseId: Long, weekNumber: Int, dayOfWeek: Int, startSection: Int): CourseAdjustment? {
        val key = "${courseId}_${weekNumber}_${dayOfWeek}_${startSection}"
        return _adjustmentMap.value[key]
    }
    
    val classTimes = _currentSchedule.map { it?.classTimeConfigName ?: "default" }.distinctUntilChanged()
        .flatMapLatest(classTimeRepository::getClassTimesByConfig)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    
    private val classTimeDataStore = DataStoreManager.getClassTimeDataStore(context)
    
    private val _displayMode = MutableStateFlow(DataStoreManager.ClassTimeKeys.DEFAULT_DISPLAY_MODE_ADAPTIVE)
    val displayMode: StateFlow<Boolean> = _displayMode.asStateFlow()
    
    private val viewModeKey = DataStoreManager.ClassTimeKeys.VIEW_MODE_KEY
    private val _viewMode = MutableStateFlow(0)
    val viewMode: StateFlow<Int> = _viewMode.asStateFlow()
    
    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()
    
    val clipboard: StateFlow<Pair<Course, Int>?> = clipboardUseCase.clipboard
    internal val courseWidths = cardStyleRepository.widths.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    val showClipboardImport: StateFlow<Boolean> = clipboardUseCase.showClipboardImport
    val clipboardImportResult: StateFlow<String?> = clipboardUseCase.clipboardImportResult
    
    internal val timetable = combine(_courses, _adjustments, _currentSchedule, classTimes) { courses, changes, schedule, times ->
        schedule?.let { com.wind.ggbond.classtime.domain.usecase.TimetableResolver(it, courses, changes, times) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val weekCourses = timetable.map { resolver ->
        (1..(resolver?.schedule?.totalWeeks ?: 0)).associateWith { week ->
            resolver!!.week(week).map { it.course }.groupBy(Course::dayOfWeek)
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val coursesForCurrentWeek: StateFlow<Map<Int, List<Course>>> = combine(weekCourses, _currentWeekNumber) { weeks, week ->
        weeks[week].orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private var courseLoadJob: kotlinx.coroutines.Job? = null
    private var adjustmentLoadJob: kotlinx.coroutines.Job? = null
    
    private var _lastDeletedSnapshot: Triple<Course, Int, Boolean>? = null
    
    init {
        loadCurrentSchedule()
        loadDisplayMode()
        
        viewModelScope.launch {
            _currentSchedule.first { it != null }
            _courses.first { it.isNotEmpty() }
            
            val currentWeek = _currentWeekNumber.value
            AppLogger.d(TAG, "ViewModel初始化：开始预加载周次 $currentWeek 及相邻周")
            
            courseUseCase.preloadAdjacentWeeks(_courses.value, currentWeek, _currentSchedule.value?.totalWeeks ?: 20)
            
            AppLogger.d(TAG, "ViewModel初始化：预加载完成")
        }
    }
    
    private fun loadCurrentSchedule() {
        viewModelScope.launch {
            scheduleRepository.getCurrentScheduleFlow().collect { schedule ->
                AppLogger.d(TAG, "当前课表变化: ${schedule?.name} (ID=${schedule?.id})")
                _currentSchedule.value = schedule
                schedule?.let {
                    AppLogger.d(TAG, "=== 课表信息加载 ===")
                    AppLogger.d(TAG, "课表名称: ${it.name}")
                    AppLogger.d(TAG, "开始日期: ${it.startDate}")
                    AppLogger.d(TAG, "结束日期: ${it.endDate}")
                    AppLogger.d(TAG, "总周数: ${it.totalWeeks}")
                    
                    val calculatedWeek = com.wind.ggbond.classtime.domain.usecase.timetableWeek(it.startDate, LocalDate.now())
                    AppLogger.d(TAG, "计算的周次: $calculatedWeek")
                    
                    val safeWeekNumber = if (calculatedWeek < 1 || calculatedWeek > 30) {
                        AppLogger.w(TAG, "计算的周次异常: $calculatedWeek，使用默认值1")
                        1
                    } else {
                        calculatedWeek
                    }
                    _currentWeekNumber.value = safeWeekNumber
                    _actualWeekNumber.value = safeWeekNumber
                    AppLogger.d(TAG, "最终使用周次: $safeWeekNumber")
                    AppLogger.d(TAG, "==================")
                    
                    loadCourses(it.id)
                }
            }
        }
    }
    
    private fun loadDisplayMode() {
        viewModelScope.launch {
            classTimeDataStore.data.collect { preferences ->
                _viewMode.value = (preferences[viewModeKey] ?: 0).coerceIn(0, 2)
                _displayMode.value = preferences[DataStoreManager.ClassTimeKeys.DISPLAY_MODE_KEY]
                    ?: DataStoreManager.ClassTimeKeys.DEFAULT_DISPLAY_MODE_ADAPTIVE
            }
        }
    }
    
    private fun loadCourses(scheduleId: Long) {
        courseLoadJob?.cancel()
        adjustmentLoadJob?.cancel()
        
        _courses.value = emptyList()
        _adjustments.value = emptyList()
        courseUseCase.clearCache()
        
        courseLoadJob = viewModelScope.launch {
            AppLogger.d(TAG, "开始加载课表 ID=$scheduleId 的课程")
            courseUseCase.getCoursesBySchedule(scheduleId).collect { courseList ->
                AppLogger.d(TAG, "✓ 加载到 ${courseList.size} 门课程")
                courseList.forEachIndexed { index, course ->
                    AppLogger.d(TAG, "课程$index: ${course.courseName} (星期${course.dayOfWeek}, 第${course.startSection}节, 周次${course.weeks}, 周次类型=${course.weeks::class.simpleName})")
                    if (course.weeks.isNotEmpty()) {
                        val firstWeek = course.weeks.first()
                        AppLogger.d(TAG, "  └─ 第一周: $firstWeek (类型: ${firstWeek::class.simpleName})")
                        if (firstWeek is String) {
                            AppLogger.w(TAG, "  ⚠️ 周次数据类型错误：期望Int，实际String")
                        }
                    }
                }
                _courses.value = courseList
                courseUseCase.clearCache()
            }
        }
        
        adjustmentLoadJob = viewModelScope.launch {
            adjustmentUseCase.getAdjustmentsBySchedule(scheduleId).collect { adjustmentList ->
                AppLogger.d(TAG, "========== 调课记录更新 ==========")
                AppLogger.d(TAG, "✓ 加载到 ${adjustmentList.size} 条调课记录")
                
                adjustmentList.forEachIndexed { index, adj ->
                    AppLogger.d(TAG, "调课记录 ${index + 1}:")
                    AppLogger.d(TAG, "  ID=${adj.id}, 课程ID=${adj.originalCourseId}")
                    AppLogger.d(TAG, "  原始: 第${adj.originalWeekNumber}周 ${DateUtils.getDayOfWeekName(adj.originalDayOfWeek)} 第${adj.originalStartSection}节")
                    AppLogger.d(TAG, "  调整: 第${adj.newWeekNumber}周 ${DateUtils.getDayOfWeekName(adj.newDayOfWeek)} 第${adj.newStartSection}节")
                    AppLogger.d(TAG, "  原因: ${adj.reason}")
                }
                
                _adjustments.value = adjustmentList
                
                val map = adjustmentUseCase.buildAdjustmentMap(adjustmentList)
                _adjustmentMap.value = map
                
                AppLogger.d(TAG, "调课数据更新，清除所有缓存")
                courseUseCase.clearCache()
                AppLogger.d(TAG, "====================================")
            }
        }
    }
    
    fun switchViewMode(mode: Int) {
        _viewMode.value = mode
        viewModelScope.launch { classTimeDataStore.edit { it[viewModeKey] = mode } }
    }
    
    fun changeWeek(weekNumber: Int) {
        val schedule = _currentSchedule.value ?: return
        if (weekNumber in 1..schedule.totalWeeks) {
            _currentWeekNumber.value = weekNumber
        }
    }
    
    fun previousWeek() {
        changeWeek(_currentWeekNumber.value - 1)
    }
    
    fun nextWeek() {
        changeWeek(_currentWeekNumber.value + 1)
    }
    
    internal suspend fun moveCourseOccurrence(source: com.wind.ggbond.classtime.ui.screen.main.components.CourseDragSource,
        target: com.wind.ggbond.classtime.ui.screen.main.components.CourseDragTarget) {
        val schedule = _currentSchedule.value ?: error("未找到当前课表")
        require(schedule.id == source.course.scheduleId && target.week in 1..schedule.totalWeeks) { "目标周次已变更" }
        val previous = isAdjustedCourse(source.course.id, source.week, source.course.dayOfWeek, source.course.startSection)
        adjustmentUseCase.moveOccurrence(source.course, source.week, previous, target.week, target.day,
            target.startSection, source.course.sectionCount)
        com.wind.ggbond.classtime.widget.WidgetRefreshHelper.refreshAllWidgets(context)
    }

    internal suspend fun resizeCourseOccurrence(source: com.wind.ggbond.classtime.ui.screen.main.components.CourseDragSource,
        result: com.wind.ggbond.classtime.ui.screen.main.components.CourseResizeResult) {
        val schedule = _currentSchedule.value ?: error("未找到当前课表")
        require(source.course.scheduleId == schedule.id && source.week in 1..schedule.totalWeeks) { "课表已变更" }
        require(courseUseCase.getCourseById(source.course.id) != null) { "课程已删除" }
        if (result.startSection != source.course.startSection || result.sectionCount != source.course.sectionCount) {
            val previous = isAdjustedCourse(source.course.id, source.week, source.course.dayOfWeek, source.course.startSection)
            adjustmentUseCase.moveOccurrence(source.course, source.week, previous, source.week, source.course.dayOfWeek,
                result.startSection, result.sectionCount)
        }
        cardStyleRepository.saveWidth(source.course.id, result.width)
        com.wind.ggbond.classtime.widget.WidgetRefreshHelper.refreshAllWidgets(context)
    }

    internal suspend fun deleteCourseFromTimetable(course: Course) {
        val canonical = courseUseCase.getCourseById(course.id) ?: error("课程已删除")
        require(canonical.scheduleId == _currentSchedule.value?.id) { "课表已变更" }
        courseUseCase.deleteCourse(canonical)
        alarmScheduler.cancelCourseReminders(canonical.id)
        cardStyleRepository.saveWidth(canonical.id, com.wind.ggbond.classtime.data.model.CourseCardWidth.Full)
        com.wind.ggbond.classtime.widget.WidgetRefreshHelper.refreshAllWidgets(context)
    }

    fun clearCache() {
        courseUseCase.clearCache()
    }
    
    fun forceRefreshCourses() {
        val scheduleId = _currentSchedule.value?.id ?: return
        courseUseCase.clearCache()
        loadCourses(scheduleId)
    }
    
    fun copyCourseToClipboard(course: Course, sourceWeekNumber: Int) {
        clipboardUseCase.copyCourse(course, sourceWeekNumber)
    }
    
    suspend fun pasteCourseFromClipboard(targetWeekNumber: Int, dayOfWeek: Int, startSection: Int): Boolean {
        val schedule = _currentSchedule.value ?: return false
        if (targetWeekNumber !in 1..schedule.totalWeeks) return false
        val result = clipboardUseCase.pasteCourse(targetWeekNumber, dayOfWeek, startSection, schedule.id)
        if (result) {
            clearCache()
            com.wind.ggbond.classtime.widget.WidgetRefreshHelper.refreshAllWidgets(context)
        }
        return result
    }
    
    fun deleteCourseForWeek(course: Course, weekNumber: Int) {
        viewModelScope.launch {
            try {
                val result = courseUseCase.deleteCourseForWeek(course, weekNumber)
                _lastDeletedSnapshot = Triple(result.originalCourse, result.weekNumber, result.wasFullDelete)
                forceRefreshCourses()
            } catch (e: Exception) {
                AppLogger.e(TAG, "删除课程失败", e)
                _lastDeletedSnapshot = null
            }
        }
    }

    fun undoLastDelete() {
        val snapshot = _lastDeletedSnapshot ?: return
        val (originalCourse, weekNumber, wasFullDelete) = snapshot
        _lastDeletedSnapshot = null

        viewModelScope.launch {
            try {
                courseUseCase.undoDeleteCourse(originalCourse, weekNumber, wasFullDelete)
                forceRefreshCourses()
            } catch (e: Exception) {
                AppLogger.e(TAG, "撤销删除失败", e)
            }
        }
    }
    
    fun getLastDeletedCourseName(): String? {
        return _lastDeletedSnapshot?.first?.courseName
    }
    
    fun clearClipboard() {
        clipboardUseCase.clearClipboard()
    }
    
    fun showClipboardImport() {
        clipboardUseCase.showClipboardImport()
    }
    
    fun hideClipboardImport() {
        clipboardUseCase.hideClipboardImport()
    }
    
    suspend fun importFromClipboard(
        clipboardText: String,
        targetWeekNumber: Int,
        targetDayOfWeek: Int,
        targetStartSection: Int
    ): String {
        val schedule = _currentSchedule.value
        if (schedule == null) {
            return "未选择课表"
        }
        
        val result = clipboardUseCase.importFromClipboard(
            clipboardText,
            targetWeekNumber,
            targetDayOfWeek,
            targetStartSection,
            schedule.id
        )
        
        viewModelScope.launch {
            courseUseCase.clearCache()
        }
        
        return result
    }
    
    fun clearClipboardImportResult() {
        clipboardUseCase.clearClipboardImportResult()
    }
    
    fun updateCurrentSchedule(name: String, startDate: LocalDate, totalWeeks: Int) {
        viewModelScope.launch {
            try {
                val schedule = _currentSchedule.value ?: return@launch
                
                val endDate = startDate.plusWeeks(totalWeeks.toLong()).minusDays(1)
                
                val updatedSchedule = schedule.copy(
                    name = name,
                    startDate = startDate,
                    endDate = endDate,
                    totalWeeks = totalWeeks,
                    updatedAt = System.currentTimeMillis()
                )
                
                scheduleRepository.updateSchedule(updatedSchedule)
                
                courseUseCase.clearCache()
                
                AppLogger.d(TAG, "✅ 课表更新成功: $name, 起始日期=$startDate, 总周数=$totalWeeks")
            } catch (e: Exception) {
                AppLogger.e(TAG, "更新课表失败", e)
            }
        }
    }
}
