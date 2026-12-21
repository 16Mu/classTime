package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.wind.ggbond.classtime.ui.screen.main.components.safeParseColor
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt

private data class PreviewCourse(val day: Int, val section: Int, val span: Int = 2)

// 两种模式共用课程及顺序，位置、跨度、配色和聚焦占用区域始终对应。
private val PreviewCourses = listOf(
    PreviewCourse(0, 0), PreviewCourse(0, 10),
    PreviewCourse(1, 5),
    PreviewCourse(2, 0), PreviewCourse(2, 10),
    PreviewCourse(4, 5), PreviewCourse(4, 10),
    PreviewCourse(0, 4), PreviewCourse(1, 0),
    PreviewCourse(1, 10), PreviewCourse(2, 5), PreviewCourse(4, 0),
)
private val PreviewEasing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

@Composable
internal fun TimetableDisplayModeSelector(
    adaptive: Boolean,
    onModeSelected: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    focus: Boolean = false,
) {
    val animationsEnabled = android.animation.ValueAnimator.areAnimatorsEnabled()
    val focusProgress = animateFloatAsState(
        targetValue = if (focus) 1f else 0f,
        animationSpec = tween(if (animationsEnabled) 240 else 0, easing = LinearOutSlowInEasing),
        label = "聚焦开关对应的布局",
    )
    val scrollPosition = remember { Animatable(0f) }
    var scrollForward by remember { mutableStateOf(true) }
    LaunchedEffect(focus, animationsEnabled) {
        if (!animationsEnabled) {
            scrollPosition.snapTo(0f)
            return@LaunchedEffect
        }
        // 开关变化立即中断自动滚动，留出一秒比较布局；随后从当前位置继续。
        delay(1000)
        while (isActive) {
            val target = if (scrollForward) 1f else 0f
            scrollPosition.animateTo(target, tween(
                durationMillis = (2200 * abs(target - scrollPosition.value)).roundToInt(),
                easing = PreviewEasing,
            ))
            scrollForward = !scrollForward
            delay(800)
        }
    }
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ModePreviewCard(
            title = "总览", adaptive = true,
            selected = adaptive, focusProgress = focusProgress, scrollProgress = scrollPosition.asState(),
            onClick = { onModeSelected(true) }, modifier = Modifier.weight(1f),
        )
        ModePreviewCard(
            title = "滚动", adaptive = false,
            selected = !adaptive, focusProgress = focusProgress, scrollProgress = scrollPosition.asState(),
            onClick = { onModeSelected(false) }, modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ModePreviewCard(
    title: String,
    adaptive: Boolean,
    selected: Boolean,
    focusProgress: State<Float>,
    scrollProgress: State<Float>,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val isDark = LocalAppDarkTheme.current
    val cardModifier = modifier
        .clip(shape)
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .testTag(if (adaptive) "display-mode-overview" else "display-mode-scroll")

    val cardContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isGlass && selected) {
                        Modifier.background(colors.primary.copy(alpha = if (isDark) 0.16f else 0.12f))
                    } else {
                        Modifier
                    }
                )
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TimetableModeAnimation(adaptive, focusProgress, scrollProgress)
            Row(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                RadioButton(selected = selected, onClick = null)
            }
        }
    }

    if (isGlass) {
        GlassPanelSurface(
            modifier = cardModifier.then(
                if (selected) {
                    Modifier.border(2.dp, colors.primary, shape)
                } else {
                    Modifier
                }
            ),
            shape = shape,
            tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            tonalFallbackColor = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        ) {
            cardContent()
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = if (selected) colors.secondaryContainer else colors.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(
                if (selected) 2.dp else 1.dp,
                if (selected) colors.primary else colors.outlineVariant,
            ),
        ) {
            cardContent()
        }
    }
}

