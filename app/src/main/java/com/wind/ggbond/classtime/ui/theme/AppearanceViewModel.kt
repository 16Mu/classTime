package com.wind.ggbond.classtime.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppearanceViewModel @Inject constructor(schedules: ScheduleRepository, courses: CourseRepository) : ViewModel() {
    val courses = schedules.getCurrentScheduleFlow().flatMapLatest { schedule ->
        schedule?.let { courses.getAllCoursesBySchedule(it.id) } ?: flowOf(emptyList<Course>())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
