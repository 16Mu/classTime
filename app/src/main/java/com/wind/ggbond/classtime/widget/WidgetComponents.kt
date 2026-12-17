package com.wind.ggbond.classtime.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.*
import androidx.glance.action.*
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.*
import androidx.glance.text.*
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.repository.TimetableQuery
import com.wind.ggbond.classtime.domain.usecase.ResolvedCourse
import com.wind.ggbond.classtime.domain.usecase.CoursePhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal data class WidgetLoad(val snapshot: TimetableQuery.Snapshot?, val message: String? = null, val showWeekend: Boolean = true)
internal fun observeWidget(context: Context) = combine(
    WidgetDataProvider.observe(context),
    com.wind.ggbond.classtime.data.datastore.DataStoreManager.getSettingsDataStore(context).data.map {
        it[com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys.SHOW_WEEKEND_KEY] ?: true
    }.distinctUntilChanged()
) { snapshot, showWeekend -> WidgetLoad(snapshot, if (snapshot == null) "未设置课表" else null, showWeekend) }
    .catch { e ->
    com.wind.ggbond.classtime.util.AppLogger.e("桌面课表", "读取课表失败", e)
    emit(WidgetLoad(null, "数据加载失败，点击打开课表"))
}

/** 仅在 Glance 活跃会话中计时；秒级倒计时仍交给系统 Chronometer。 */
@Composable
internal fun widgetNow(state: WidgetLoad): State<LocalDateTime> = produceState(LocalDateTime.now(), state) {
    while (true) {
        val now = LocalDateTime.now()
        value = now
        val nextMinute = now.withSecond(0).withNano(0).plusMinutes(1)
        val boundary = state.snapshot?.timetable?.day(now.toLocalDate()).orEmpty().flatMap { row ->
            listOfNotNull(row.timing.start, row.timing.end).map { row.date.atTime(it) }
        }.filter { it > now }.minOrNull()
        val next = if (boundary != null && boundary < nextMinute) boundary else nextMinute
        delay(Duration.between(now, next).toMillis().coerceAtLeast(1))
    }
}

internal fun weekLabel(week: Int?, totalWeeks: Int?): String = when {
    week == null -> ""
    week < 1 -> "尚未开学"
    totalWeeks != null && week > totalWeeks -> "学期已结束"
    else -> "第${week}周"
}

@Composable
internal fun WidgetFrame(padding: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(GlanceModifier.fillMaxSize().background(ImageProvider(com.wind.ggbond.classtime.R.drawable.widget_background))
        .cornerRadius(24.dp).padding(padding), content = content)
}

@Composable
internal fun WidgetBadge(text: String, compact: Boolean = false) {
    Box(GlanceModifier.background(ImageProvider(com.wind.ggbond.classtime.R.drawable.widget_badge_background))
        .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = 3.dp)) {
        WidgetText(text, if (compact) 10 else 11, bold = true, secondary = true)
    }
}

@Composable
internal fun WidgetDivider() {
    Box(GlanceModifier.fillMaxWidth().height(1.dp)
        .background(dayNightColorProvider(WidgetColors.dividerDay, WidgetColors.dividerNight))) {}
}

/** 由课程卡片配色派生，小部件中的色条、倒计时与进度共用；仅按明暗调整亮度以保持对比。 */
internal fun widgetAccent(color: Color, dark: Boolean): Color {
    val hct = com.materialkolor.hct.Hct.fromInt(color.toArgb())
    return Color(com.materialkolor.hct.Hct.from(hct.hue, hct.chroma, if (dark) 78.0 else 46.0).toInt())
}

@Composable
internal fun WidgetText(text: String, size: Int = 13, modifier: GlanceModifier = GlanceModifier,
    bold: Boolean = false, secondary: Boolean = false, lines: Int = 1) {
    Text(text, modifier = modifier, maxLines = lines, style = TextStyle(fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = if (secondary) dayNightColorProvider(WidgetColors.textSecondaryDay, WidgetColors.textSecondaryNight)
        else dayNightColorProvider(WidgetColors.textPrimaryDay, WidgetColors.textPrimaryNight)))
}

internal fun courseAction(context: Context, id: Long): Action = actionStartActivity(Intent(context, MainActivity::class.java).apply {
    putExtra("courseId", id)
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
})

internal fun ResolvedCourse.sectionLabel(): String = course.let {
    if (it.sectionCount == 1) "第${it.startSection}节" else "${it.startSection}–${it.startSection + it.sectionCount - 1}节"
}
internal fun ResolvedCourse.timeLabel(): String = timing.let {
    if (it.start == null || it.end == null) "时间未设置" else "${it.start.format(DateTimeFormatter.ofPattern("HH:mm"))}–${it.end.format(DateTimeFormatter.ofPattern("HH:mm"))}"
}

@Composable
internal fun DayCourseRow(item: ResolvedCourse, colors: Map<String, String>, now: LocalDateTime, height: Dp, expanded: Boolean) {
    val color = parseCourseColor(colors[item.course.courseName] ?: item.course.color)
    val context = LocalContext.current
    val accent = widgetAccent(color, isWidgetDark(context))
    val narrow = LocalSize.current.width < 240.dp
    Box(GlanceModifier.fillMaxWidth().height(height).padding(bottom = 6.dp)) {
        Row(GlanceModifier.fillMaxSize().background(ImageProvider(com.wind.ggbond.classtime.R.drawable.widget_course_item_background))
            .clickable(courseAction(context, item.course.id)).padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.width(3.dp).fillMaxHeight()
                .background(ImageProvider(com.wind.ggbond.classtime.R.drawable.widget_course_shape),
                    colorFilter = ColorFilter.tint(androidx.glance.unit.ColorProvider(accent)))) {}
            Spacer(GlanceModifier.width(if (narrow) 6.dp else 10.dp))
            Column(GlanceModifier.width(if (narrow) 40.dp else 52.dp)) {
                WidgetText(item.timing.start?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "待设置", if (narrow) 11 else 13, bold = true)
                WidgetText(item.sectionLabel(), if (narrow) 9 else 10, secondary = true)
                if (expanded) WidgetText(item.timing.end?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "", 10, secondary = true)
            }
            Spacer(GlanceModifier.width(if (narrow) 4.dp else 8.dp))
            Column(GlanceModifier.defaultWeight()) {
                WidgetText(item.course.courseName, if (narrow) 12 else 14, bold = true)
                if (item.course.classroom.isNotBlank()) WidgetText(item.course.classroom, if (narrow) 10 else 12, secondary = true)
                if (expanded && item.course.teacher.isNotBlank()) WidgetText(item.course.teacher, 11, secondary = true)
            }
        }
    }
}

@Composable
fun WidgetEmptyState(message: String) {
    Box(GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()), contentAlignment = Alignment.Center) {
        WidgetText(message, 14, secondary = true, lines = 2)
    }
}
