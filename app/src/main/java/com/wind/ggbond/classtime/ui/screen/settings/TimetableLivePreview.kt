package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.remember
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.domain.usecase.timetableWeek
import com.wind.ggbond.classtime.ui.screen.main.MainViewModel
import com.wind.ggbond.classtime.ui.screen.main.components.GridWeekView
import com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow
import com.wind.ggbond.classtime.ui.screen.main.components.TodayCourses
import com.wind.ggbond.classtime.ui.screen.main.components.WeekView
import com.wind.ggbond.classtime.ui.screen.main.components.rememberTimetableNow
import com.wind.ggbond.classtime.ui.theme.timetableCourseColors
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperLibrary
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.WallpaperLayer
import com.wind.ggbond.classtime.ui.theme.LocalPaletteCourses
import com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette
import java.time.LocalTime

/** 用当前课表和正式课表组件渲染预览；只有卡片样式可编辑，不响应拖动或点击。 */
@Composable
internal fun TimetableLivePreview(
    modifier: Modifier = Modifier,
    cardMode: CourseCardMode? = null,
    cardStyle: CourseCardStyle? = null,
    mainViewModel: MainViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    cardStyleViewModel: CourseCardStyleViewModel = hiltViewModel(),
) {
    val schedule by mainViewModel.currentSchedule.collectAsState()
    val selectedWeek by mainViewModel.currentWeekNumber.collectAsState()
    val mode by mainViewModel.viewMode.collectAsState()
    val coursesByWeek by mainViewModel.weekCourses.collectAsState()
    val classTimes by mainViewModel.classTimes.collectAsState()
    val adjustments by mainViewModel.adjustments.collectAsState()
    val resolver by mainViewModel.timetable.collectAsState()
    val examsByWeek by mainViewModel.examsByWeek.collectAsState()
    val displayMode by mainViewModel.displayMode.collectAsState()
    val compactMode by settingsViewModel.compactModeEnabled.collectAsState()
    val showWeekend by settingsViewModel.showWeekendEnabled.collectAsState()
    val widths by mainViewModel.courseWidths.collectAsState()
    val savedStyles by cardStyleViewModel.styles.collectAsState()
    val allCourses by mainViewModel.courses.collectAsState()
    val wallpaper = LocalWallpaperLibrary.current.active
    val wallpaperEnabled = wallpaper != null
    val alreadyVisible = LocalWallpaperEnabled.current
    val now by rememberTimetableNow()

    val previewMode = when (cardMode) {
        CourseCardMode.GRID, CourseCardMode.GRID_SCROLL, CourseCardMode.FOCUS -> 0
        CourseCardMode.SCROLL -> 1
        null -> mode
    }
    val styleMode = if (previewMode == 0) CourseCardMode.gridMode(displayMode, compactMode) else CourseCardMode.SCROLL
    val previewStyle = cardStyle ?: savedStyles.forMode(styleMode)
    val current = schedule
    val courseColors = timetableCourseColors(previewMode == 0, allCourses, current?.id ?: 0L)
    val week = current?.let { selectedWeek.coerceIn(1, it.totalWeeks) } ?: 1
    val weekCourses = coursesByWeek[week].orEmpty()

    CompositionLocalProvider(LocalTimetableNow provides now, LocalWallpaperEnabled provides wallpaperEnabled) {
        Box(modifier.fillMaxSize().testTag("timetable-live-preview")) {
            if (!alreadyVisible && wallpaper != null) WallpaperLayer(wallpaper)
            if (current == null) {
                Text(
                    "添加课表后，这里会显示真实课表",
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else when (previewMode) {
                0 -> {
                    val monday = com.wind.ggbond.classtime.util.DateUtils.getMondayOfWeek(current.startDate, week)
                    val timesByDay = (1..7).associateWith { day ->
                        resolver?.times(monday.plusDays(day - 1L)) ?: classTimes
                    }
                    GridWeekView(
                        weekNumber = week,
                        coursesMap = weekCourses,
                        classTimes = classTimes,
                        compactModeEnabled = compactMode,
                        showWeekend = showWeekend,
                        onCourseClick = {},
                        modifier = Modifier.fillMaxSize(),
                        semesterStartDate = current.startDate,
                        exams = examsByWeek[week].orEmpty(),
                        currentWeekNumber = timetableWeek(current.startDate, now.toLocalDate()),
                        getAdjustmentInfo = { courseId, targetWeek, _, _ ->
                            adjustments.firstOrNull {
                                it.originalCourseId == courseId && it.newWeekNumber == targetWeek
                            }
                        },
                        courseColorMap = courseColors,
                        isWallpaperEnabled = wallpaperEnabled,
                        displayMode = displayMode,
                        timesByDay = timesByDay,
                        cardStyle = previewStyle,
                        courseWidths = widths,
                        preview = true,
                    )
                }
                2 -> {
                    val today = now.toLocalDate()
                    val todayWeek = resolver?.weekNumber(today) ?: timetableWeek(current.startDate, today)
                    val dayCourses = coursesByWeek[todayWeek]?.get(today.dayOfWeek.value).orEmpty()
                    TodayCourses(
                        weekNumber = todayWeek,
                        courses = dayCourses,
                        classTimes = resolver?.times(today) ?: classTimes,
                        semesterStartDate = current.startDate,
                        courseColorMap = courseColors,
                        onCourseClick = {},
                        onCourseLongClick = {},
                        cardStyle = previewStyle,
                        bottomContentPadding = 16.dp,
                    )
                }
                else -> {
                    val monday = com.wind.ggbond.classtime.util.DateUtils.getMondayOfWeek(current.startDate, week)
                    val timesByDay = (1..7).associateWith { day ->
                        resolver?.times(monday.plusDays(day - 1L)) ?: classTimes
                    }
                    WeekView(
                        weekNumber = week,
                        coursesMap = weekCourses,
                        showWeekend = showWeekend,
                        onCourseClick = {},
                        modifier = Modifier.fillMaxSize(),
                        getAdjustmentInfo = { courseId, targetWeek, _, _ ->
                            adjustments.firstOrNull {
                                it.originalCourseId == courseId && it.newWeekNumber == targetWeek
                            }
                        },
                        semesterStartDate = current.startDate,
                        courseColorMap = courseColors,
                        isWallpaperEnabled = wallpaperEnabled,
                        classTimes = classTimes,
                        timesByDay = timesByDay,
                        cardStyle = previewStyle,
                        bottomContentPadding = 16.dp,
                    )
                }
            }
        }
    }
}

private val sampleNames = listOf("高等数学", "大学英语", "电路分析", "体育", "工程制图", "物理实验",
    "大学语文", "程序设计", "概率论", "线性代数", "电工实训", "工程力学")

internal data class PreviewPalette(val rows: List<Course>, val colors: Map<String, String>)

/** 先按整学期确定真实课程颜色，再为缺少的示例补色，避免示例改变已分配的色序。 */
@Composable
internal fun rememberPreviewPalette(grid: Boolean, count: Int): PreviewPalette {
    val courses = LocalPaletteCourses.current
    val scheduleId = courses.firstOrNull()?.scheduleId ?: 0L
    val theme = LocalWallpaperLibrary.current.courseTheme(scheduleId)
    val actual = timetableCourseColors(grid, courses, scheduleId)
    return remember(courses, actual, theme, count, grid) {
        val names = (courses.map { it.courseName }.filter { it.isNotBlank() }.sorted() + sampleNames)
            .distinct().take(count)
        val rows = names.mapIndexed { i, name ->
            val index = i % 5
            Course(id = i + 1L, courseName = name, classroom = listOf("A203", "语音室", "B406", "操场", "C305")[index],
                teacher = listOf("陈老师", "李老师", "周老师", "吴老师", "黄老师")[index], dayOfWeek = index + 1,
                startSection = if (index == 1 || index == 3) 2 else 1, sectionCount = if (index == 2) 3 else 2,
                weeks = listOf(1), credit = 2f, courseCode = "KC10$i", note = "带教材", weekExpression = "1–16周")
        }
        val palette = theme.copy(manualColors = actual.filterKeys { it in names })
        val colors = when {
            names.all { it in actual } -> actual
            grid -> WallpaperCoursePalette.gridColors(rows, palette)
            else -> WallpaperCoursePalette.colors(rows, palette)
        }
        PreviewPalette(rows, colors)
    }
}

@Composable
internal fun StyleSample(mode: CourseCardMode, style: CourseCardStyle, modifier: Modifier, overview: Boolean = mode != CourseCardMode.GRID_SCROLL) {
    val (rows, colors) = rememberPreviewPalette(mode.isGrid, 5)
    val byDay = remember(rows) { rows.groupBy(Course::dayOfWeek) }
    val times = remember { (1..3).map { ClassTime(sectionNumber = it, startTime = LocalTime.of(8, 0).plusMinutes(50L * (it - 1)), endTime = LocalTime.of(8, 40).plusMinutes(50L * (it - 1))) } }
    val wallpaper = LocalWallpaperLibrary.current.active
    val visible = LocalWallpaperEnabled.current
    Box(modifier.testTag("style-sample")) {
        if (!visible && wallpaper != null) WallpaperLayer(wallpaper)
        CompositionLocalProvider(LocalWallpaperEnabled provides (wallpaper != null)) {
            val monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY)
            if (mode.isGrid) GridWeekView(1, byDay, times,
                onCourseClick = {}, semesterStartDate = monday, courseColorMap = colors, isWallpaperEnabled = wallpaper != null,
                showWeekend = false, cardStyle = style, preview = true, displayMode = overview,
                compactModeEnabled = mode == CourseCardMode.FOCUS)
            else WeekView(1, byDay, onCourseClick = {}, classTimes = times,
                semesterStartDate = monday, cardStyle = style, courseColorMap = colors, bottomContentPadding = 0.dp)
        }
    }
}
