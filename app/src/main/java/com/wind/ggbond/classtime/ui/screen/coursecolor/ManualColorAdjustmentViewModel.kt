package com.wind.ggbond.classtime.ui.screen.coursecolor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.local.entity.Course
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.wind.ggbond.classtime.util.AppLogger

data class CourseColorItem(
    val courseName: String,
    val color: String,
    val timeInfo: String
)

@HiltViewModel
class ManualColorAdjustmentViewModel @Inject constructor(
    private val courseRepository: CourseRepository,
    private val scheduleRepository: ScheduleRepository,
    private val themes: com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
) : ViewModel() {

    private val _courseItems = MutableStateFlow<List<CourseColorItem>>(emptyList())
    val courseItems: StateFlow<List<CourseColorItem>> = _courseItems.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _saveResult = MutableStateFlow<String?>(null)
    val saveResult: StateFlow<String?> = _saveResult.asStateFlow()

    private val _pendingColorChanges = MutableStateFlow<Map<String, String>>(emptyMap())
    val pendingColorChanges: StateFlow<Map<String, String>> = _pendingColorChanges.asStateFlow()

    init {
        loadCourses()
    }

    private fun loadCourses() {
        viewModelScope.launch {
            try {
                val schedule = scheduleRepository.getCurrentSchedule()
                if (schedule != null) {
                    combine(courseRepository.getAllCoursesBySchedule(schedule.id), themes.observeCourseTheme(schedule.id)) { rows, theme ->
                        rows to com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette.colors(rows, theme)
                    }.collect { (list, colors) ->
                        val dayNames = mapOf(1 to "周一", 2 to "周二", 3 to "周三", 4 to "周四", 5 to "周五", 6 to "周六", 7 to "周日")
                        val grouped = list.groupBy { it.courseName }
                        _courseItems.value = grouped.map { (name, courses) ->
                            val timeInfos = courses.map { course ->
                                "${dayNames[course.dayOfWeek] ?: "周${course.dayOfWeek}"} ${course.startSection}-${course.startSection + course.sectionCount - 1}节"
                            }.distinct().sorted().joinToString("、")
                            CourseColorItem(
                                courseName = name,
                                color = _pendingColorChanges.value[name] ?: colors.getValue(name),
                                timeInfo = timeInfos
                            )
                        }
                    }
                }
            } catch (e: Exception) { AppLogger.e("Safety", "操作异常", e) }
        }
    }

    fun updateCourseColor(courseName: String, newColor: String) {
        _pendingColorChanges.value = _pendingColorChanges.value.toMutableMap().apply {
            this[courseName] = newColor
        }
        _courseItems.value = _courseItems.value.map {
            if (it.courseName == courseName) it.copy(color = newColor) else it
        }
    }

    fun saveAllChanges() {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val schedule = scheduleRepository.getCurrentSchedule()
                if (schedule == null) {
                    _saveResult.value = "未找到当前课表"
                    return@launch
                }
                val changes = _pendingColorChanges.value
                if (changes.isEmpty()) {
                    _saveResult.value = "没有需要保存的修改"
                    return@launch
                }
                val count = _pendingColorChanges.value.size
                themes.setManualCourseColors(schedule.id, _pendingColorChanges.value)
                _pendingColorChanges.value = emptyMap()
                _saveResult.value = "已保存 $count 门课程的颜色修改"
            } catch (e: Exception) {
                _saveResult.value = "保存失败: ${e.message}"
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun clearSaveResult() {
        _saveResult.value = null
    }
}
