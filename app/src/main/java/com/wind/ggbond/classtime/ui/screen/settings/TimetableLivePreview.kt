package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.ui.screen.main.components.GridWeekView
import com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow
import com.wind.ggbond.classtime.ui.screen.main.components.WeekView
import com.wind.ggbond.classtime.ui.theme.LocalPaletteCourses
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperLibrary
import com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette
import com.wind.ggbond.classtime.ui.theme.WallpaperLayer
import com.wind.ggbond.classtime.ui.theme.timetableCourseColors
import java.time.LocalTime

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
                weeks = (1..16).toList(), credit = 2f, courseCode = "KC10$i", note = "带教材", weekExpression = "1-16周")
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
    val monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY)
    Box(modifier.testTag("style-sample")) {
        if (!visible && wallpaper != null) WallpaperLayer(wallpaper)
        CompositionLocalProvider(
            LocalWallpaperEnabled provides (wallpaper != null),
            LocalTimetableNow provides monday.atStartOfDay(),
        ) {
            if (mode.isGrid) GridWeekView(1, byDay, times,
                onCourseClick = {}, semesterStartDate = monday, courseColorMap = colors, isWallpaperEnabled = wallpaper != null,
                showWeekend = false, cardStyle = style, preview = true, displayMode = overview,
                compactModeEnabled = mode == CourseCardMode.FOCUS)
            else WeekView(1, byDay, onCourseClick = {}, classTimes = times,
                semesterStartDate = monday, cardStyle = style, courseColorMap = colors, bottomContentPadding = 0.dp)
        }
    }
}
