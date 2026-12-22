package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardWidth

internal data class CourseDragSource(val week: Int, val course: Course, val grabbedSection: Int)
internal data class CourseDragTarget(val week: Int, val day: Int, val startSection: Int)
internal data class CourseActionTarget(val source: CourseDragSource, val bounds: Rect)
internal enum class CoursePressPhase { Idle, AwaitingDrag, Dragging }

internal const val COURSE_DRAG_HOLD_MILLIS = 800L

internal class CourseDragState {
    var source by mutableStateOf<CourseDragSource?>(null)
    var actions by mutableStateOf<CourseActionTarget?>(null)
    var resize by mutableStateOf<CourseResizeSession?>(null)
    var savingResize by mutableStateOf(false)
    var phase by mutableStateOf(CoursePressPhase.Idle)
    var pointer by mutableStateOf(Offset.Zero)
    val lifted get() = phase == CoursePressPhase.Dragging
    var moved by mutableStateOf(false)
    var sourceBounds by mutableStateOf(Rect.Zero)
    var grabOffset = Offset.Zero
    var compactProgress = 0f
    var parent: LayoutCoordinates? = null
    val grids: MutableMap<Int, CourseDragGrid> = HashMap()

    fun end() {
        source = null
        phase = CoursePressPhase.Idle
        moved = false
    }
}

internal class CourseDragGrid {
    var coordinates: LayoutCoordinates? = null
    var rows: List<Float> = emptyList()
    var columns: List<Float> = emptyList()
    var days: List<Int> = emptyList()
    var cards: List<Course> = emptyList()
    var widths: Map<Long, CourseCardWidth> = emptyMap()
    var compactProgress = 0f

    fun sourceAt(week: Int, point: Offset): CourseDragSource? {
        val (_, day, section) = targetAt(week, point, 1, 0) ?: return null
        val course = cards.firstOrNull {
            it.dayOfWeek == day && section in it.startSection until it.startSection + it.sectionCount
        } ?: return null
        if (cardRectangle(course)?.contains(point) != true) return null
        return CourseDragSource(week, course, section - course.startSection)
    }

    fun targetAt(week: Int, point: Offset, span: Int, grabbedSection: Int): CourseDragTarget? {
        val layout = coordinates?.takeIf { it.isAttached } ?: return null
        val local = point - layout.positionInRoot()
        val dayIndex = columns.intervalAt(local.x)
        val sectionIndex = rows.intervalAt(local.y)
        if (dayIndex !in days.indices || sectionIndex < 0 || span >= rows.size) return null
        val section = (sectionIndex + 1 - grabbedSection).coerceIn(1, rows.size - span)
        return CourseDragTarget(week, days[dayIndex], section)
    }

    private fun List<Float>.intervalAt(position: Float): Int {
        if (isEmpty() || position < first() || position >= last()) return -1
        val boundary = binarySearch(position)
        return if (boundary >= 0) boundary else -boundary - 2
    }

    fun rectangle(day: Int, section: Int, span: Int): Rect? {
        val coordinate = coordinates?.takeIf { it.isAttached }?.positionInRoot() ?: return null
        val index = days.indexOf(day)
        val left = columns.getOrNull(index) ?: return null
        val right = columns.getOrNull(index + 1) ?: return null
        val top = rows.getOrNull(section - 1) ?: return null
        val bottom = rows.getOrNull(section - 1 + span) ?: return null
        return Rect(coordinate.x + left, coordinate.y + top, coordinate.x + right, coordinate.y + bottom)
    }

    fun cardRectangle(course: Course): Rect? = rectangle(course.dayOfWeek, course.startSection, course.sectionCount)
        ?.withWidth(widths[course.id] ?: CourseCardWidth.Full)

    fun findConflict(source: CourseDragSource, target: CourseDragTarget): Course? = cards.firstOrNull { existing ->
        val isSameOccurrence = existing.id == source.course.id && target.week == source.week
        !isSameOccurrence &&
            existing.dayOfWeek == target.day &&
            existing.startSection < target.startSection + source.course.sectionCount &&
            target.startSection < existing.startSection + existing.sectionCount
    }
}

