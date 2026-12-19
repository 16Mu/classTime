package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardFontFamily
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardHorizontalAlignment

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
) {
    val lines = remember(course, style, mode, startLabel) {
        val fields = style.fieldOrder.filter { style.fieldStyles[it]?.visible == true }
            .mapNotNull { field -> field.value(course)?.let { field to if (field == CourseCardField.CLASSROOM && gridPresentation) (if (style.prefixAt) "@" else "") + it.removePrefix("@") else it } }
        buildList {
            if (style.showStart && startLabel != null) add(CourseCardFieldLine(listOf(CourseCardField.TEACHER to startLabel)))
            fields.forEach { add(CourseCardFieldLine(listOf(it))) }
        }
    }
    val inkBase = color.copy(alpha = 1f)
    val basePillAlpha = if (inkBase.luminance() > 0.5f) 0.16f else 0.13f
    val locationBackground = inkBase.copy(alpha = (basePillAlpha * color.alpha).coerceIn(0.03f, 0.18f))
    val locationColor = color
    val secondary = if (gridPresentation) gridSecondaryColor(color, background) else color
    val locationShape = RoundedCornerShape(minOf(8f, style.cornerRadiusDp).dp)
    val fontFamily = style.fontFamily.toComposeFontFamily()
    val overflowLineHeight = lines.firstOrNull()?.fields?.maxOfOrNull { (field, _) ->
        lineHeightSp(field, style.fieldStyles.getValue(field).fontSizeSp, style, mode)
    }?.sp ?: 12.sp

    Layout(
        content = {
            lines.forEachIndexed { index, line ->
                val leadField = line.fields.first().first
                // 七列宽度会因整像素取整相差 1px，课程名额外留出 2dp 稳定折行。
                val fieldModifier = if (gridPresentation && line.fields.singleOrNull()?.first == CourseCardField.CLASSROOM) {
                    Modifier
                        .clip(locationShape)
                        .background(locationBackground)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                } else {
                    Modifier.fillMaxWidth().then(
                        if (gridPresentation) Modifier.padding(horizontal = if (leadField == CourseCardField.COURSE_NAME) 1.dp else 2.dp) else Modifier
                    )
                }
                val annotatedText = buildAnnotatedString {
                    line.fields.forEachIndexed { fieldIndex, (field, value) ->
                        if (fieldIndex > 0) append(" · ")
                        val fieldStyle = style.fieldStyles.getValue(field)
                        withStyle(
                            SpanStyle(
                                fontSize = fieldStyle.fontSizeSp.sp,
                                letterSpacing = fieldStyle.letterSpacingSp.sp,
                                fontWeight = field.fontWeight(mode),
                            )
                        ) { append(value) }
                    }
                }
                val lineHeight = line.fields.maxOf { (field, _) ->
                    lineHeightSp(field, style.fieldStyles.getValue(field).fontSizeSp, style, mode)
                }
                Text(
                    text = annotatedText,
                    modifier = fieldModifier
                        .layoutId(index)
                        .testTag("course-card-field-${leadField.name.lowercase()}"),
                    textAlign = if (style.centerX) androidx.compose.ui.text.style.TextAlign.Center else null,
                    color = when {
                        style.cardInk != null -> color
                        !gridPresentation || leadField == CourseCardField.COURSE_NAME -> color
                        leadField == CourseCardField.CLASSROOM -> locationColor
                        else -> secondary
                    },
                    fontFamily = fontFamily,
                    fontSize = style.fieldStyles.getValue(leadField).fontSizeSp.sp,
                    lineHeight = lineHeight.sp,
                    letterSpacing = style.fieldStyles.getValue(leadField).letterSpacingSp.sp,
                    maxLines = line.maxLines(style),
                    overflow = if (gridPresentation) TextOverflow.Clip else TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "…",
                modifier = Modifier.layoutId(OVERFLOW_LAYOUT_ID),
                color = color.copy(alpha = 0.72f),
                fontFamily = fontFamily,
                fontSize = lines.firstOrNull()?.fields?.firstOrNull()?.first?.let { style.fieldStyles.getValue(it).fontSizeSp.sp } ?: 10.sp,
                lineHeight = overflowLineHeight,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        },
        modifier = modifier,
    ) { measurables, constraints ->
        // 列表卡片的 intrinsic 查询没有宽度上限，按字段自然宽度计算，
        // 不把 Constraints.Infinity 当作实际布局宽度。
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            val contentWidth = lines.mapIndexed { index, line ->
                val fieldWidth = measurables[index].maxIntrinsicWidth(constraints.maxHeight)
                val fraction = style.fieldStyles.getValue(line.fields.single().first).widthFraction
                (fieldWidth / fraction).roundToInt()
            }.maxOrNull() ?: 0
            contentWidth.coerceAtLeast(constraints.minWidth)
        }
        val gap = style.fieldSpacingDp.dp.roundToPx()
        val boundedHeight = constraints.hasBoundedHeight
        val contentBudget = if (boundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val lineHeights = lines.map { line ->
            with(this) {
                line.fields.maxOf { (field, _) ->
                    lineHeightSp(field, style.fieldStyles.getValue(field).fontSizeSp, style, mode)
                }.sp.roundToPx().coerceAtLeast(1)
            }
        }
        // 窄列一行可能只能容纳一个字，优先为课程名分配完整行，避免只剩省略号。
        val title = lines.indexOfFirst { it.fields.single().first == CourseCardField.COURSE_NAME }
        val minimumHeights = lineHeights.toMutableList()
        val narrowTitle = gridPresentation && title >= 0 && width < 2 * lineHeights[title]
        if (narrowTitle && boundedHeight && title == 0) {
            val rows = minOf(lines[0].maxLines(style), contentBudget / lineHeights[0])
            if (rows > 1) minimumHeights[0] *= rows
        }
        val markerHeight = overflowLineHeight.roundToPx().coerceAtLeast(1)
        var renderedCount = lines.size
        fun requiredHeight(count: Int, withMarker: Boolean): Int {
            val visibleHeight = minimumHeights.take(count).sum() + gap * (count - 1).coerceAtLeast(0)
            return visibleHeight + if (withMarker) {
                markerHeight + if (count > 0) gap else 0
            } else 0
        }
        if (boundedHeight) {
            while (renderedCount > 0 && requiredHeight(renderedCount, false) > contentBudget) {
                renderedCount--
            }
        }
        // 省略标记只用剩余空间，不能为了放标记把本来能显示的首要字段挤掉。
        val hasOverflow = boundedHeight && renderedCount < lines.size &&
            requiredHeight(renderedCount, true) <= contentBudget
        val markerIndex = lines.size
        val placeables = mutableListOf<CourseCardFieldPlacement>()
        var y = 0
        lines.take(renderedCount).forEachIndexed { index, line ->
            val remainingCount = renderedCount - index - 1
            val reserveForRest = minimumHeights.drop(index + 1).take(remainingCount).sum() +
                gap * (remainingCount + if (hasOverflow) 1 else 0) +
                if (hasOverflow) markerHeight else 0
            val spacingBefore = if (placeables.isNotEmpty()) gap else 0
            val remaining = if (boundedHeight) {
                (contentBudget - y - spacingBefore - reserveForRest).coerceAtLeast(0)
            } else Int.MAX_VALUE
            val lineHeight = lineHeights[index]
            val desiredHeight = lineHeight * line.maxLines(style)
            val maxHeight = minOf(desiredHeight, remaining).coerceAtLeast(0)
            val field = line.fields.single().first
            val fieldStyle = style.fieldStyles.getValue(field)
            val measurable = measurables[index]
            val placeable = measurable.measure(
                Constraints(
                    minWidth = 0,
                    maxWidth = (width * fieldStyle.widthFraction).roundToInt().coerceIn(0, width),
                    minHeight = 0,
                    maxHeight = maxHeight,
                )
            )
            y += spacingBefore
            placeables += CourseCardFieldPlacement(placeable, fieldStyle.horizontalAlignment)
            y += placeable.height
        }
        if (hasOverflow) {
            if (placeables.isNotEmpty()) y += gap
            val marker = measurables[markerIndex].measure(
                Constraints(
                    minWidth = 0,
                    maxWidth = width,
                    minHeight = 0,
                    maxHeight = markerHeight,
                )
            )
            placeables += CourseCardFieldPlacement(marker, CourseCardHorizontalAlignment.START)
            y += marker.height
        }

        val height = y.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var top = if (style.centerY) ((height - y) / 2).coerceAtLeast(0) else 0
            placeables.forEachIndexed { index, placement ->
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

private const val OVERFLOW_LAYOUT_ID = "course-card-overflow"

/** 只在对比度足够时减轻次要文字，兼容手动选择的深色和中间色。 */
private fun gridSecondaryColor(text: Color, fill: Color): Color {
    // 让教师、学分等辅助字段明显退到课程名之后，同时保留足够对比度。
    val muted = lerp(text, fill, 0.32f)
    val a = muted.luminance()
    val b = fill.luminance()
    return if ((maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f) >= 4.5f) muted else text
}

private data class CourseCardFieldPlacement(
    val placeable: androidx.compose.ui.layout.Placeable,
    val alignment: CourseCardHorizontalAlignment,
)

private data class CourseCardFieldLine(val fields: List<Pair<CourseCardField, String>>) {
    fun maxLines(style: CourseCardStyle): Int = fields.maxOf { (field, _) -> style.fieldStyles.getValue(field).maxLines }
}

private fun CourseCardField.value(course: Course): String? = when (this) {
    CourseCardField.COURSE_NAME -> course.courseName.takeIf(String::isNotBlank)
    CourseCardField.CLASSROOM -> course.classroom.takeIf(String::isNotBlank)
    CourseCardField.TEACHER -> course.teacher.takeIf(String::isNotBlank)
    CourseCardField.COURSE_CODE -> course.courseCode.takeIf(String::isNotBlank)?.let { "代码：$it" }
    CourseCardField.CREDIT -> course.credit.takeIf { it > 0f }?.let {
        "${if (it % 1f == 0f) it.toInt() else it}学分"
    }
    CourseCardField.NOTE -> course.note.takeIf(String::isNotBlank)?.let { "备注：$it" }
    CourseCardField.WEEK_EXPRESSION -> course.weekExpression.takeIf(String::isNotBlank)?.let { "周次：$it" }
        ?: course.weeks.takeIf { it.isNotEmpty() }?.let { weeks -> "周次：第${weeks.sorted().joinToString("、")}周" }
}

private fun CourseCardField.fontWeight(mode: CourseCardMode): FontWeight = when (this) {
    CourseCardField.COURSE_NAME -> if (mode.isGrid) FontWeight.Bold else FontWeight.Medium
    else -> FontWeight.Normal
}

private fun CourseCardFontFamily.toComposeFontFamily(): FontFamily = when (this) {
    CourseCardFontFamily.DEFAULT -> FontFamily.Default
    CourseCardFontFamily.SANS_SERIF -> FontFamily.SansSerif
    CourseCardFontFamily.SERIF -> FontFamily.Serif
    CourseCardFontFamily.MONOSPACE -> FontFamily.Monospace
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
