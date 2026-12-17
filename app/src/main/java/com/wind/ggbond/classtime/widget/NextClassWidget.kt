package com.wind.ggbond.classtime.widget

import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.layout.*
import com.wind.ggbond.classtime.R
import com.wind.ggbond.classtime.domain.usecase.CoursePhase
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.time.ZoneId

class NextClassWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = observeWidget(context).first()
        provideContent {
            GlanceTheme { NextWidgetContent(state, LocalDateTime.now()) }
        }
    }
}

@Composable
internal fun NextWidgetContent(state: WidgetLoad, now: LocalDateTime, preview: Boolean = false) {
    val resolver = state.snapshot?.timetable
    val item = resolver?.next(now)
    val cardItem = resolver?.nextWidgetCard(now)
    val context = LocalContext.current
    val size = LocalSize.current
    val compact = size.height < 140.dp || size.width < 220.dp
    val roomy = size.height >= 190.dp && size.width >= 240.dp
    WidgetFrame(padding = if (compact) 8.dp else if (roomy) 16.dp else 12.dp) {
        if (item == null) WidgetEmptyState(state.message ?: when {
            resolver == null -> "未设置课表"
            resolver.day(now.toLocalDate()).isEmpty() -> "今日无课"
            resolver.day(now.toLocalDate()).any { it.phase(now) == CoursePhase.UNSCHEDULED } -> "请设置课程时间"
            else -> "今日课程已结束"
        })
        else {
            val ongoing = item.phase(now) == CoursePhase.ONGOING
            val timerColor = parseCourseColor(state.snapshot.colors[item.course.courseName] ?: item.course.color)
            val timerAccent = widgetAccent(timerColor, isWidgetDark(context))
            val cardCourse = requireNotNull(cardItem)
            val cardColor = parseCourseColor(state.snapshot.colors[cardCourse.course.courseName] ?: cardCourse.course.color)
            val cardAccent = widgetAccent(cardColor, isWidgetDark(context))
            Column(GlanceModifier.fillMaxSize().clickable(courseAction(context, cardCourse.course.id))) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    WidgetBadge(if (ongoing) "上课中" else "即将上课", compact = compact)
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetText(if (compact) "第${item.week}周" else "${com.wind.ggbond.classtime.util.DateUtils.getDayOfWeekName(item.date.dayOfWeek.value)} · 第${item.week}周",
                        if (compact) 10 else 11, secondary = true)
                }
                Spacer(GlanceModifier.height(if (compact) 2.dp else 6.dp))
                val target = item.date.atTime(if (ongoing) item.timing.end else item.timing.start)
                val clock = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
                    setTextViewText(R.id.widget_countdown, countdownMinutes(now, target).toString())
                    setTextColor(R.id.widget_countdown, timerAccent.toArgb())
                    setTextViewTextSize(R.id.widget_countdown, android.util.TypedValue.COMPLEX_UNIT_SP,
                        if (compact) 21f else if (roomy) 34f else 29f)
                    setTextViewText(R.id.widget_countdown_minute_unit, "分钟")
                    setTextColor(R.id.widget_countdown_minute_unit, timerAccent.toArgb())
                    setTextViewTextSize(R.id.widget_countdown_minute_unit, android.util.TypedValue.COMPLEX_UNIT_SP,
                        if (compact) 13f else if (roomy) 19f else 17f)
                    setTextViewText(R.id.widget_countdown_unit, if (ongoing) "后下课" else "后上课")
                    setTextViewTextSize(R.id.widget_countdown_unit, android.util.TypedValue.COMPLEX_UNIT_SP, if (compact) 10f else 12f)
                    setTextColor(R.id.widget_countdown_unit,
                        (if (isWidgetDark(context)) WidgetColors.textSecondaryNight else WidgetColors.textSecondaryDay).toArgb())
                }
                AndroidRemoteViews(clock, modifier = GlanceModifier.fillMaxWidth().height(if (compact) 28.dp else if (roomy) 48.dp else 38.dp))
                if (!compact) {
                    Spacer(GlanceModifier.height(6.dp))
                    if (ongoing) CourseProgress(item.date.atTime(item.timing.start!!), target, now, timerAccent)
                    else WidgetDivider()
                    Spacer(GlanceModifier.height(if (roomy) 12.dp else 8.dp))
                } else {
                    if (ongoing) CourseProgress(item.date.atTime(item.timing.start!!), target, now, timerAccent)
                    Spacer(GlanceModifier.height(2.dp))
                }
                Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    Box(GlanceModifier.width(if (compact) 3.dp else 5.dp).fillMaxHeight()
                        .background(ImageProvider(R.drawable.widget_course_shape),
                            colorFilter = ColorFilter.tint(androidx.glance.unit.ColorProvider(cardAccent)))) {}
                    Spacer(GlanceModifier.width(if (compact) 7.dp else 10.dp))
                    Column(GlanceModifier.defaultWeight()) {
                        WidgetText(cardCourse.course.courseName, if (compact) 12 else 15, bold = true,
                            lines = if (size.height >= 240.dp) 2 else 1)
                        if (!compact) Spacer(GlanceModifier.height(2.dp))
                        if (cardCourse.course.classroom.isNotBlank()) WidgetText(cardCourse.course.classroom, if (compact) 10 else 12,
                            secondary = true, lines = if (size.height >= 240.dp) 2 else 1)
                        if (!compact) Spacer(GlanceModifier.height(3.dp))
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            WidgetText(cardCourse.sectionLabel(), if (compact) 9 else 11, secondary = true)
                            Spacer(GlanceModifier.defaultWeight())
                            WidgetText(cardCourse.timeLabel(), if (compact) 9 else 11, secondary = true)
                        }
                        if (size.height >= 240.dp && cardCourse.course.teacher.isNotBlank()) {
                            Spacer(GlanceModifier.height(3.dp))
                            WidgetText(cardCourse.course.teacher, 11, secondary = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseProgress(start: LocalDateTime, end: LocalDateTime, now: LocalDateTime, accent: androidx.compose.ui.graphics.Color) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val progress = RemoteViews(context.packageName, R.layout.widget_course_progress).apply {
        val value = widgetProgressValue(
            start.atZone(zone).toInstant().toEpochMilli(), end.atZone(zone).toInstant().toEpochMilli(),
            now.atZone(zone).toInstant().toEpochMilli())
        val track = if (isWidgetDark(context)) WidgetColors.accentBgNight else WidgetColors.accentBgDay
        setImageViewBitmap(R.id.widget_course_progress,
            widgetProgressImage(value, accent.toArgb(), track.toArgb()))
    }
    AndroidRemoteViews(progress, modifier = GlanceModifier.fillMaxWidth().height(3.dp))
}

internal fun isWidgetDark(context: Context): Boolean =
    context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES

private fun countdownMinutes(now: LocalDateTime, target: LocalDateTime): Int =
    widgetCountdownMinutes(now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
