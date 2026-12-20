package com.wind.ggbond.classtime.ui.screen.main.components

import com.wind.ggbond.classtime.util.CourseDisplayFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardHorizontalAlignment
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.ui.screen.main.components.grid.CourseCardVisualColors
import com.wind.ggbond.classtime.ui.screen.main.components.grid.computeGridSecondaryColor
import com.wind.ggbond.classtime.ui.screen.main.components.grid.toComposeFontFamilyShared

private class OverflowMarkerState {
    var visible: Boolean = false
    var topPx: Int = 0
}

@Composable
internal fun CourseCardFields(
    course: Course,
    style: CourseCardStyle,
    mode: CourseCardMode,
    color: Color,
    background: Color,
    modifier: Modifier = Modifier,
    gridPresentation: Boolean = mode.isGrid,
    startLabel: String? = null,
    preparedVisual: CourseCardVisualColors? = null,
    preparedLocationShape: RoundedCornerShape? = null,
    preparedFontFamily: FontFamily? = null,
    preparedEllipsisLayout: TextLayoutResult? = null,
) {
    val lines = remember(course, style, gridPresentation, startLabel) {
        buildList(6) {
            if (style.showStart && startLabel != null) {
                add(CourseCardFieldEntry(CourseCardField.TEACHER, startLabel))
            }
            for (field in style.fieldOrder) {
                if (style.fieldStyles[field]?.visible == true) {
                    val raw = field.value(course) ?: continue
                    val text = if (field == CourseCardField.CLASSROOM && gridPresentation) {
                        (if (style.prefixAt) "@" else "") + raw.removePrefix("@")
                    } else {
                        raw
                    }
                    add(CourseCardFieldEntry(field, text))
                }
            }
        }
    }

    val locationBackground = preparedVisual?.locationBackground ?: remember(color) {
        val inkBase = color.copy(alpha = 1f)
        val basePillAlpha = if (inkBase.luminance() > 0.5f) 0.16f else 0.13f
        inkBase.copy(alpha = (basePillAlpha * color.alpha).coerceIn(0.03f, 0.18f))
    }
    val secondary = if (gridPresentation) {
        preparedVisual?.secondaryColor ?: remember(color, background) {
            computeGridSecondaryColor(color, background)
        }
    } else {
        color
    }
    val locationShape = preparedLocationShape ?: remember(style.cornerRadiusDp) {
        RoundedCornerShape(minOf(8f, style.cornerRadiusDp).dp)
    }
    val fontFamily = preparedFontFamily ?: style.fontFamily.toComposeFontFamilyShared()
    val leadField = lines.firstOrNull()?.field
    val overflowFontSizeSp = leadField?.let { style.fieldStyles.getValue(it).fontSizeSp } ?: 10f
    val overflowLineHeightSp = leadField?.let {
        lineHeightSp(it, style.fieldStyles.getValue(it).fontSizeSp, style, mode)
    } ?: 12f

    // 省略号优先复用整页预测量结果，避免每张卡片额外发射隐藏 Text LayoutNode。
    val ellipsisLayout = if (preparedEllipsisLayout != null) {
        preparedEllipsisLayout
    } else {
        val textMeasurer = rememberTextMeasurer(cacheSize = 4)
        remember(textMeasurer, fontFamily, overflowFontSizeSp, overflowLineHeightSp) {
            textMeasurer.measure(
                text = "…",
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = overflowFontSizeSp.sp,
                    lineHeight = overflowLineHeightSp.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
    val overflowState = remember { OverflowMarkerState() }

    val measurePolicy = remember(lines, style, mode, gridPresentation, overflowLineHeightSp, ellipsisLayout) {
        CourseCardFieldsMeasurePolicy(
            lines = lines,
            style = style,
            mode = mode,
            gridPresentation = gridPresentation,
            overflowLineHeightSp = overflowLineHeightSp,
            ellipsisHeightPx = ellipsisLayout.size.height,
            overflowState = overflowState,
        )
    }

    val overflowColor = color.copy(alpha = 0.72f)
    val textAlign = if (style.centerX) TextAlign.Center else null
    val textOverflow = if (gridPresentation) TextOverflow.Clip else TextOverflow.Ellipsis

    Layout(
        content = {
            lines.forEachIndexed { index, entry ->
                val field = entry.field
                val fieldStyle = style.fieldStyles.getValue(field)
                // 七列宽度会因整像素取整相差 1px，课程名额外留出 2dp 稳定折行；
                // 教室胶囊使用 background(color, shape) 直接绘制圆角，避免额外 RenderNode 裁剪层。
                val fieldModifier = if (gridPresentation && field == CourseCardField.CLASSROOM) {
                    Modifier
                        .background(locationBackground, locationShape)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                } else {
                    Modifier.fillMaxWidth().then(
                        if (gridPresentation) {
                            Modifier.padding(horizontal = if (field == CourseCardField.COURSE_NAME) 1.dp else 2.dp)
                        } else {
                            Modifier
                        }
                    )
                }
                val lineHeight = lineHeightSp(field, fieldStyle.fontSizeSp, style, mode)
                val textColor = when {
                    style.cardInk != null -> color
                    !gridPresentation || field == CourseCardField.COURSE_NAME -> color
                    field == CourseCardField.CLASSROOM -> color
                    else -> secondary
                }
                // 纯字符串直走 TextStringSimpleNode (Paragraph)，替代 buildAnnotatedString (MultiParagraph)。
                Text(
                    text = entry.value,
                    modifier = fieldModifier
                        .layoutId(index)
                        .testTag("course-card-field-${field.name.lowercase()}"),
                    textAlign = textAlign,
                    color = textColor,
                    fontFamily = fontFamily,
                    fontWeight = field.fontWeight(mode),
                    fontSize = fieldStyle.fontSizeSp.sp,
                    lineHeight = lineHeight.sp,
                    letterSpacing = fieldStyle.letterSpacingSp.sp,
                    maxLines = fieldStyle.maxLines,
                    overflow = textOverflow,
                )
            }
        },
        modifier = modifier.drawWithContent {
            drawContent()
            if (overflowState.visible) {
                drawText(
                    textLayoutResult = ellipsisLayout,
                    color = overflowColor,
                    topLeft = Offset(0f, overflowState.topPx.toFloat()),
                )
            }
        },
        measurePolicy = measurePolicy,
    )
}

private class CourseCardFieldsMeasurePolicy(
    private val lines: List<CourseCardFieldEntry>,
    private val style: CourseCardStyle,
    private val mode: CourseCardMode,
    private val gridPresentation: Boolean,
    private val overflowLineHeightSp: Float,
    private val ellipsisHeightPx: Int,
    private val overflowState: OverflowMarkerState,
) : MeasurePolicy {

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int {
        if (lines.isEmpty()) return 0
        val gap = style.fieldSpacingDp.dp.roundToPx()
        val boundedWidth = if (width == Constraints.Infinity) Int.MAX_VALUE else width.coerceAtLeast(0)
        var total = 0
        for (i in lines.indices) {
            if (i > 0) total += gap
            val field = lines[i].field
            val fieldStyle = style.fieldStyles.getValue(field)
            val lineHeightPx = lineHeightSp(field, fieldStyle.fontSizeSp, style, mode)
                .sp.roundToPx().coerceAtLeast(1)
            val desiredHeight = lineHeightPx * fieldStyle.maxLines
            val fieldWidth = if (boundedWidth == Int.MAX_VALUE) {
                Constraints.Infinity
            } else {
                (boundedWidth * fieldStyle.widthFraction).roundToInt().coerceIn(0, boundedWidth)
            }
            val intrinsic = measurables[i].minIntrinsicHeight(fieldWidth)
            total += minOf(intrinsic, desiredHeight)
        }
        return total
    }

    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        // 列表卡片的 intrinsic 查询没有宽度上限，按字段自然宽度计算，
        // 不把 Constraints.Infinity 当作实际布局宽度。
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            var maxContentWidth = 0
            for (index in lines.indices) {
                val fieldWidth = measurables[index].maxIntrinsicWidth(constraints.maxHeight)
                val fraction = style.fieldStyles.getValue(lines[index].field).widthFraction
                val needed = (fieldWidth / fraction).roundToInt()
                if (needed > maxContentWidth) maxContentWidth = needed
            }
            maxContentWidth.coerceAtLeast(constraints.minWidth)
        }
        val gap = style.fieldSpacingDp.dp.roundToPx()
        val boundedHeight = constraints.hasBoundedHeight
        val contentBudget = if (boundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val count = lines.size
        val lineHeights = IntArray(count)
        val minimumHeights = IntArray(count)
        var titleIndex = -1
        for (i in 0 until count) {
            val field = lines[i].field
            if (titleIndex < 0 && field == CourseCardField.COURSE_NAME) titleIndex = i
            val lh = lineHeightSp(field, style.fieldStyles.getValue(field).fontSizeSp, style, mode)
                .sp.roundToPx().coerceAtLeast(1)
            lineHeights[i] = lh
            minimumHeights[i] = lh
        }
        // 窄列一行可能只能容纳一个字，优先为课程名分配完整行，避免只剩省略号。
        val narrowTitle = gridPresentation && titleIndex == 0 && width < 2 * lineHeights[0]
        if (narrowTitle && boundedHeight) {
            val maxLines = style.fieldStyles.getValue(lines[0].field).maxLines
            val rows = minOf(maxLines, contentBudget / lineHeights[0])
            if (rows > 1) minimumHeights[0] *= rows
        }
        val markerHeight = maxOf(overflowLineHeightSp.sp.roundToPx().coerceAtLeast(1), ellipsisHeightPx)
        var renderedCount = count
        fun requiredHeight(n: Int, withMarker: Boolean): Int {
            var sum = 0
            for (i in 0 until n) sum += minimumHeights[i]
            val visibleHeight = sum + gap * (n - 1).coerceAtLeast(0)
            return visibleHeight + if (withMarker) {
                markerHeight + if (n > 0) gap else 0
            } else 0
        }
        if (boundedHeight) {
            while (renderedCount > 0 && requiredHeight(renderedCount, false) > contentBudget) {
                renderedCount--
            }
        }
        // 省略标记只用剩余空间，不能为了放标记把本来能显示的首要字段挤掉。
        val hasOverflow = boundedHeight && renderedCount < count &&
            requiredHeight(renderedCount, true) <= contentBudget

        val placeables = ArrayList<CourseCardFieldPlacement>(renderedCount)
        var y = 0
        for (index in 0 until renderedCount) {
            val remainingCount = renderedCount - index - 1
            var restMin = 0
            for (j in (index + 1) until renderedCount) restMin += minimumHeights[j]
            val reserveForRest = restMin +
                gap * (remainingCount + if (hasOverflow) 1 else 0) +
                if (hasOverflow) markerHeight else 0
            val spacingBefore = if (placeables.isNotEmpty()) gap else 0
            val remaining = if (boundedHeight) {
                (contentBudget - y - spacingBefore - reserveForRest).coerceAtLeast(0)
            } else Int.MAX_VALUE
            val field = lines[index].field
            val fieldStyle = style.fieldStyles.getValue(field)
            val desiredHeight = lineHeights[index] * fieldStyle.maxLines
            val maxHeight = minOf(desiredHeight, remaining).coerceAtLeast(0)
            val placeable = measurables[index].measure(
                Constraints(
                    minWidth = 0,
                    maxWidth = (width * fieldStyle.widthFraction).roundToInt().coerceIn(0, width),
                    minHeight = 0,
                    maxHeight = maxHeight,
                )
            )
            y += spacingBefore
            placeables.add(CourseCardFieldPlacement(placeable, fieldStyle.horizontalAlignment))
            y += placeable.height
        }

        val markerRelativeTop = if (hasOverflow) {
            if (placeables.isNotEmpty()) y += gap
            val top = y
            y += markerHeight
            top
        } else -1

        val height = y.coerceIn(constraints.minHeight, constraints.maxHeight)
        val verticalOffset = if (style.centerY) ((height - y) / 2).coerceAtLeast(0) else 0
        overflowState.visible = hasOverflow
        overflowState.topPx = if (hasOverflow) verticalOffset + markerRelativeTop else 0

        return layout(width, height) {
            var top = verticalOffset
            for (index in placeables.indices) {
                val placement = placeables[index]
                val placeable = placement.placeable
                if (index > 0) top += gap
                val left = when (placement.alignment) {
                    CourseCardHorizontalAlignment.START -> 0
                    CourseCardHorizontalAlignment.CENTER -> (width - placeable.width) / 2
                    CourseCardHorizontalAlignment.END -> width - placeable.width
                }
                placeable.placeRelative(left.coerceAtLeast(0), top)
                top += placeable.height
            }
        }
    }
}

private data class CourseCardFieldPlacement(
    val placeable: androidx.compose.ui.layout.Placeable,
    val alignment: CourseCardHorizontalAlignment,
)

private data class CourseCardFieldEntry(
    val field: CourseCardField,
    val value: String,
)

private fun CourseCardField.value(course: Course): String? = when (this) {
    CourseCardField.COURSE_NAME -> course.courseName.takeIf(String::isNotBlank)
    CourseCardField.CLASSROOM -> course.classroom.takeIf(String::isNotBlank)
    CourseCardField.TEACHER -> course.teacher.takeIf(String::isNotBlank)
    CourseCardField.COURSE_CODE -> course.courseCode.takeIf(String::isNotBlank)?.let { "代码：$it" }
    CourseCardField.CREDIT -> CourseDisplayFormatter.formatCredit(course.credit).takeIf(String::isNotEmpty)
    CourseCardField.NOTE -> course.note.takeIf(String::isNotBlank)?.let { "备注：$it" }
    CourseCardField.WEEK_EXPRESSION -> CourseDisplayFormatter.formatCourseWeeks(
        weeks = course.weeks,
        fallbackExpression = course.weekExpression
    ).takeIf(String::isNotBlank)?.let { "周次：$it" }
}

private fun CourseCardField.fontWeight(mode: CourseCardMode): FontWeight = when (this) {
    CourseCardField.COURSE_NAME -> if (mode.isGrid) FontWeight.Bold else FontWeight.Medium
    else -> FontWeight.Normal
}

private fun lineHeightSp(
    field: CourseCardField,
    fontSizeSp: Float,
    style: CourseCardStyle,
    mode: CourseCardMode,
): Float {
    val baselineRatio = when (mode) {
        CourseCardMode.GRID, CourseCardMode.GRID_SCROLL, CourseCardMode.FOCUS -> when (field) {
            CourseCardField.COURSE_NAME -> 15f / 12f
            CourseCardField.CLASSROOM -> 14f / 11f
            else -> 13f / 10f
        }
        CourseCardMode.SCROLL -> when (field) {
            CourseCardField.COURSE_NAME -> 24f / 16f
            CourseCardField.CLASSROOM -> 20f / 14f
            CourseCardField.TEACHER -> 16f / 12f
            else -> 16f / 12f
        }
    }
    return fontSizeSp * baselineRatio * style.lineHeightScale
}
