package com.wind.ggbond.classtime.widget

import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.layout.*
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.domain.usecase.ResolvedCourse
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first

class WeekGridViewWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: android.content.Context, id: GlanceId) {
        val data = observeWidget(context)
        val initial = data.first()
        provideContent {
            val state by data.collectAsState(initial)
            val now by widgetNow(state)
            GlanceTheme { WeekWidgetContent(state, now) }
        }
    }
}

private data class WeekColumn(val day: Int, val width: Float, val lanes: List<List<ResolvedCourse>>)
private data class WeekGeometry(val columns: List<WeekColumn>, val heights: List<Float>, val titleHeights: Map<ResolvedCourse, Float>, val roomHeights: Map<ResolvedCourse, Float>) {
    fun height(start: Int, count: Int) = heights.subList(start - 1, start - 1 + count).sum().dp
}

/** 空白日期和节次让出空间，课名所需高度决定下限；一屏不足时使用桌面的原生滚动列表。 */
private fun weekGeometry(context: android.content.Context, entries: List<ResolvedCourse>, days: IntRange,
    sections: Int, width: Float, availableHeight: Float): WeekGeometry {
    val byDay = days.associateWith { day ->
        val lanes = mutableListOf<MutableList<ResolvedCourse>>()
        entries.filter { it.course.dayOfWeek == day }.sortedBy { it.course.startSection }.forEach { entry ->
            val lane = lanes.firstOrNull { it.last().course.let { last -> last.startSection + last.sectionCount <= entry.course.startSection } }
                ?: mutableListOf<ResolvedCourse>().also(lanes::add)
            lane.add(entry)
        }
        lanes
    }
    val occupiedDays = byDay.count { it.value.isNotEmpty() }
    val emptyWidth = 20f
    val activeWidth = if (occupiedDays == 0) width / days.count() else
        (width - (days.count() - occupiedDays) * emptyWidth) / occupiedDays
    val columns = days.map { day -> WeekColumn(day, if (byDay.getValue(day).isEmpty() && occupiedDays > 0) emptyWidth else activeWidth, byDay.getValue(day)) }
    val visibleEntries = entries.filter { it.course.dayOfWeek in days }
    val occupied = visibleEntries.flatMap { (it.course.startSection until it.course.startSection + it.course.sectionCount).toList() }.toSet()
    // 空节次不能小于节号文字本身的行高，否则第11/12节虽然存在却只露出字头。
    val heights = MutableList(sections) { index -> if (index + 1 in occupied) 24f else 14f }
    val density = context.resources.displayMetrics.density
    val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 10f, context.resources.displayMetrics)
    }
    val titles = mutableMapOf<ResolvedCourse, Float>()
    val rooms = mutableMapOf<ResolvedCourse, Float>()
    columns.forEach { column -> column.lanes.forEach { lane -> lane.forEach { row ->
        val textWidth = ((column.width / column.lanes.size - 10f) * density).toInt().coerceAtLeast(1)
        val text = row.course.courseName
        val title = StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(true).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).build()
        val needed = title.height / density + 12f
        titles[row] = title.height / density
        val room = row.course.classroom
        rooms[row] = StaticLayout.Builder.obtain(room, 0, room.length, paint, textWidth)
            .setIncludePad(true).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).build().height / density
        val start = row.course.startSection - 1
        val count = row.course.sectionCount
        val existing = heights.subList(start, start + count).sum()
        if (needed > existing) for (index in start until start + count) heights[index] += (needed - existing) / count
    } } }
    val extra = (availableHeight - heights.sum()).coerceAtLeast(0f)
    if (occupied.isNotEmpty()) for (section in occupied) heights[section - 1] += extra / occupied.size
    return WeekGeometry(columns, heights, titles, rooms)
}

