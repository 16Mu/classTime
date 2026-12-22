package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.model.CourseCardHorizontalAlignment
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.data.model.normalized
import com.wind.ggbond.classtime.domain.usecase.CoursePhase
import com.wind.ggbond.classtime.domain.usecase.CourseTiming
import com.wind.ggbond.classtime.ui.screen.main.components.CourseCardFields
import com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow
import com.wind.ggbond.classtime.ui.screen.main.components.safeParseColor
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground
import com.wind.ggbond.classtime.ui.theme.glass.GlassCardSpec
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.lightweightGlassCard

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CourseCardCell(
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
    preparedStyle: PreparedGridCardStyle? = null,
    precomputedTiming: CourseTiming? = null,
    precomputedStartLabel: String? = null,
    precomputedShouldShowThisWeek: Boolean? = null,
) {
    val style = preparedStyle?.normalizedStyle ?: remember(cardStyle) { cardStyle.normalized(CourseCardMode.GRID) }
    val cardShape = preparedStyle?.cardShape ?: remember(style.cornerRadiusDp) { RoundedCornerShape(style.cornerRadiusDp.dp) }
    val shouldShowThisWeek = precomputedShouldShowThisWeek ?: remember(course.weeks, weekNumber, adjustmentInfo) {
        adjustmentInfo != null || course.weeks.contains(weekNumber)
    }

    val timing = precomputedTiming ?: remember(course, weekNumber, semesterStartDate, classTimes) {
        com.wind.ggbond.classtime.domain.usecase.courseTiming(course, weekNumber, semesterStartDate, classTimes)
    }
    val phase = timing.phase(LocalTimetableNow.current)
    val isPast = phase == CoursePhase.FINISHED
    val isOngoing = phase == CoursePhase.ONGOING

    val displayColor: Color
    val textColor: Color
    val precomputedVisual: CourseCardVisualColors?
    if (preparedStyle != null) {
        val visual = preparedStyle.resolveVisual(
            courseName = course.courseName,
            fallbackHex = course.color,
            shouldShowThisWeek = shouldShowThisWeek,
            isPast = isPast,
            isOngoing = isOngoing,
        )
        displayColor = visual.displayColor
        textColor = visual.textColor
        precomputedVisual = visual
    } else {
        val baseColor = remember(course.courseName, course.color, courseColorMap) {
            val mapped = courseColorMap[course.courseName]
            if (mapped != null) safeParseColor(mapped) else safeParseColor(course.color)
        }
        val wallpaperAlpha = if (LocalWallpaperEnabled.current) 0.88f else 1f
        val stateAlpha = when {
            !shouldShowThisWeek -> 0.18f
            isPast -> 0.42f
            isOngoing -> 1f
            else -> 0.95f
        }
        displayColor = baseColor.copy(alpha = baseColor.alpha * stateAlpha * wallpaperAlpha * style.opacity)
        val surface = MaterialTheme.colorScheme.surface
        val baseTextColor = remember(style.cardInk, displayColor, surface) {
            style.cardInk?.let { Color(it) }
                ?: contentColorForBackground(displayColor.compositeOver(surface))
        }
        val textAlpha = when {
            !shouldShowThisWeek -> 0.42f
            isPast -> 0.58f
            else -> 1f
        }
        textColor = baseTextColor.copy(alpha = baseTextColor.alpha * textAlpha)
        precomputedVisual = null
    }

    val fieldStyle = preparedStyle?.effectiveFieldStyle ?: remember(style) {
        style.copy(
            fieldStyles = style.fieldStyles.mapValues { (_, f) ->
                f.copy(
                    fontSizeSp = f.fontSizeSp * style.textScale,
                    horizontalAlignment = if (style.centerX) {
                        CourseCardHorizontalAlignment.CENTER
                    } else {
                        f.horizontalAlignment
                    },
                )
            }
        )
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

    val cardSurfaceModifier = if (effectiveCardMaterial == GlassMaterial.NONE) {
        val outlineModifier = if (style.outline != 0) {
            val outlineColor = textColor.copy(alpha = .8f)
            Modifier.drawWithCache {
                val dash = if (style.outline == 2) {
                    PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))
                } else null
                val corner = CornerRadius(style.cornerRadiusDp.dp.toPx())
                val stroke = Stroke(2.dp.toPx(), pathEffect = dash)
                onDrawWithContent {
                    drawContent()
                    drawRoundRect(outlineColor, cornerRadius = corner, style = stroke)
                }
            }
        } else {
            Modifier
        }

        val borderModifier = if (isOngoing) {
            Modifier.border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = cardShape
            )
        } else {
            Modifier
        }

        Modifier
            .clip(cardShape)
            .background(displayColor)
            .then(outlineModifier)
            .then(borderModifier)
    } else {
        val isWallpaperEnabled = preparedStyle?.isWallpaperEnabled ?: LocalWallpaperEnabled.current
        // 还原 PreparedGridCardStyle / 回退分支的 0.88f 壁纸预衰减，避免与 lightweightGlassCard 叠加双重发灰
        val glassBaseColor = if (isWallpaperEnabled) {
            displayColor.copy(alpha = (displayColor.alpha / 0.88f).coerceAtMost(1f))
        } else {
            displayColor
        }
        val glassSpec = GlassCardSpec(
            material = effectiveCardMaterial,
            intensity = glassIntensity,
            baseColor = glassBaseColor,
            cornerRadius = style.cornerRadiusDp.dp,
            isDark = LocalAppDarkTheme.current,
            isWallpaperEnabled = isWallpaperEnabled,
            outlineStyle = style.outline,
            outlineColor = if (style.outline != 0) textColor.copy(alpha = 0.8f) else Color.Unspecified,
            ongoingBorderColor = if (isOngoing) MaterialTheme.colorScheme.primary else null,
            borderWidth = 2.dp,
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
        Modifier
            .lightweightGlassCard(glassSpec)
            .then(contentRoundClip)
    }

    val clickModifier = if (onCourseLongClick != null) {
        val haptic = LocalHapticFeedback.current
        val anchorCoords = remember { FloatArray(2) }
        Modifier
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                anchorCoords[0] = bounds.top
                anchorCoords[1] = bounds.center.x
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(),
                onClick = { onCourseClick(course) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onCourseLongClick(course, anchorCoords[0], anchorCoords[1])
                },
                onClickLabel = "查看详情"
            )
    } else {
        Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = androidx.compose.material3.ripple(),
            onClick = { onCourseClick(course) },
            onLongClick = null,
            onClickLabel = "查看详情"
        )
    }

    val startLabel = precomputedStartLabel ?: remember(timing.start) {
        timing.start?.toString()?.take(5)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(style.marginDp.dp)
            .then(cardSurfaceModifier)
            .then(clickModifier)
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
        if (adjustmentInfo != null || isOngoing) {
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
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }
            }
        }

        CourseCardFields(
            course = course,
            startLabel = startLabel,
            style = fieldStyle,
            mode = CourseCardMode.GRID,
            color = textColor,
            background = displayColor,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            gridPresentation = true,
            preparedVisual = precomputedVisual,
            preparedLocationShape = preparedStyle?.locationShape,
            preparedFontFamily = preparedStyle?.fontFamily,
            preparedEllipsisLayout = preparedStyle?.ellipsisLayout,
        )
    }
}
