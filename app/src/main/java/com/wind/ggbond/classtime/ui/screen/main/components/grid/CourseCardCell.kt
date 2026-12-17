package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.data.model.normalized
import com.wind.ggbond.classtime.ui.screen.main.components.CourseCardFields
import com.wind.ggbond.classtime.ui.screen.main.components.safeParseColor
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CourseCardCell(
    weekNumber: Int,
    course: Course,
    classTimes: List<ClassTime>,
    compactModeEnabled: Boolean = false,
    showWeekend: Boolean = true,
    onCourseClick: (Course) -> Unit,
    onCourseLongClick: ((Course, Float, Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    staggerIndex: Int = 0,
    compactProgress: Float = 0f,
    semesterStartDate: java.time.LocalDate? = null,
    adjustmentInfo: CourseAdjustment? = null,
    courseColorMap: Map<String, String> = emptyMap(),
    cardStyle: CourseCardStyle = CourseCardStyleDefaults.forMode(CourseCardMode.GRID),
) {
    val style = remember(cardStyle) { cardStyle.normalized(CourseCardMode.GRID) }
    val cardShape = remember(style.cornerRadiusDp) { RoundedCornerShape(style.cornerRadiusDp.dp) }
    val shouldShowThisWeek = remember(course.weeks, weekNumber, adjustmentInfo) {
        adjustmentInfo != null || course.weeks.contains(weekNumber)
    }

    val timing = remember(course, weekNumber, semesterStartDate, classTimes) {
        com.wind.ggbond.classtime.domain.usecase.courseTiming(course, weekNumber, semesterStartDate, classTimes)
    }
    val phase = timing.phase(com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow.current)
    val isPast = phase == com.wind.ggbond.classtime.domain.usecase.CoursePhase.FINISHED
    val isOngoing = phase == com.wind.ggbond.classtime.domain.usecase.CoursePhase.ONGOING

    val baseColor = remember(course.courseName, course.color, courseColorMap) {
        safeParseColor(courseColorMap[course.courseName], safeParseColor(course.color))
    }

    val wallpaperAlpha = if (LocalWallpaperEnabled.current) 0.88f else 1f
    val stateAlpha = when {
        !shouldShowThisWeek -> 0.18f
        isPast -> 0.42f
        isOngoing -> 1f
        else -> 0.95f
    }
    val displayColor = baseColor.copy(alpha = baseColor.alpha * stateAlpha * wallpaperAlpha * style.opacity)
    val baseTextColor = style.cardInk?.let { Color(it) }
        ?: contentColorForBackground(displayColor.compositeOver(MaterialTheme.colorScheme.surface))
    val textAlpha = when {
        !shouldShowThisWeek -> 0.42f
        isPast -> 0.58f
        else -> 1f
    }
    val textColor = baseTextColor.copy(alpha = baseTextColor.alpha * textAlpha)
    val haptic = LocalHapticFeedback.current
    var cellPositionY by remember { mutableStateOf(0f) }
    var cellCenterX by remember { mutableStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(style.marginDp.dp)
            .clip(cardShape)
            .background(displayColor)
            .drawWithContent {
                drawContent()
                if (style.outline != 0) {
                    val dash = if (style.outline == 2) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null
                    drawRoundRect(textColor.copy(alpha = .8f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(style.cornerRadiusDp.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), pathEffect = dash))
                }
            }
            .then(
                if (isOngoing) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = cardShape
                    )
                } else {
                    Modifier
                }
            )
            .onGloballyPositioned { coordinates ->
                if (onCourseLongClick == null) return@onGloballyPositioned
                val bounds = coordinates.boundsInRoot()
                cellPositionY = bounds.top
                cellCenterX = bounds.center.x
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(),
                onClick = { onCourseClick(course) },
                onLongClick = onCourseLongClick?.let { {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    it(course, cellPositionY, cellCenterX)
                } },
                onClickLabel = "查看详情"
            )
            .semantics {
                contentDescription = buildString {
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
                    if (isOngoing) {
                        append("，正在上课")
                    } else if (isPast) {
                        append("，已结束")
                    }
                    if (!shouldShowThisWeek) {
                        append("，本周不上课")
                    }
                    if (adjustmentInfo != null) {
                        append("，已调课")
                    }
                }
            }
            .padding(horizontal = style.horizontalPaddingDp.dp, vertical = style.verticalPaddingDp.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 2.dp, top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (adjustmentInfo != null) {
                Text(
                    text = "⟳",
                    fontSize = 10.sp,
                    color = textColor.copy(alpha = 0.4f)
                )
            }
            if (isOngoing) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }

        CourseCardFields(
            course = course,
            startLabel = timing.start?.toString()?.take(5),
            style = style.copy(fieldStyles = style.fieldStyles.mapValues { (_, f) -> f.copy(
                fontSizeSp = f.fontSizeSp * style.textScale,
                horizontalAlignment = if (style.centerX) com.wind.ggbond.classtime.data.model.CourseCardHorizontalAlignment.CENTER else f.horizontalAlignment) }),
            mode = CourseCardMode.GRID,
            color = textColor,
            background = displayColor,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            gridPresentation = true,
        )
    }
}