internal fun Modifier.courseDragInput(
    state: CourseDragState,
    currentWeek: () -> Int,
    onLongPress: () -> Unit,
    onReady: () -> Unit,
    onDrop: (CourseDragSource, CourseDragTarget) -> Unit
) = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // 已选中时把后续手势交给四角控制点和操作菜单。
        if (state.actions != null || state.savingResize) return@awaitEachGesture
        val parent = state.parent?.takeIf { it.isAttached } ?: return@awaitEachGesture
        val week = currentWeek()
        val grid = state.grids[week] ?: return@awaitEachGesture
        val pressed = grid.sourceAt(week, parent.localToRoot(down.position)) ?: return@awaitEachGesture
        val slop = viewConfiguration.touchSlop
        var pressPosition = down.position
        val releasedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                if (change == null || change.id != down.id || !change.pressed ||
                    (change.position - down.position).getDistance() >= slop) break
                pressPosition = change.position
            }
            true
        }
        if (releasedBeforeHold == true || !parent.isAttached) return@awaitEachGesture
        val bounds = grid.cardRectangle(pressed.course) ?: return@awaitEachGesture
        state.pointer = parent.localToRoot(pressPosition)
        state.sourceBounds = bounds
        state.grabOffset = state.pointer - bounds.topLeft
        state.compactProgress = grid.compactProgress
        state.source = pressed
        state.phase = CoursePressPhase.AwaitingDrag
        state.actions = CourseActionTarget(pressed, bounds)
        var keepActions = false
        try {
            onLongPress()
            // 第一次长按只打开菜单。继续按住完整等待时间，才把同一次手势交给拖动。
            val releasedWhileWaiting = withTimeoutOrNull(COURSE_DRAG_HOLD_MILLIS) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                        ?: return@withTimeoutOrNull false
                    if (change.id != down.id || change.isConsumed || !parent.isAttached) {
                        return@withTimeoutOrNull false
                    }
                    pressPosition = change.position
                    change.consume()
                    if (!change.pressed) break
                }
                true
            }
            if (releasedWhileWaiting != null) {
                keepActions = releasedWhileWaiting
                return@awaitEachGesture
            }
            state.actions = null
            state.phase = CoursePressPhase.Dragging
            // 等待期间的手指微动不计为拖动，也不让卡片在进入拖动时跳位。
            state.grabOffset = parent.localToRoot(pressPosition) - bounds.topLeft
            state.pointer = parent.localToRoot(pressPosition)
            val dragStart = pressPosition
            onReady()
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed || !parent.isAttached) break
                // 系统取消会发送已消费的抬起；只有真实抬起才能提交调课。
                state.pointer = parent.localToRoot(change.position)
                if (!state.moved && (change.position - dragStart).getDistance() >= slop) state.moved = true
                change.consume()
                if (!change.pressed) {
                    if (state.moved) {
                        val targetWeek = currentWeek()
                        state.grids[targetWeek]?.targetAt(targetWeek, state.pointer, pressed.course.sectionCount, pressed.grabbedSection)
                            ?.let { onDrop(pressed, it) }
                    }
                    break
                }
            }
        } finally {
            if (!keepActions) state.actions = null
            state.end()
        }
    }
}

