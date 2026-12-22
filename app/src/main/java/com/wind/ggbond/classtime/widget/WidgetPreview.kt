package com.wind.ggbond.classtime.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.TimetableQuery
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal object WidgetPreview {
    val date: LocalDate = LocalDate.of(2026, 12, 7)
    val now: LocalDateTime = date.atTime(12, 30)
    val state: WidgetLoad by lazy {
        val schedule = Schedule(id = 1, name = "示例课表", startDate = date, endDate = date.plusWeeks(20), totalWeeks = 20)
        val starts = listOf("08:30", "09:20", "10:20", "11:10", "12:20", "13:10", "14:30", "15:20", "16:20", "17:10", "19:00", "19:50")
        val times = starts.mapIndexed { i, time -> ClassTime(sectionNumber = i + 1, startTime = LocalTime.parse(time), endTime = LocalTime.parse(time).plusMinutes(40)) }
        val base = Course(id = 1, scheduleId = 1, courseName = "嵌入式技术及应用", classroom = "电子产品开发综合实训室1", teacher = "徐老师", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1))
        val courses = listOf(base, base.copy(id = 2, courseName = "C语言复习", startSection = 3, classroom = "教学楼302"),
            base.copy(id = 3, courseName = "EDA技术与应用", startSection = 7, sectionCount = 4),
            base.copy(id = 4, courseName = "PCB设计及应用", dayOfWeek = 2, startSection = 3),
            base.copy(id = 5, dayOfWeek = 3), base.copy(id = 6, courseName = "自动识别技术", dayOfWeek = 4, sectionCount = 4),
            base.copy(id = 7, courseName = "无线传输技术", dayOfWeek = 5, startSection = 3))
        val palette = listOf("#DDB5EA", "#A2C3ED", "#AECE8D", "#F2C473", "#DDB5EA", "#F3AAAA", "#99CDCE")
        WidgetLoad(TimetableQuery.Snapshot(TimetableResolver(schedule, courses, emptyList(), times), courses.mapIndexed { index, row -> row.courseName to palette[index] }.toMap()))
    }
    fun size(type: WidgetPinHelper.WidgetType) = when (type) {
        WidgetPinHelper.WidgetType.WEEK_GRID -> DpSize(340.dp, 340.dp)
        WidgetPinHelper.WidgetType.NEXT_CLASS -> DpSize(300.dp, 190.dp)
        else -> DpSize(340.dp, 240.dp)
    }

    @Composable fun Content(type: WidgetPinHelper.WidgetType) {
        GlanceTheme {
            when (type) {
                WidgetPinHelper.WidgetType.TODAY_COURSE -> DayWidgetContent(state, now, preview = true)
                WidgetPinHelper.WidgetType.NEXT_CLASS -> NextWidgetContent(state, now)
                WidgetPinHelper.WidgetType.WEEK_GRID -> WeekWidgetContent(state, now, preview = true)
            }
        }
    }
}

internal class WidgetPreviewApp(private val type: WidgetPinHelper.WidgetType) : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) { provideContent { WidgetPreview.Content(type) } }
}
