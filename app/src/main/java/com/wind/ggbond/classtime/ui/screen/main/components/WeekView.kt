package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.data.model.CourseCardHeightMode
import com.wind.ggbond.classtime.data.model.normalized
import com.wind.ggbond.classtime.domain.usecase.*
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground
import com.wind.ggbond.classtime.ui.theme.glass.GlassCardSpec
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.LocalBottomBarClearance
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.lightweightGlassCard
import com.wind.ggbond.classtime.util.DateUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val CourseTimeFormat = DateTimeFormatter.ofPattern("HH:mm")

/** 颜色解析失败时的预设回退色，与 Course 实体的默认颜色保持一致。 */
private val DefaultCourseFallbackColor = Color(0xFF42A5F5)

/**
 * 统一解析课程颜色；空值或非法色值回退到 [fallback]，
 * 避免 Color.parseColor 抛出 IllegalArgumentException 导致界面崩溃。
 */
internal fun safeParseColor(
    colorString: String?,
    fallback: Color = DefaultCourseFallbackColor,
): Color = if (colorString.isNullOrBlank()) {
    fallback
} else {
    try {
        Color(android.graphics.Color.parseColor(colorString))
    } catch (_: IllegalArgumentException) {
        fallback
    }
}

@Composable
fun WeekView(
    weekNumber: Int,
    coursesMap: Map<Int, List<Course>>,
    showWeekend: Boolean = true,
    onCourseClick: (Course) -> Unit,
    onCourseLongClick: ((Course) -> Unit)? = null,
    modifier: Modifier = Modifier,
    getAdjustmentInfo: ((Long, Int, Int, Int) -> CourseAdjustment?)? = null,
    semesterStartDate: LocalDate? = null,
    courseColorMap: Map<String, String> = emptyMap(),
    isWallpaperEnabled: Boolean = false,
    classTimes: List<ClassTime> = emptyList(),
    timesByDay: Map<Int, List<ClassTime>> = emptyMap(),
    cardStyle: CourseCardStyle = CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL),
    bottomContentPadding: Dp = 88.dp,
) {
    val bottomBarClearance = LocalBottomBarClearance.current
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, bottomContentPadding + bottomBarClearance),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (day in 1..if (showWeekend) 7 else 5) {
            val courses = coursesMap[day].orEmpty()
            item("day-$day") {
                val date = semesterStartDate?.let { DateUtils.getMondayOfWeek(it, weekNumber).plusDays(day - 1L) }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(DateUtils.getDayOfWeekName(day), style = MaterialTheme.typography.titleMedium)
                    if (date != null) Text("  ${date.monthValue}/${date.dayOfMonth}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text(if (courses.isEmpty()) "无课" else "${courses.size} 门课", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(courses, key = { "$day-${it.id}-${it.startSection}" }, contentType = { "course" }) { course ->
                CourseCard(weekNumber, course, { onCourseClick(course) }, onCourseLongClick?.let { { it(course) } },
                    getAdjustmentInfo?.invoke(course.id, weekNumber, day, course.startSection),
                    semesterStartDate, courseColorMap, timesByDay[day] ?: classTimes, cardStyle = cardStyle)
            }
        }
    }
}