@Composable
internal fun WeekWidgetContent(state: WidgetLoad, now: LocalDateTime, preview: Boolean = false) {
    val resolver = state.snapshot?.timetable
    val week = resolver?.weekNumber(now.toLocalDate())
    val entries = week?.let { resolver.week(it) }.orEmpty()
    val days = if (state.showWeekend) 1..7 else 1..5
    val sections = maxOf(resolver?.times(now.toLocalDate())?.maxOfOrNull { it.sectionNumber } ?: 0,
        entries.maxOfOrNull { it.course.startSection + it.course.sectionCount - 1 } ?: 0)
    val size = LocalSize.current
    WidgetFrame(padding = 14.dp) {
        Row(GlanceModifier.fillMaxWidth().height(24.dp).clickable(actionStartActivity<MainActivity>()), verticalAlignment = Alignment.CenterVertically) {
            WidgetText(weekLabel(week, resolver?.schedule?.totalWeeks), 14, bold = true, modifier = GlanceModifier.defaultWeight())
            WidgetText("${entries.size}次课", 11, secondary = true)
        }
        Spacer(GlanceModifier.height(8.dp))
        if (resolver == null || sections == 0 || week !in 1..resolver.schedule.totalWeeks || entries.isEmpty()) {
            WidgetEmptyState(state.message ?: "本周无课")
        } else {
            val geometry = weekGeometry(LocalContext.current, entries, days, sections,
                (size.width.value - 28f - 22f).coerceAtLeast(140f), (size.height.value - 84f).coerceAtLeast(0f))
            Row(GlanceModifier.fillMaxWidth().height(20.dp)) {
                Spacer(GlanceModifier.width(22.dp))
                geometry.columns.forEach { column ->
                    Box(GlanceModifier.width(column.width.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        WidgetText(listOf("一", "二", "三", "四", "五", "六", "日")[column.day - 1], 11, bold = column.day == now.dayOfWeek.value)
                    }
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            val grid: @Composable () -> Unit = {
                Row(GlanceModifier.fillMaxWidth()) {
                    Column(GlanceModifier.width(22.dp)) {
                        // Glance 普通容器每层最多十项，分组保留全部节次。
                        (1..sections).toList().chunked(10).forEach { block ->
                            Column { block.forEach { section ->
                                Box(GlanceModifier.fillMaxWidth().height(geometry.heights[section - 1].dp), contentAlignment = Alignment.Center) {
                                    WidgetText(section.toString(), 10, secondary = true)
                                }
                            } }
                        }
                    }
                    geometry.columns.forEach { column ->
                        Row(GlanceModifier.width(column.width.dp)) {
                            if (column.lanes.isEmpty()) Spacer(GlanceModifier.height(geometry.heights.sum().dp))
                            column.lanes.forEach { lane ->
                                Column(GlanceModifier.defaultWeight()) {
                                    var cursor = 1
                                    lane.chunked(5).forEach { block ->
                                        Column(GlanceModifier.fillMaxWidth()) { block.forEach { entry ->
                                            if (entry.course.startSection > cursor) Spacer(GlanceModifier.height(geometry.height(cursor, entry.course.startSection - cursor)))
                                            WeekCourseCard(entry, state.snapshot!!.colors, geometry.height(entry.course.startSection, entry.course.sectionCount), geometry.titleHeights.getValue(entry), geometry.roomHeights.getValue(entry))
                                            cursor = entry.course.startSection + entry.course.sectionCount
                                        } }
                                    }
                                    if (cursor <= sections) Spacer(GlanceModifier.height(geometry.height(cursor, sections - cursor + 1)))
                                }
                            }
                        }
                    }
                }
            }
            if (preview) Box(GlanceModifier.fillMaxWidth().defaultWeight()) { grid() }
            else LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) { item { grid() } }
        }
    }
}

@Composable
private fun WeekCourseCard(entry: ResolvedCourse, colors: Map<String, String>, height: androidx.compose.ui.unit.Dp, titleHeight: Float, roomHeight: Float) {
    val color = parseCourseColor(colors[entry.course.courseName] ?: entry.course.color)
    val foreground = com.wind.ggbond.classtime.ui.theme.contentColorForBackground(color)
    Box(GlanceModifier.fillMaxWidth().height(height).padding(horizontal = 1.dp, vertical = 1.dp)) {
        Column(GlanceModifier.fillMaxSize().background(ImageProvider(com.wind.ggbond.classtime.R.drawable.widget_course_shape),
            colorFilter = ColorFilter.tint(androidx.glance.unit.ColorProvider(color)))
            .clickable(courseAction(LocalContext.current, entry.course.id)).padding(horizontal = 4.dp, vertical = 4.dp)) {
            androidx.glance.text.Text(entry.course.courseName, maxLines = Int.MAX_VALUE,
                style = androidx.glance.text.TextStyle(color = androidx.glance.unit.ColorProvider(foreground), fontSize = 10.sp))
            if (height.value - titleHeight - 14 >= roomHeight && entry.course.classroom.isNotBlank()) {
                Spacer(GlanceModifier.height(2.dp))
                androidx.glance.text.Text(entry.course.classroom, maxLines = Int.MAX_VALUE,
                    style = androidx.glance.text.TextStyle(color = androidx.glance.unit.ColorProvider(foreground), fontSize = 10.sp))
            }
        }
    }
}
