package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.components.ScheduleSelectionState
import com.wind.ggbond.classtime.ui.components.checkScheduleState
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.CourseDisplayFormatter
import com.wind.ggbond.classtime.util.DateUtils
import com.wind.ggbond.classtime.util.TextCourseParser
import com.wind.ggbond.classtime.util.WeekParser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

private val batchIdSequence = AtomicLong(System.currentTimeMillis() * 1000L)

internal fun nextBatchEntityId(): Long = batchIdSequence.incrementAndGet()

/**
 * 单个时间段数据模型
 * 表示一门课程在某个星期、某个节次（或自定义具体起止时间）的上课安排。
 */
data class TimeSlot(
    val id: Long = nextBatchEntityId(),
    val dayOfWeek: Int = 1,
    val startSection: Int = 1,
    val sectionCount: Int = 2,
    val classroom: String = "",
    val customWeeks: List<Int> = emptyList(),
    val customStartTime: LocalTime? = null,
    val customEndTime: LocalTime? = null
) {
    val endSection: Int get() = startSection + sectionCount - 1
    val hasCustomClock: Boolean get() = customStartTime != null && customEndTime != null
}

/**
 * 新增时间段插入列表头部，因此头部即最新时间段。
 * 抽成纯函数供界面与单元测试共用，避免展开逻辑与列表顺序脱节。
 */
internal fun latestTimeSlotId(timeSlots: List<TimeSlot>): Long? = timeSlots.firstOrNull()?.id

/**
 * 单门课程草稿数据模型
 * 包含基础信息和多个时间段；提醒策略在保存时统一继承全局设置。
 */
data class BatchCourseItem(
    val id: Long = nextBatchEntityId(),
    val courseName: String = "",
    val teacher: String = "",
    val defaultClassroom: String = "",
    val credit: Float? = null,
    val courseType: String? = null,
    val courseCode: String = "",
    val weeks: List<Int> = emptyList(),
    val timeSlots: List<TimeSlot> = emptyList(),
    val note: String = "",
    val isExpanded: Boolean = true
)

/**
 * 批量保存目标课表选择
 */
sealed class BatchSaveTarget {
    /** 合并追加到当前课表 */
    data object MergeCurrent : BatchSaveTarget()

    /** 新建课表并设为当前，继承当前课表作息配置 */
    data class CreateNew(
        val name: String,
        val startDate: LocalDate,
        val totalWeeks: Int
    ) : BatchSaveTarget()
}

data class SuggestedScheduleDefaults(
    val name: String,
    val startDate: LocalDate,
    val quickNames: List<String>
)

internal fun suggestNextScheduleDefaults(
    currentSchedule: Schedule?,
    now: LocalDate = LocalDate.now()
): SuggestedScheduleDefaults {
    fun firstMondayOf(year: Int, month: Int): LocalDate {
        var d = LocalDate.of(year, month, 1)
        while (d.dayOfWeek != java.time.DayOfWeek.MONDAY) {
            d = d.plusDays(1)
        }
        return d
    }

    val year = now.year
    val month = now.monthValue
    val isSpringNow = month in 2..7
    val baseName = when {
        isSpringNow -> "${year - 1}-${year}学年第二学期"
        month == 1 -> "${year - 1}-${year}学年第一学期"
        else -> "${year}-${year + 1}学年第一学期"
    }
    val baseStart = when {
        isSpringNow -> firstMondayOf(year, 3)
        month == 1 -> firstMondayOf(year - 1, 9)
        else -> firstMondayOf(year, 9)
    }

    val nextName: String
    val nextStart: LocalDate
    if (isSpringNow) {
        nextName = "${year}-${year + 1}学年第一学期"
        nextStart = firstMondayOf(year, 9)
    } else if (month == 1) {
        nextName = "${year - 1}-${year}学年第二学期"
        nextStart = firstMondayOf(year, 3)
    } else {
        nextName = "${year}-${year + 1}学年第二学期"
        nextStart = firstMondayOf(year + 1, 3)
    }

    val sameAsCurrent = currentSchedule?.name?.trim() == baseName
    val chosenName = if (sameAsCurrent) nextName else baseName
    val chosenStart = if (sameAsCurrent) nextStart else baseStart

    val quickNames = listOf(
        chosenName,
        if (sameAsCurrent) baseName else nextName,
        "${year}-${year + 1}学年第一学期",
        "${year}-${year + 1}学年第二学期",
        "${year - 1}-${year}学年第二学期"
    ).distinct().take(4)

    return SuggestedScheduleDefaults(
        name = chosenName,
        startDate = chosenStart,
        quickNames = quickNames
    )
}

/**
 * 批量创建保存状态
 */
sealed class BatchSaveState {
    object Idle : BatchSaveState()
    data class Saving(val message: String) : BatchSaveState()
    data class Success(
        val courseCount: Int,
        val recordCount: Int,
        val warning: String? = null,
        val createdScheduleName: String? = null
    ) : BatchSaveState()
    data class Error(val message: String) : BatchSaveState()
}

/**
 * 实时草稿持久化状态
 */
