package com.wind.ggbond.classtime.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.*
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.layout.*
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.repository.TimetableQuery
import com.wind.ggbond.classtime.domain.usecase.CoursePhase
import com.wind.ggbond.classtime.widget.preferences.WidgetPreferencesManager
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

class TodayCourseWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val legacy = AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.className?.endsWith("TomorrowCourseWidgetReceiver") == true
        val preferences = WidgetPreferencesManager.observeShowTomorrow(context, widgetId, legacy)
        val initialPreference = preferences.first()
        val data = observeWidget(context)
        val initial = data.first()
        provideContent {
            val state by data.collectAsState(initial)
            val afterClasses by preferences.collectAsState(initialPreference)
            val now by widgetNow(state)
            GlanceTheme { DayWidgetContent(state, now, afterClasses, widgetId = widgetId) }
        }
    }
    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        WidgetPreferencesManager.remove(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId))
    }
}

@Composable
internal fun DayWidgetContent(state: WidgetLoad, now: LocalDateTime, afterClasses: Boolean = false, preview: Boolean = false,
    widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID) {
    val context = LocalContext.current
    val resolver = state.snapshot?.timetable
    val date = resolver?.displayDate(now, afterClasses) ?: now.toLocalDate()
    val courses = resolver?.day(date).orEmpty()
    val size = LocalSize.current
    val compact = context.getSharedPreferences("day_widget_style", 0).getBoolean("compact", false)
    val expanded = !compact && size.height >= 280.dp
    val tiny = compact || size.height < 140.dp
    WidgetFrame(padding = if (tiny) 8.dp else 12.dp) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                WidgetText("${date.format(DateTimeFormatter.ofPattern("M月d日"))} ${com.wind.ggbond.classtime.util.DateUtils.getDayOfWeekName(date.dayOfWeek.value)}", if (size.width < 240.dp) 12 else 15, bold = true)
                if (expanded) WidgetText(weekLabel(resolver?.weekNumber(date), resolver?.schedule?.totalWeeks), 11, secondary = true)
            }
            if (date != now.toLocalDate()) WidgetBadge("明日", compact = tiny)
            else if (courses.isNotEmpty() && size.width >= 240.dp) WidgetBadge("${courses.size}次课")
            Spacer(GlanceModifier.width(4.dp))
            androidx.glance.Image(ImageProvider(com.wind.ggbond.classtime.R.drawable.ic_widget_settings), "日课表设置",
                modifier = GlanceModifier.size(28.dp).padding(5.dp).clickable(
                    androidx.glance.appwidget.action.actionStartActivity(android.content.Intent(context, DayWidgetSettingsActivity::class.java)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))))
        }
        Spacer(GlanceModifier.height(if (tiny) 4.dp else 8.dp))
        if (courses.isEmpty()) WidgetEmptyState(state.message ?: if (date == now.toLocalDate()) "今日无课" else "明日无课")
        else {
            val available = (size.height - if (expanded) 96.dp else if (tiny) 52.dp else 60.dp).coerceAtLeast(44.dp)
            val minimum = if (expanded) 68.dp else 52.dp
            val visibleRows = minOf(courses.size, (available.value / minimum.value).toInt().coerceAtLeast(1))
            val rowHeight = (available / visibleRows).coerceIn(minimum, if (expanded) 82.dp else 60.dp)
            if (preview) Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
                val count = visibleRows
                courses.take(count).forEach { DayCourseRow(it, state.snapshot!!.colors, now, rowHeight, expanded) }
            } else LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(courses) { resolved -> DayCourseRow(resolved, state.snapshot!!.colors, now, rowHeight, expanded) }
            }
            if (expanded) {
                val completed = courses.count { it.phase(now) == CoursePhase.FINISHED }
                Spacer(GlanceModifier.height(4.dp))
                WidgetText("已结束 $completed / ${courses.size}", 11, secondary = true)
            }
        }
    }
}