@Composable
internal fun CourseDragOverlay(
    state: CourseDragState,
    week: Int,
    card: @Composable (Modifier) -> Unit
) {
    val source = state.source ?: return
    val parentOrigin = state.parent?.takeIf { it.isAttached }?.positionInRoot() ?: return
    val grid = state.grids[week]
    val placeholder = MaterialTheme.colorScheme.onSurface
    val errorColor = MaterialTheme.colorScheme.error
    val density = LocalDensity.current
    val bounds = state.sourceBounds
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            if (!state.lifted) return@Canvas
            val target = grid?.targetAt(week, state.pointer, source.course.sectionCount, source.grabbedSection)
            val targetRect = target?.let { grid?.rectangle(it.day, it.startSection, source.course.sectionCount) }
            if (target != null && targetRect != null) {
                val conflict = grid.findConflict(source, target)
                val inset = 1.dp.toPx()
                val rect = targetRect.deflate(inset)
                val origin = rect.topLeft - parentOrigin
                val radius = CornerRadius(5.dp.toPx())
                val fill = if (conflict != null) errorColor.copy(alpha = .18f) else placeholder.copy(alpha = .12f)
                val stroke = if (conflict != null) errorColor.copy(alpha = .75f) else placeholder.copy(alpha = .3f)
                drawRoundRect(fill, origin, rect.size, radius)
                drawRoundRect(stroke, origin, rect.size, radius,
                    style = Stroke(1.dp.toPx()))
            }
        }
        if (state.lifted) {
            val ink = MaterialTheme.colorScheme.primary
            card(Modifier.requiredSize(
                width = with(density) { bounds.width.toDp() },
                height = with(density) { bounds.height.toDp() }
            ).graphicsLayer {
                val origin = state.pointer - state.grabOffset - parentOrigin
                translationX = origin.x
                translationY = origin.y
                transformOrigin = TransformOrigin(
                    (state.grabOffset.x / bounds.width).coerceIn(0f, 1f),
                    (state.grabOffset.y / bounds.height).coerceIn(0f, 1f)
                )
                scaleX = 1.04f
                scaleY = 1.04f
                shadowElevation = 12.dp.toPx()
                shape = RoundedCornerShape(5.dp)
                clip = false
            }.drawWithContent {
                drawContent()
                val r = 8.dp.toPx()
                val extent = r + 4.dp.toPx()
                CourseResizeCorner.entries.forEach { corner ->
                    val pivot = Offset(if (corner.left) r else size.width - r, if (corner.top) r else size.height - r)
                    val start = if (corner.top) { if (corner.left) 180f else 270f } else if (corner.left) 90f else 0f
                    drawArc(ink, start, 90f, false, pivot - Offset(extent, extent), androidx.compose.ui.geometry.Size(extent * 2, extent * 2),
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
            })
        }
    }
}

/**
 * 阶段一（继续按住蓄力拖动）时叠加在目标课程卡片上的柔和进度高亮描边。
 */
@Composable
internal fun AwaitingDragCardHighlight(
    anchor: Rect,
    progress: Float,
    cornerRadiusDp: Float = 8f
) {
    if (anchor.width <= 1f || anchor.height <= 1f) return
    val primary = MaterialTheme.colorScheme.primary
    val fullPath = remember { Path() }
    val segmentPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    Canvas(Modifier.fillMaxSize()) {
        val clamped = progress.coerceIn(0f, 1f)
        val radiusPx = cornerRadiusDp.dp.toPx().coerceIn(4.dp.toPx(), 14.dp.toPx())
        val cornerRadius = CornerRadius(radiusPx, radiusPx)
        // 卡片内部轻柔高亮随蓄力进度渐强
        drawRoundRect(
            color = primary.copy(alpha = 0.06f + 0.12f * clamped),
            topLeft = anchor.topLeft,
            size = anchor.size,
            cornerRadius = cornerRadius
        )
        // 柔和底框
        drawRoundRect(
            color = primary.copy(alpha = 0.28f),
            topLeft = anchor.topLeft,
            size = anchor.size,
            cornerRadius = cornerRadius,
            style = Stroke(width = 1.5.dp.toPx())
        )
        // 蓄力进度描边沿卡片四周推进
        if (clamped > 0f) {
            fullPath.reset()
            fullPath.addRoundRect(RoundRect(anchor, cornerRadius))
            pathMeasure.setPath(fullPath, forceClosed = false)
            segmentPath.reset()
            pathMeasure.getSegment(0f, pathMeasure.length * clamped, segmentPath, startWithMoveTo = true)
            drawPath(
                path = segmentPath,
                color = primary.copy(alpha = 0.72f + 0.28f * clamped),
                style = Stroke(width = (2f + 1.5f * clamped).dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}