@Composable
private fun TimetableModeAnimation(adaptive: Boolean, focusProgress: State<Float>, scrollProgress: State<Float>) {
    val colors = MaterialTheme.colorScheme
    val occupiedDays = remember { PreviewCourses.map { it.day }.toSet() }
    val occupiedSections = remember {
        PreviewCourses.flatMap { it.section until it.section + it.span }.toSet()
    }
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val textStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 11.sp)
    val days = remember(textMeasurer, textStyle) {
        listOf("一", "二", "三", "四", "五").map {
            textMeasurer.measure(it, textStyle)
        }
    }
    val sections = remember(textMeasurer, textStyle) {
        (1..12).map { textMeasurer.measure(it.toString(), textStyle) }
    }
    val palette = rememberPreviewPalette(grid = true, count = PreviewCourses.size)
    val courseColors = remember(palette) {
        palette.rows.map { safeParseColor(palette.colors.getValue(it.courseName)) }
    }
    val frame = RoundedCornerShape(8.dp)
    Canvas(
        Modifier.fillMaxWidth().height(224.dp)
            .clip(frame)
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, frame)
            .testTag(if (adaptive) "overview-animation" else "scroll-animation"),
    ) {
        // 只在绘制阶段读取动画值，选中状态变化不会重启动画。
        val scrollFraction = scrollProgress.value
        val focusFraction = focusProgress.value
        val inset = 4.dp.toPx()
        val gutter = 16.dp.toPx()
        val left = inset + gutter
        val right = size.width - inset - 4.dp.toPx()
        val top = 24.dp.toPx()
        val bottom = size.height - inset
        val width = (right - left).coerceAtLeast(1f)
        val height = (bottom - top).coerceAtLeast(1f)
        val columns = previewTracks(days.size, width, occupiedDays, 12.dp.toPx(), focusFraction)
        val rows = if (adaptive) {
            previewTracks(12, height, occupiedSections, 10.dp.toPx(), focusFraction)
        } else {
            List(12) { index -> lerp(26.dp.toPx(), if (index in occupiedSections) 26.dp.toPx() else 10.dp.toPx(), focusFraction) }
        }
        val columnOffsets = columns.runningFold(0f, Float::plus)
        val rowOffsets = rows.runningFold(0f, Float::plus)
        val scroll = if (adaptive) 0f else (rowOffsets.last() - height).coerceAtLeast(0f) * scrollFraction
        days.forEachIndexed { index, label ->
            val alpha = 1f
            drawPreviewLabel(label, Offset(left + columnOffsets[index] + columns[index] / 2f, 12.dp.toPx()), colors.onSurfaceVariant, alpha)
        }
        clipRect(inset, top, size.width - inset, bottom) {
            if (adaptive) {
                columnOffsets.drop(1).dropLast(1).forEach { x ->
                    drawLine(colors.outlineVariant.copy(alpha = 0.35f), Offset(left + x, top), Offset(left + x, bottom))
                }
                rowOffsets.drop(1).dropLast(1).forEach { y ->
                    drawLine(colors.outlineVariant.copy(alpha = 0.35f), Offset(left, top + y), Offset(right, top + y))
                }
            }
            sections.forEachIndexed { index, label ->
                val alpha = 1f
                drawPreviewLabel(label, Offset(inset + gutter / 2f, top + rowOffsets[index] + rows[index] / 2f - scroll), colors.onSurfaceVariant, alpha)
            }
            PreviewCourses.forEachIndexed { index, course ->
                val gap = 1.5.dp.toPx()
                drawRoundRect(
                    color = courseColors[index % courseColors.size],
                    topLeft = Offset(left + columnOffsets[course.day] + gap, top + rowOffsets[course.section] - scroll + gap),
                    size = Size(
                        (columns[course.day] - gap * 2).coerceAtLeast(1f),
                        (rowOffsets[course.section + course.span] - rowOffsets[course.section] - gap * 2).coerceAtLeast(1f),
                    ),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
        }
        if (!adaptive) {
            val thumbHeight = height * (height / rowOffsets.last()).coerceAtMost(1f)
            val trackWidth = 2.dp.toPx()
            drawRoundRect(colors.outlineVariant.copy(alpha = 0.35f), Offset(size.width - inset, top), Size(trackWidth, height), CornerRadius(trackWidth))
            drawRoundRect(colors.onSurfaceVariant.copy(alpha = 0.65f), Offset(size.width - inset, top + (height - thumbHeight).coerceAtLeast(0f) * scrollFraction), Size(trackWidth, thumbHeight), CornerRadius(trackWidth))
        }
    }
}

private fun previewTracks(count: Int, extent: Float, occupied: Set<Int>, compactSize: Float, progress: Float): List<Float> {
    // 与正式课表相同：空轨道收窄，腾出的空间分配给有课程的轨道。
    val expanded = (extent - compactSize * (count - occupied.size)) / occupied.size
    return List(count) { index -> lerp(extent / count, if (index in occupied) expanded else compactSize, progress) }
}

private fun DrawScope.drawPreviewLabel(label: TextLayoutResult, center: Offset, color: Color, alpha: Float) {
    if (alpha <= 0f) return
    drawText(label, color = color.copy(alpha = alpha), topLeft = center - Offset(label.size.width / 2f, label.size.height / 2f))
}