sealed class BatchDraftStatus {
    object Idle : BatchDraftStatus()
    object Saving : BatchDraftStatus()
    data class Saved(val updatedAt: Long) : BatchDraftStatus()
    data class Restored(val courseCount: Int) : BatchDraftStatus()
}

/**
 * 冲突类型枚举
 */
enum class ConflictType {
    INTERNAL_SLOT_CONFLICT,
    BATCH_COURSE_CONFLICT,
    SCHEDULE_CONFLICT;

    /** 是否属于待添加批次内部冲突（即使新建课表也必须先解决） */
    val isBatchInternal: Boolean
        get() = this == INTERNAL_SLOT_CONFLICT || this == BATCH_COURSE_CONFLICT
}

/**
 * 冲突详情信息
 */
data class ConflictInfo(
    val conflictType: ConflictType,
    val conflictingSlot: TimeSlot? = null,
    val conflictingCourseName: String = "",
    val conflictingCourseId: Long = 0,
    val conflictWeeks: List<Int> = emptyList(),
    val conflictSections: IntRange = IntRange.EMPTY,
    val dayOfWeek: Int = 0,
    val message: String = ""
)

data class BatchValidationFailure(
    val message: String,
    val targetCourseId: Long? = null,
    val targetSlotId: Long? = null
)

data class ClipboardImportResult(
    val importedCount: Int,
    val firstCourseId: Long?,
    val message: String
)

