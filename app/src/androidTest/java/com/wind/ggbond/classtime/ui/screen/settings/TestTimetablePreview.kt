package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.wind.ggbond.classtime.ui.theme.timetableCourseColors
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Composable
internal fun TestTimetablePreview(mode: CourseCardMode, style: CourseCardStyle, modifier: Modifier) {
    val start = LocalDate.of(2026, 12, 14)
    val courses = listOf(
        previewCourse(1, "高等数学", "王老师", "教学楼 204", day = 1, start = 2, code = "MATH101"),
        previewCourse(2, "大学英语", "李老师", "外语楼 301", day = 2, start = 1),
        previewCourse(3, "数据结构", "张老师", "实验楼 502", day = 3, start = 1),
        previewCourse(4, "体育", "陈老师", "体育馆", day = 5, start = 2),
    )
    val byDay = courses.groupBy(Course::dayOfWeek)
    val times = (1..3).map { section ->
        ClassTime(sectionNumber = section, startTime = LocalTime.of(8, 0).plusMinutes((section - 1) * 50L),
            endTime = LocalTime.of(8, 0).plusMinutes((section - 1) * 50L + 40))
    }
    CompositionLocalProvider(LocalTimetableNow provides LocalDateTime.of(2026, 12, 28, 9, 30)) {
        if (mode == CourseCardMode.GRID) {
            GridWeekView(
                weekNumber = 3,
                coursesMap = byDay,
                classTimes = times,
                showWeekend = false,
                onCourseClick = {},
                modifier = modifier.testTag("timetable-live-preview"),
                semesterStartDate = start,
                currentWeekNumber = 3,
                displayMode = true,
                preview = true,
                courseColorMap = timetableCourseColors(true, courses, 0L),
                cardStyle = style,
            )
        } else {
            WeekView(
                weekNumber = 3,
                coursesMap = byDay,
                showWeekend = false,
                onCourseClick = {},
                semesterStartDate = start,
                classTimes = times,
                cardStyle = style,
                modifier = modifier.testTag("timetable-live-preview"),
                bottomContentPadding = 16.dp,
            )
        }
    }
}

private fun previewCourse(
    id: Long,
    name: String,
    teacher: String,
    classroom: String,
    day: Int,
    start: Int,
    code: String = "",
) = Course(
    id = id,
    courseName = name,
    teacher = teacher,
    classroom = classroom,
    dayOfWeek = day,
    startSection = start,
    sectionCount = 2,
    weeks = (1..16).toList(),
    weekExpression = "1–16周",
    courseCode = code,
)