@Composable
internal fun TodayCourses(
    weekNumber: Int, courses: List<Course>, classTimes: List<ClassTime>, semesterStartDate: LocalDate,
    courseColorMap: Map<String, String>, onCourseClick: (Course) -> Unit,
    onCourseLongClick: (Course) -> Unit, modifier: Modifier = Modifier,
    cardStyle: CourseCardStyle = CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL),
    bottomContentPadding: Dp = 88.dp,
    totalWeeks: Int = 20,
    onEditSchedule: (() -> Unit)? = null,
) {
    val today = LocalTimetableNow.current.toLocalDate()
    val sorted = remember(courses, classTimes, weekNumber, semesterStartDate) {
        courses.sortedBy { courseTiming(it, weekNumber, semesterStartDate, classTimes).start }
    }
    val bottomBarClearance = LocalBottomBarClearance.current
    val outOfRangeBefore = today.isBefore(semesterStartDate)
    val outOfRangeAfter = weekNumber > totalWeeks
    val subtitle = when {
        outOfRangeBefore || outOfRangeAfter -> "$semesterStartDate 开学 · 共 $totalWeeks 周"
        else -> "第 $weekNumber 周"
    }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp, 20.dp, 20.dp, bottomContentPadding + bottomBarClearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${today.monthValue}月${today.dayOfMonth}日  ${DateUtils.getDayOfWeekName(today.dayOfWeek.value)}",
                    style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (sorted.isEmpty()) item {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = when {
                        outOfRangeBefore -> "学期尚未开始"
                        outOfRangeAfter -> "本学期已结束"
                        else -> "今天没有课"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if ((outOfRangeBefore || outOfRangeAfter) && onEditSchedule != null) {
                    FilledTonalButton(onClick = onEditSchedule) {
                        Text("调整开学日期")
                    }
                }
            }
        }
        items(sorted, key = { "${it.id}-${it.startSection}" }) { course ->
            CourseCard(weekNumber, course, { onCourseClick(course) }, { onCourseLongClick(course) },
                semesterStartDate = semesterStartDate, courseColorMap = courseColorMap, classTimes = classTimes,
                todayMode = true, cardStyle = cardStyle)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun CourseCard(
    weekNumber: Int, course: Course, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
    adjustmentInfo: CourseAdjustment? = null, semesterStartDate: LocalDate? = null,
    courseColorMap: Map<String, String> = emptyMap(), classTimes: List<ClassTime> = emptyList(),
    todayMode: Boolean = false,
    cardStyle: CourseCardStyle = CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL),
    modifier: Modifier = Modifier,
) {
    val style = remember(cardStyle) { cardStyle.normalized(CourseCardMode.SCROLL) }
    val timing = remember(course, weekNumber, semesterStartDate, classTimes) { courseTiming(course, weekNumber, semesterStartDate, classTimes) }
    val phase = timing.phase(LocalTimetableNow.current)
    val ongoing = phase == CoursePhase.ONGOING
    val base = remember(course.color, course.courseName, courseColorMap) {
        safeParseColor(courseColorMap[course.courseName], safeParseColor(course.color))
    }
    val fill = lerp(base, MaterialTheme.colorScheme.surfaceContainer, if (ongoing) .68f else .9f)
    val foreground = contentColorForBackground(fill)
    val cardShape = remember(style.cornerRadiusDp) { RoundedCornerShape(style.cornerRadiusDp.dp) }
    val heightModifier = when (style.heightMode) {
        CourseCardHeightMode.CONTENT -> Modifier
        CourseCardHeightMode.FIXED -> Modifier.height(style.heightDp.dp)
        CourseCardHeightMode.MINIMUM -> Modifier.heightIn(min = style.heightDp.dp)
        CourseCardHeightMode.MAXIMUM -> Modifier.heightIn(max = style.heightDp.dp)
    }
    val glassMaterial = LocalGlassMaterial.current
    val effectiveCardMaterial: GlassMaterial
    val glassIntensity: Float
    if (glassMaterial == GlassMaterial.NONE) {
        effectiveCardMaterial = GlassMaterial.NONE
        glassIntensity = GlassPreferences.DEFAULT_INTENSITY
    } else {
        val liveParams = LocalGlassLiveParams.current
        val applyToCourseCards by remember(liveParams) {
            derivedStateOf { liveParams.value.applyToCourseCards }
        }
        if (applyToCourseCards) {
            effectiveCardMaterial = glassMaterial
            glassIntensity = liveParams.value.intensity
        } else {
            effectiveCardMaterial = GlassMaterial.NONE
            glassIntensity = GlassPreferences.DEFAULT_INTENSITY
        }
    }

    val cardContentDescription = buildString {
        append(course.courseName)
        if (course.teacher.isNotEmpty()) {
            append("，${course.teacher}老师")
        }
        if (course.classroom.isNotEmpty()) {
            append("，在${course.classroom}")
        }
        append("，第${course.startSection}")
        if (course.sectionCount > 1) {
            append("-${course.startSection + course.sectionCount - 1}")
        }
        append("节")
        if (ongoing) {
            append("，正在上课")
        } else if (phase == CoursePhase.FINISHED) {
            append("，已结束")
        } else if (todayMode && phase == CoursePhase.UPCOMING) {
            append("，未开始")
        }
        if (adjustmentInfo != null) {
            append("，已调课")
        }
    }

    val cardBody: @Composable () -> Unit = {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(base))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = style.horizontalPaddingDp.dp, vertical = style.verticalPaddingDp.dp),
                verticalArrangement = Arrangement.spacedBy(style.fieldSpacingDp.dp),
            ) {
                CourseCardFields(
                    course = course,
                    style = style,
                    mode = CourseCardMode.SCROLL,
                    color = foreground,
                    background = fill,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    gridPresentation = false,
                )
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("第${course.startSection}${if (course.sectionCount > 1) "–${course.startSection + course.sectionCount - 1}" else ""}节",
                        color = foreground, style = MaterialTheme.typography.labelSmall)
                    if (adjustmentInfo != null) Text("已调课", color = foreground, style = MaterialTheme.typography.labelSmall)
                    if (ongoing) Text("正在上课", color = foreground, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                    else if (todayMode && phase == CoursePhase.FINISHED) Text("已结束", color = foreground, style = MaterialTheme.typography.labelSmall)
                    else if (todayMode && phase == CoursePhase.UPCOMING) Text("未开始", color = foreground, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.widthIn(min = 50.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(timing.start?.format(CourseTimeFormat) ?: "第${course.startSection}节",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = if (ongoing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            Text(timing.end?.format(CourseTimeFormat) ?: "时间未设置", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (effectiveCardMaterial == GlassMaterial.NONE) {
            Surface(
                Modifier
                    .weight(1f)
                    .then(heightModifier)
                    .clip(cardShape)
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onClickLabel = "查看课程详情",
                    )
                    .semantics { contentDescription = cardContentDescription },
                shape = cardShape,
                color = fill,
                border = if (ongoing) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
            ) {
                cardBody()
            }
        } else {
            val isWallpaperEnabled = LocalWallpaperEnabled.current
            val glassBaseColor = fill.copy(alpha = (fill.alpha * style.opacity).coerceIn(0f, 1f))
            val glassSpec = GlassCardSpec(
                material = effectiveCardMaterial,
                intensity = glassIntensity,
                baseColor = glassBaseColor,
                cornerRadius = style.cornerRadiusDp.dp,
                isDark = LocalAppDarkTheme.current,
                isWallpaperEnabled = isWallpaperEnabled,
                outlineStyle = style.outline,
                outlineColor = if (style.outline != 0) foreground.copy(alpha = 0.8f) else Color.Unspecified,
                ongoingBorderColor = if (ongoing) MaterialTheme.colorScheme.primary else null,
                borderWidth = if (ongoing && style.outline == 0) 1.dp else 2.dp,
            )
            val contentRoundClip = if (style.cornerRadiusDp > 0f) {
                val radiusDp = style.cornerRadiusDp.dp
                Modifier.drawWithCache {
                    val radiusPx = radiusDp.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = size.width,
                                bottom = size.height,
                                cornerRadius = CornerRadius(radiusPx, radiusPx),
                            )
                        )
                    }
                    onDrawWithContent {
                        clipPath(path) {
                            this@onDrawWithContent.drawContent()
                        }
                    }
                }
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(heightModifier)
                    .lightweightGlassCard(glassSpec)
                    .then(contentRoundClip)
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onClickLabel = "查看课程详情",
                    )
                    .semantics { contentDescription = cardContentDescription }
            ) {
                cardBody()
            }
        }
    }
}