/**
 * 批量添加课程 ViewModel
 *
 * 职责：
 * - 单页聚合管理多门课程及其时间段（新课程/新时间段均插入头部，配合三段联动动画）
 * - 支持按需自定义具体起止时间（LocalTime）与作息时间实时预览
 * - 实时冲突检测（课程内、批次间、课表已有课程，兼容自定义时钟时段重叠）
 * - 实时自动持久化草稿（防抖 + 退页 flush）与自动恢复
 * - 批量写入时统一继承全局课程提醒配置，不再提供单门课程提醒开关
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class BatchCourseCreateViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val courseRepository: CourseRepository,
    private val scheduleRepository: ScheduleRepository,
    private val reminderScheduler: IAlarmScheduler,
    private val textCourseParser: TextCourseParser,
    private val classTimeRepository: ClassTimeRepository,
    private val themes: BackgroundThemeManager,
    private val draftStorage: BatchCourseDraftStorage
) : ViewModel() {

    companion object {
        private const val TAG = "BatchCourseCreate"
        private const val DRAFT_DEBOUNCE_MS = 250L
    }

    private val _courseItems = MutableStateFlow<List<BatchCourseItem>>(emptyList())
    val courseItems: StateFlow<List<BatchCourseItem>> = _courseItems.asStateFlow()

    private val _saveState = MutableStateFlow<BatchSaveState>(BatchSaveState.Idle)
    val saveState: StateFlow<BatchSaveState> = _saveState.asStateFlow()

    private val _draftStatus = MutableStateFlow<BatchDraftStatus>(BatchDraftStatus.Idle)
    val draftStatus: StateFlow<BatchDraftStatus> = _draftStatus.asStateFlow()

    private val _scheduleState = MutableStateFlow<ScheduleSelectionState>(ScheduleSelectionState.Loading)
    val scheduleState: StateFlow<ScheduleSelectionState> = _scheduleState.asStateFlow()

    private val _currentSchedule = MutableStateFlow<Schedule?>(null)
    val currentSchedule: StateFlow<Schedule?> = _currentSchedule.asStateFlow()

    private val _existingCourseCount = MutableStateFlow(0)
    val existingCourseCount: StateFlow<Int> = _existingCourseCount.asStateFlow()

    private val _totalWeeks = MutableStateFlow(20)
    val totalWeeks: StateFlow<Int> = _totalWeeks.asStateFlow()

    private val _classTimes = MutableStateFlow<List<ClassTime>>(emptyList())
    val classTimes: StateFlow<List<ClassTime>> = _classTimes.asStateFlow()

    private val _maxSectionCount = MutableStateFlow(14)
    val maxSectionCount: StateFlow<Int> = _maxSectionCount.asStateFlow()

    private val _courseColorPreviewMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val courseColorPreviewMap: StateFlow<Map<String, String>> = _courseColorPreviewMap.asStateFlow()

    private val _slotConflicts = MutableStateFlow<Map<Long, ConflictInfo>>(emptyMap())
    val slotConflicts: StateFlow<Map<Long, ConflictInfo>> = _slotConflicts.asStateFlow()

    private val _animatingCourseId = MutableStateFlow<Long?>(null)
    val animatingCourseId: StateFlow<Long?> = _animatingCourseId.asStateFlow()

    private val _animatingSlotId = MutableStateFlow<Long?>(null)
    val animatingSlotId: StateFlow<Long?> = _animatingSlotId.asStateFlow()

    private val _showClipboardImport = MutableStateFlow(false)
    val showClipboardImport: StateFlow<Boolean> = _showClipboardImport.asStateFlow()

    private var existingScheduleCourses: List<Course> = emptyList()
    private var loadedScheduleId: Long? = null
    private var draftAutoSaveReady = false
    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        checkCurrentScheduleState()
        startDraftAutoSave()
    }

    // ===================== 课表状态与草稿恢复 =====================

    private fun checkCurrentScheduleState() {
        viewModelScope.launch {
            try {
                val schedule = scheduleRepository.getCurrentSchedule()
                val state = checkScheduleState(schedule)
                _scheduleState.value = state
                if (state is ScheduleSelectionState.Ready && schedule != null) {
                    onScheduleReady(schedule)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w(TAG, "检查课表状态失败: ${e.message}")
                _scheduleState.value = ScheduleSelectionState.NeedCreate
            }
        }
    }

    private suspend fun onScheduleReady(schedule: Schedule) {
        _currentSchedule.value = schedule
        _totalWeeks.value = schedule.totalWeeks.coerceAtLeast(1)

        try {
            val times = classTimeRepository.getClassTimesBySchedule(schedule.id)
                .ifEmpty { classTimeRepository.getClassTimesByConfigSync() }
            _classTimes.value = times
            _maxSectionCount.value = times.maxOfOrNull { it.sectionNumber }?.coerceAtLeast(1) ?: 14
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "获取课表作息失败: ${e.message}")
        }

        existingScheduleCourses = try {
            courseRepository.getAllCoursesBySchedule(schedule.id).first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(TAG, "获取已有课程失败: ${e.message}")
            emptyList()
        }
        _existingCourseCount.value = existingScheduleCourses.map { it.courseName }.distinct().size

        if (loadedScheduleId != schedule.id) {
            loadedScheduleId = schedule.id
            val restored = draftStorage.load(schedule.id)
            if (restored.isNotEmpty()) {
                val normalized = if (restored.none { it.isExpanded }) {
                    restored.mapIndexed { idx, item -> item.copy(isExpanded = idx == 0) }
                } else {
                    restored
                }
                _courseItems.value = normalized
                _draftStatus.value = BatchDraftStatus.Restored(normalized.size)
            }
            draftAutoSaveReady = true
        }

        refreshDerivedStates()
    }

    private fun startDraftAutoSave() {
        viewModelScope.launch {
            _courseItems
                .drop(1)
                .debounce(DRAFT_DEBOUNCE_MS)
                .collect { items ->
                    val scheduleId = _currentSchedule.value?.id ?: return@collect
                    if (!draftAutoSaveReady || _saveState.value is BatchSaveState.Success) return@collect
                    _draftStatus.value = BatchDraftStatus.Saving
                    val ts = withContext(Dispatchers.IO) {
                        draftStorage.save(scheduleId, items)
                    }
                    _draftStatus.value = if (items.isEmpty()) BatchDraftStatus.Idle else BatchDraftStatus.Saved(ts)
                }
        }
    }

    /**
     * 立即将当前草稿落盘（页面退后台 / 返回退出 / ViewModel 销毁时调用）。
     */
    fun flushDraftNow() {
        val scheduleId = _currentSchedule.value?.id ?: return
        if (!draftAutoSaveReady || _saveState.value is BatchSaveState.Success) return
        val snapshot = _courseItems.value
        flushScope.launch {
            withContext(NonCancellable) {
                draftStorage.save(scheduleId, snapshot)
            }
        }
    }

    override fun onCleared() {
        flushDraftNow()
        super.onCleared()
    }

    fun clearDraft() {
        _courseItems.value = emptyList()
        _slotConflicts.value = emptyMap()
        _animatingCourseId.value = null
        _animatingSlotId.value = null
        _draftStatus.value = BatchDraftStatus.Idle
        viewModelScope.launch(Dispatchers.IO) {
            draftStorage.clear()
        }
        refreshPreviewColors()
    }

    fun createSchedule(name: String, startDate: LocalDate, totalWeeks: Int) {
        viewModelScope.launch {
            try {
                val endDate = startDate.plusWeeks(totalWeeks.toLong()).minusDays(1)
                val schedule = Schedule(
                    name = name,
                    startDate = startDate,
                    endDate = endDate,
                    totalWeeks = totalWeeks
                )
                val scheduleId = scheduleRepository.insertCurrentSchedule(schedule)
                val created = scheduleRepository.getScheduleById(scheduleId) ?: schedule.copy(id = scheduleId)
                AppLogger.d(TAG, "创建课表成功: $name, ID: $scheduleId")
                _scheduleState.value = ScheduleSelectionState.Ready
                onScheduleReady(created)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "创建课表失败", e)
                _saveState.value = BatchSaveState.Error("创建课表失败：${e.message}")
            }
        }
    }

    fun confirmUseExpiredSchedule() {
        val expiredSchedule = (_scheduleState.value as? ScheduleSelectionState.Expired)?.schedule
        _scheduleState.value = ScheduleSelectionState.Ready
        if (expiredSchedule != null) {
            viewModelScope.launch { onScheduleReady(expiredSchedule) }
        }
    }

    fun switchToCreateNewSchedule() {
        _scheduleState.value = ScheduleSelectionState.NeedCreate
    }

    // ===================== 课程级操作（三段动画接口） =====================

    /**
     * 收缩所有已有课程卡片（三段动画阶段 a）
     */
    fun collapseAllCourses() {
        _courseItems.value = _courseItems.value.map {
            if (it.isExpanded) it.copy(isExpanded = false) else it
        }
    }

    /**
     * 在列表头部添加新课程（初始折叠态，三段动画阶段 b，配合 LazyColumn animateItem 产生向下挤压效果）
     */
    fun addCourseCollapsed(
        courseName: String,
        teacher: String = "",
        defaultClassroom: String = "",
        credit: Float? = null,
        courseType: String? = null,
        note: String = ""
    ): Long {
        val newItem = BatchCourseItem(
            id = nextBatchEntityId(),
            courseName = courseName.trim(),
            teacher = teacher.trim(),
            defaultClassroom = defaultClassroom.trim(),
            credit = credit?.takeIf { it > 0f },
            courseType = courseType?.takeIf { it.isNotBlank() },
            timeSlots = emptyList(),
            note = note.trim(),
            isExpanded = false
        )
        _animatingCourseId.value = newItem.id
        _courseItems.value = listOf(newItem) + _courseItems.value
        refreshDerivedStates()
        return newItem.id
    }

    /**
     * 展开指定课程卡片（三段动画阶段 c）
     */
    fun expandCourse(courseId: Long) {
        _courseItems.value = _courseItems.value.map {
            if (it.id == courseId) it.copy(isExpanded = true) else it
        }
    }

    /**
     * 聚焦指定课程（收起其他课程并展开目标课程）
     */
    fun focusCourse(courseId: Long) {
        _courseItems.value = _courseItems.value.map {
            it.copy(isExpanded = it.id == courseId)
        }
    }

    fun toggleCourseExpanded(courseId: Long) {
        _courseItems.value = _courseItems.value.map {
            if (it.id == courseId) it.copy(isExpanded = !it.isExpanded) else it
        }
    }

    fun clearAnimatingCourseId(courseId: Long) {
        if (_animatingCourseId.value == courseId) {
            _animatingCourseId.value = null
        }
    }

    fun clearAnimatingSlotId(slotId: Long) {
        if (_animatingSlotId.value == slotId) {
            _animatingSlotId.value = null
        }
    }

    fun updateCourseBasicInfo(
        courseId: Long,
        courseName: String,
        teacher: String,
        defaultClassroom: String,
        credit: Float?,
        courseType: String?,
        note: String
    ) {
        _courseItems.value = _courseItems.value.map { course ->
            if (course.id == courseId) {
                course.copy(
                    courseName = courseName.trim(),
                    teacher = teacher.trim(),
                    defaultClassroom = defaultClassroom.trim(),
                    credit = credit?.takeIf { it > 0f },
                    courseType = courseType?.takeIf { it.isNotBlank() },
                    note = note.trim()
                )
            } else course
        }
        refreshDerivedStates()
    }

    fun removeCourseItem(courseId: Long) {
        _courseItems.value = _courseItems.value.filter { it.id != courseId }
        if (_animatingCourseId.value == courseId) {
            _animatingCourseId.value = null
        }
        refreshDerivedStates()
    }

    // ===================== 时间段操作 =====================

    /**
     * 为指定课程在头部插入一个配置好的时间段。
     * 头部插入保证 latestTimeSlotId(timeSlots) 始终为最新时间段。
     */
    fun addTimeSlot(courseId: Long, slot: TimeSlot): Long {
        val prepared = slot.copy(
            id = nextBatchEntityId(),
            dayOfWeek = slot.dayOfWeek.coerceIn(1, 7),
            startSection = slot.startSection.coerceAtLeast(1),
            sectionCount = slot.sectionCount.coerceAtLeast(1),
            classroom = slot.classroom.trim(),
            customWeeks = slot.customWeeks.distinct().sorted()
        )
        _animatingSlotId.value = prepared.id
        _courseItems.value = _courseItems.value.map { course ->
            if (course.id == courseId) {
                course.copy(timeSlots = listOf(prepared) + course.timeSlots)
            } else course
        }
        refreshDerivedStates()
        return prepared.id
    }

    fun updateTimeSlot(courseId: Long, updatedSlot: TimeSlot) {
        val normalized = updatedSlot.copy(
            dayOfWeek = updatedSlot.dayOfWeek.coerceIn(1, 7),
            startSection = updatedSlot.startSection.coerceAtLeast(1),
            sectionCount = updatedSlot.sectionCount.coerceAtLeast(1),
            classroom = updatedSlot.classroom.trim(),
            customWeeks = updatedSlot.customWeeks.distinct().sorted()
        )
        _courseItems.value = _courseItems.value.map { course ->
            if (course.id == courseId) {
                course.copy(
                    timeSlots = course.timeSlots.map { slot ->
                        if (slot.id == normalized.id) normalized else slot
                    }
                )
            } else course
        }
        refreshDerivedStates()
    }

    fun removeTimeSlot(courseId: Long, slotId: Long) {
        _courseItems.value = _courseItems.value.map { course ->
            if (course.id == courseId) {
                course.copy(timeSlots = course.timeSlots.filter { it.id != slotId })
            } else course
        }
        if (_animatingSlotId.value == slotId) {
            _animatingSlotId.value = null
        }
        refreshDerivedStates()
    }

    /**
     * 计算新增时间段时的默认周次：优先沿用该课程最近一个时间段的周次，否则默认全周 1..totalWeeks。
     */
    fun defaultWeeksForNewSlot(courseId: Long): List<Int> {
        val course = _courseItems.value.find { it.id == courseId }
        val inherited = course?.timeSlots?.firstOrNull { it.customWeeks.isNotEmpty() }?.customWeeks
        if (!inherited.isNullOrEmpty()) return inherited
        return (1.._totalWeeks.value.coerceAtLeast(1)).toList()
    }

    /**
     * 映射某节次区间对应的作息起止时刻。
     */
    fun mappedClockRange(startSection: Int, sectionCount: Int): Pair<LocalTime?, LocalTime?> {
        val map = _classTimes.value.associateBy { it.sectionNumber }
        val endSection = startSection + sectionCount.coerceAtLeast(1) - 1
        return map[startSection]?.startTime to map[endSection]?.endTime
    }

    // ===================== 剪贴板导入 =====================

    fun openClipboardImport() {
        _showClipboardImport.value = true
    }

    fun hideClipboardImport() {
        _showClipboardImport.value = false
    }

    /**
     * 解析剪贴板课程文本并批量追加到列表顶部（按课程名合并同课多时段）。
     */
    fun importFromClipboard(clipboardText: String): ClipboardImportResult {
        if (clipboardText.isBlank()) {
            return ClipboardImportResult(0, null, "剪贴板内容为空")
        }
        val parsedList = textCourseParser.parse(clipboardText)
        if (parsedList.isEmpty()) {
            return ClipboardImportResult(0, null, "未能识别课程信息")
        }

        val defaultWeeks = (1.._totalWeeks.value.coerceAtLeast(1)).toList()
        val grouped = parsedList.groupBy { it.courseName.trim().ifBlank { "未命名课程" } }
        val importedItems = grouped.entries.mapIndexed { index, (name, entries) ->
            val first = entries.first()
            val slots = entries.mapNotNull { entry ->
                val hasTimeHint = entry.startSection > 0 || entry.weeks.isNotEmpty()
                if (!hasTimeHint) return@mapNotNull null
                val start = entry.startSection.takeIf { it > 0 } ?: 1
                val count = if (entry.startSection > 0 && entry.endSection >= entry.startSection) {
                    entry.endSection - entry.startSection + 1
                } else {
                    2
                }
                TimeSlot(
                    id = nextBatchEntityId(),
                    dayOfWeek = 1,
                    startSection = start,
                    sectionCount = count,
                    classroom = entry.classroom.trim(),
                    customWeeks = entry.weeks.ifEmpty { defaultWeeks }.distinct().sorted()
                )
            }
            BatchCourseItem(
                id = nextBatchEntityId(),
                courseName = name,
                teacher = entries.firstNotNullOfOrNull { it.teacher.trim().takeIf(String::isNotBlank) }.orEmpty(),
                defaultClassroom = entries.firstNotNullOfOrNull { it.classroom.trim().takeIf(String::isNotBlank) }.orEmpty(),
                credit = first.credit.takeIf { it > 0f },
                timeSlots = slots,
                isExpanded = index == 0
            )
        }

        val collapsedExisting = _courseItems.value.map { it.copy(isExpanded = false) }
        val firstId = importedItems.firstOrNull()?.id
        _animatingCourseId.value = firstId
        _courseItems.value = importedItems + collapsedExisting
        refreshDerivedStates()

        val slotTotal = importedItems.sumOf { it.timeSlots.size }
        val summary = if (slotTotal > 0) {
            "已导入 ${importedItems.size} 门课程（$slotTotal 个时间段，请核对上课星期）"
        } else {
            "已导入 ${importedItems.size} 门课程，请为其添加时间段"
        }
        return ClipboardImportResult(importedItems.size, firstId, summary)
    }

    // ===================== 冲突检测与预览色派生 =====================

    private fun refreshDerivedStates() {
        refreshPreviewColors()
        refreshAllSlotConflicts()
    }

    private fun refreshPreviewColors() {
        val scheduleId = _currentSchedule.value?.id ?: return
        val items = _courseItems.value
        viewModelScope.launch {
            try {
                val theme = themes.observeCourseTheme(scheduleId).first()
                val pseudoCourses = items.map { item ->
                    Course(
                        courseName = item.courseName,
                        dayOfWeek = 1,
                        startSection = 1,
                        scheduleId = scheduleId
                    )
                }
                _courseColorPreviewMap.value = WallpaperCoursePalette.colors(
                    existingScheduleCourses + pseudoCourses,
                    theme
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w(TAG, "计算课程预览色失败: ${e.message}")
            }
        }
    }

    private fun refreshAllSlotConflicts() {
        val items = _courseItems.value
        val result = linkedMapOf<Long, ConflictInfo>()
        for (course in items) {
            for (slot in course.timeSlots) {
                val conflict = checkTimeSlotConflictSync(
                    courseId = course.id,
                    excludeSlotId = slot.id,
                    candidate = slot
                )
                if (conflict != null) {
                    result[slot.id] = conflict
                }
            }
        }
        _slotConflicts.value = result
    }

    /**
     * 实时同步检测单个候选时间段的冲突（内部 → 批次 → 可选课表已有课程）。
     */
    fun checkTimeSlotConflictSync(
        courseId: Long,
        excludeSlotId: Long?,
        candidate: TimeSlot,
        includeScheduleConflicts: Boolean = true
    ): ConflictInfo? {
        val course = _courseItems.value.find { it.id == courseId } ?: return null
        if (candidate.customWeeks.isEmpty()) return null

        val classTimeMap = _classTimes.value.associateBy { it.sectionNumber }

        // 1. 课程内部时间段冲突
        for (existingSlot in course.timeSlots) {
            if (excludeSlotId != null && existingSlot.id == excludeSlotId) continue
            val conflict = checkPairConflict(
                candidate = candidate,
                existing = existingSlot,
                classTimeMap = classTimeMap
            )
            if (conflict != null) {
                return conflict.copy(
                    conflictType = ConflictType.INTERNAL_SLOT_CONFLICT,
                    conflictingSlot = existingSlot,
                    conflictingCourseName = course.courseName,
                    conflictingCourseId = course.id,
                    message = "「${course.courseName}」内部时间段冲突：${conflict.message}"
                )
            }
        }

        // 2. 批次内其他课程冲突
        for (otherCourse in _courseItems.value) {
            if (otherCourse.id == courseId) continue
            for (otherSlot in otherCourse.timeSlots) {
                val conflict = checkPairConflict(
                    candidate = candidate,
                    existing = otherSlot,
                    classTimeMap = classTimeMap
                )
                if (conflict != null) {
                    return conflict.copy(
                        conflictType = ConflictType.BATCH_COURSE_CONFLICT,
                        conflictingSlot = otherSlot,
                        conflictingCourseName = otherCourse.courseName,
                        conflictingCourseId = otherCourse.id,
                        message = "与待添加课程「${otherCourse.courseName}」冲突：${conflict.message}"
                    )
                }
            }
        }

        if (!includeScheduleConflicts) return null

        // 3. 与当前课表已有课程重叠（新建课表保存时不受影响，合并当前课表时才拦截）
        for (existingCourse in existingScheduleCourses) {
            val existingSlot = TimeSlot(
                id = existingCourse.id,
                dayOfWeek = existingCourse.dayOfWeek,
                startSection = existingCourse.startSection,
                sectionCount = existingCourse.sectionCount,
                classroom = existingCourse.classroom,
                customWeeks = existingCourse.weeks,
                customStartTime = existingCourse.customStartTime,
                customEndTime = existingCourse.customEndTime
            )
            val conflict = checkPairConflict(
                candidate = candidate,
                existing = existingSlot,
                classTimeMap = classTimeMap
            )
            if (conflict != null) {
                return conflict.copy(
                    conflictType = ConflictType.SCHEDULE_CONFLICT,
                    conflictingCourseName = existingCourse.courseName,
                    conflictingCourseId = existingCourse.id,
                    message = "与当前课表「${existingCourse.courseName}」重叠：${conflict.message}"
                )
            }
        }

        return null
    }

    private fun checkPairConflict(
        candidate: TimeSlot,
        existing: TimeSlot,
        classTimeMap: Map<Int, ClassTime>
    ): ConflictInfo? {
        if (candidate.dayOfWeek != existing.dayOfWeek) return null
        if (candidate.customWeeks.isEmpty() || existing.customWeeks.isEmpty()) return null

        val overlapWeeks = candidate.customWeeks.intersect(existing.customWeeks.toSet()).sorted()
        if (overlapWeeks.isEmpty()) return null

        val candStartSec = candidate.startSection
        val candEndSec = candidate.endSection
        val existStartSec = existing.startSection
        val existEndSec = existing.endSection

        val candStartClock = candidate.customStartTime ?: classTimeMap[candStartSec]?.startTime
        val candEndClock = candidate.customEndTime ?: classTimeMap[candEndSec]?.endTime
        val existStartClock = existing.customStartTime ?: classTimeMap[existStartSec]?.startTime
        val existEndClock = existing.customEndTime ?: classTimeMap[existEndSec]?.endTime

        val useClockCompare = (candidate.hasCustomClock || existing.hasCustomClock) &&
            candStartClock != null && candEndClock != null &&
            existStartClock != null && existEndClock != null

        val timeOverlaps: Boolean
        val conflictSections: IntRange
        val timeDesc: String

        if (useClockCompare) {
            timeOverlaps = candStartClock!!.isBefore(existEndClock!!) && existStartClock!!.isBefore(candEndClock!!)
            if (!timeOverlaps) return null
            val overlapStart = maxOf(candStartClock, existStartClock)
            val overlapEnd = minOf(candEndClock, existEndClock)
            conflictSections = maxOf(candStartSec, existStartSec)..minOf(candEndSec, existEndSec)
            timeDesc = CourseDisplayFormatter.formatClockRange(overlapStart, overlapEnd)
                ?: CourseDisplayFormatter.formatSectionSpan(candStartSec, candEndSec)
        } else {
            timeOverlaps = candStartSec <= existEndSec && existStartSec <= candEndSec
            if (!timeOverlaps) return null
            conflictSections = maxOf(candStartSec, existStartSec)..minOf(candEndSec, existEndSec)
            timeDesc = CourseDisplayFormatter.formatSectionSpan(conflictSections.first, conflictSections.last)
        }

        val dayLabel = DateUtils.getDayOfWeekName(candidate.dayOfWeek)
        val weeksLabel = WeekParser.formatWeekList(overlapWeeks)
        return ConflictInfo(
            conflictType = ConflictType.INTERNAL_SLOT_CONFLICT,
            conflictingSlot = existing,
            conflictWeeks = overlapWeeks,
            conflictSections = conflictSections,
            dayOfWeek = candidate.dayOfWeek,
            message = "$dayLabel $timeDesc（$weeksLabel）"
        )
    }

    // ===================== 校验与批量保存 =====================

    /**
     * 校验所有课程与时间段，并返回首个需要修复的定位信息。
     * @param includeScheduleConflicts 是否将「与当前课表已有课程重叠」视为阻断项；
     *   打开保存弹窗或选择新建课表时传 false，合并到当前课表时传 true。
     */
    fun validateForSave(includeScheduleConflicts: Boolean = true): BatchValidationFailure? {
        val courses = _courseItems.value
        if (courses.isEmpty()) {
            return BatchValidationFailure("请先添加至少一门课程")
        }

        for (course in courses) {
            if (course.courseName.isBlank()) {
                return BatchValidationFailure("请填写课程名称", targetCourseId = course.id)
            }
            if (course.timeSlots.isEmpty()) {
                return BatchValidationFailure("「${course.courseName}」尚未添加时间段", targetCourseId = course.id)
            }
            for (slot in course.timeSlots) {
                if (slot.dayOfWeek !in 1..7) {
                    return BatchValidationFailure("「${course.courseName}」存在无效星期设置", course.id, slot.id)
                }
                if (slot.startSection < 1 || slot.sectionCount < 1) {
                    return BatchValidationFailure("「${course.courseName}」存在无效节次设置", course.id, slot.id)
                }
                if (slot.customWeeks.isEmpty()) {
                    return BatchValidationFailure("「${course.courseName}」有时间段尚未选择周次", course.id, slot.id)
                }
                val hasPartialClock = (slot.customStartTime == null) != (slot.customEndTime == null)
                if (hasPartialClock || (slot.customStartTime != null && slot.customEndTime != null && !slot.customEndTime.isAfter(slot.customStartTime))) {
                    return BatchValidationFailure("「${course.courseName}」的自定义起止时间无效", course.id, slot.id)
                }
                val conflict = checkTimeSlotConflictSync(
                    courseId = course.id,
                    excludeSlotId = slot.id,
                    candidate = slot,
                    includeScheduleConflicts = includeScheduleConflicts
                )
                if (conflict != null) {
                    return BatchValidationFailure(conflict.message, course.id, slot.id)
                }
            }
        }
        return null
    }

    fun getEstimatedRecordCount(): Int = _courseItems.value.sumOf { it.timeSlots.size }

    fun maxBatchWeek(): Int =
        _courseItems.value.asSequence()
            .flatMap { it.timeSlots.asSequence() }
            .flatMap { it.customWeeks.asSequence() }
            .maxOrNull() ?: 1

    /**
     * 保存所有课程到数据库（支持合并到当前课表或新建课表并设为当前；
     * 统一继承全局提醒设置、完整写入自定义起止时间，并安全清空草稿）。
     */
    fun saveAll(target: BatchSaveTarget = BatchSaveTarget.MergeCurrent) {
        if (_saveState.value is BatchSaveState.Saving || _saveState.value is BatchSaveState.Success) return
        _saveState.value = BatchSaveState.Saving("正在检查课程时间冲突…")

        viewModelScope.launch {
            var createdScheduleForRollback: Schedule? = null
            var previousScheduleIdForRollback: Long? = null

            val saved = try {
                val sourceSchedule = scheduleRepository.getCurrentSchedule()
                val targetScheduleId: Long
                val createdScheduleName: String?
                val paletteExistingCourses: List<Course>

                when (target) {
                    is BatchSaveTarget.MergeCurrent -> {
                        if (sourceSchedule == null) {
                            _saveState.value = BatchSaveState.Error("未找到当前课表，请先创建课表")
                            return@launch
                        }
                        existingScheduleCourses = courseRepository.getAllCoursesBySchedule(sourceSchedule.id).first()
                        _existingCourseCount.value = existingScheduleCourses.map { it.courseName }.distinct().size
                        refreshAllSlotConflicts()

                        val failure = validateForSave(includeScheduleConflicts = true)
                        if (failure != null) {
                            failure.targetCourseId?.let { focusCourse(it) }
                            _saveState.value = BatchSaveState.Error(failure.message)
                            return@launch
                        }
                        targetScheduleId = sourceSchedule.id
                        createdScheduleName = null
                        paletteExistingCourses = existingScheduleCourses
                    }

                    is BatchSaveTarget.CreateNew -> {
                        val newName = target.name.trim()
                        if (newName.isBlank()) {
                            _saveState.value = BatchSaveState.Error("请输入新课表名称")
                            return@launch
                        }
                        val failure = validateForSave(includeScheduleConflicts = false)
                        if (failure != null) {
                            failure.targetCourseId?.let { focusCourse(it) }
                            _saveState.value = BatchSaveState.Error(failure.message)
                            return@launch
                        }

                        _saveState.value = BatchSaveState.Saving("正在创建新课表…")
                        val effectiveTotalWeeks = maxOf(target.totalWeeks.coerceAtLeast(1), maxBatchWeek())
                        val endDate = target.startDate.plusWeeks(effectiveTotalWeeks.toLong()).minusDays(1)
                        val newSchedule = Schedule(
                            name = newName,
                            schoolName = sourceSchedule?.schoolName.orEmpty(),
                            startDate = target.startDate,
                            endDate = endDate,
                            totalWeeks = effectiveTotalWeeks,
                            classTimeConfigName = sourceSchedule?.classTimeConfigName ?: "default",
                            datedTimeSlotsJson = sourceSchedule?.datedTimeSlotsJson
                        )
                        previousScheduleIdForRollback = sourceSchedule?.id
                        val newId = scheduleRepository.insertCurrentSchedule(newSchedule)
                        createdScheduleForRollback = newSchedule.copy(id = newId, isCurrent = true)
                        targetScheduleId = newId
                        createdScheduleName = newName
                        paletteExistingCourses = emptyList()
                    }
                }

                _saveState.value = BatchSaveState.Saving("正在准备课程记录…")

                // 统一继承全局提醒开关与提前提醒分钟数（不再支持单课自定义提醒）
                val settingsPrefs = DataStoreManager.getSettingsDataStore(context).data.first()
                val globalReminderEnabled = settingsPrefs[DataStoreManager.SettingsKeys.REMINDER_ENABLED_KEY] ?: false
                val globalReminderMinutes = settingsPrefs[DataStoreManager.SettingsKeys.DEFAULT_REMINDER_MINUTES_KEY] ?: 10

                val coursesToInsert = mutableListOf<Course>()
                var courseCount = 0

                for (courseItem in _courseItems.value) {
                    courseCount++
                    for (slot in courseItem.timeSlots) {
                        val weeks = slot.customWeeks.distinct().sorted()
                        val classroom = slot.classroom.ifBlank { courseItem.defaultClassroom }
                        coursesToInsert.add(
                            Course(
                                courseName = courseItem.courseName,
                                teacher = courseItem.teacher,
                                classroom = classroom,
                                dayOfWeek = slot.dayOfWeek,
                                startSection = slot.startSection,
                                sectionCount = slot.sectionCount,
                                weeks = weeks,
                                weekExpression = WeekParser.formatWeekList(weeks),
                                scheduleId = targetScheduleId,
                                credit = courseItem.credit ?: 0f,
                                creditProvided = courseItem.credit?.let { true },
                                courseType = courseItem.courseType,
                                note = courseItem.note,
                                reminderEnabled = globalReminderEnabled,
                                reminderMinutes = globalReminderMinutes,
                                courseCode = courseItem.courseCode,
                                customStartTime = slot.customStartTime,
                                customEndTime = slot.customEndTime
                            )
                        )
                    }
                }

                _saveState.value = BatchSaveState.Saving("正在保存课程…")
                val theme = themes.observeCourseTheme(targetScheduleId).first()
                val colors = WallpaperCoursePalette.colors(paletteExistingCourses + coursesToInsert, theme)
                val ids = courseRepository.insertCourses(coursesToInsert.map { course ->
                    course.copy(color = colors.getValue(course.courseName))
                })

                // 立即关闭草稿自动保存并清空草稿，杜绝退出页面时 flushDraftNow() 复活已提交草稿
                draftAutoSaveReady = false
                draftStorage.clear()
                _draftStatus.value = BatchDraftStatus.Idle

                AppLogger.d(TAG, "批量插入成功，课表ID=$targetScheduleId，共 ${ids.size} 条记录")
                QuadSaveResult(targetScheduleId, courseCount, ids.size, createdScheduleName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 若新建课表已创建但课程写入失败，回滚恢复原当前课表
                createdScheduleForRollback?.let { orphan ->
                    runCatching {
                        previousScheduleIdForRollback?.let { scheduleRepository.setCurrentSchedule(it) }
                        scheduleRepository.deleteSchedule(orphan)
                    }
                }
                AppLogger.e(TAG, "批量保存失败", e)
                _saveState.value = BatchSaveState.Error("保存失败：${e.message ?: "未知错误"}")
                return@launch
            }

            _saveState.value = BatchSaveState.Saving("正在同步课程提醒…")
            val warning = try {
                reminderScheduler.scheduleAllCourseReminders(saved.scheduleId)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e(TAG, "课程已保存，但提醒同步失败", e)
                "课程已保存，但提醒同步失败：${e.message ?: "请稍后重试"}"
            }
            _saveState.value = BatchSaveState.Success(
                courseCount = saved.courseCount,
                recordCount = saved.recordCount,
                warning = warning,
                createdScheduleName = saved.createdScheduleName
            )
            warning?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        }
    }

    private data class QuadSaveResult(
        val scheduleId: Long,
        val courseCount: Int,
        val recordCount: Int,
        val createdScheduleName: String?
    )

    fun resetSaveState() {
        _saveState.value = BatchSaveState.Idle
    }
}
