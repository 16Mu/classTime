package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class CourseResizeCorner(val left: Boolean, val top: Boolean, val label: String) {
    TopLeft(true, true, "左上角"), TopRight(false, true, "右上角"),
    BottomLeft(true, false, "左下角"), BottomRight(false, false, "右下角")
}

internal data class CourseResizeResult(
    val startSection: Int,
    val sectionCount: Int,
    val width: CourseCardWidth
) {
    val endSection get() = startSection + sectionCount - 1
    val label get() = if (sectionCount == 1) "第${startSection}节" else "第${startSection}–${endSection}节"
}

internal fun Rect.withWidth(width: CourseCardWidth): Rect =
    Rect(left + this.width * width.start, top, left + this.width * width.end, bottom)

/** 使用实际行边界，不假设聚焦模式或滚动模式中的课节等高。 */
internal fun resizeCourse(
    rows: List<Float>, startSection: Int, sectionCount: Int,
    width: CourseCardWidth, columnWidth: Float, corner: CourseResizeCorner, delta: Offset
): CourseResizeResult {
    val start = startSection - 1
    val end = start + sectionCount
    val originalEdge = if (corner.top) start else end
    val candidates = if (corner.top) 0 until end else start + 1..rows.lastIndex
    val edge = rows[originalEdge] + delta.y
    // 等距时向更大的节次吸附，避免停在半节时留下不完整课节。
    val snapped = candidates.minWith { first, second ->
        val difference = abs(rows[first] - edge) - abs(rows[second] - edge)
        if (abs(difference) < .01f) second.compareTo(first) else difference.compareTo(0f)
    }
    val newStart = if (corner.top) snapped else start
    val newEnd = if (corner.top) end else snapped
    return CourseResizeResult(newStart + 1, newEnd - newStart, CourseCardWidth.Full)
}

internal data class CourseResizeSession(
    val source: CourseDragSource,
    val corner: CourseResizeCorner,
    val rows: List<Float>,
    val width: CourseCardWidth,
    val columnWidth: Float,
    val pointerStart: Offset,
    val gridTop: Float,
    val result: CourseResizeResult
) {
    fun moved(pointer: Offset, currentGridTop: Float): CourseResizeSession = copy(result = resizeCourse(
        rows, source.course.startSection, source.course.sectionCount, width, columnWidth, corner,
        pointer - pointerStart + Offset(0f, gridTop - currentGridTop)
    ))
}

@Composable
internal fun CourseResizeHandles(
    state: CourseDragState,
    onResize: suspend (CourseDragSource, CourseResizeResult) -> Unit,
    onError: (String) -> Unit,
    preview: @Composable (CourseDragSource, CourseResizeResult, Modifier) -> Unit,
    cornerRadiusDp: Float = 8f
) {
    val target = state.actions ?: return
    val source = target.source
    val grid = state.grids[source.week] ?: return
    val parent = state.parent?.takeIf { it.isAttached } ?: return
    val cell = grid.rectangle(source.course.dayOfWeek, source.course.startSection, source.course.sectionCount) ?: return
    val originalWidth = grid.widths[source.course.id] ?: CourseCardWidth.Full
    val current = state.resize?.result ?: CourseResizeResult(source.course.startSection, source.course.sectionCount, originalWidth)
    val bounds = grid.rectangle(source.course.dayOfWeek, current.startSection, current.sectionCount)
        ?.withWidth(current.width) ?: return
    val raw = bounds.translate(-parent.localToRoot(Offset.Zero))
    val animatedTop by animateFloatAsState(raw.top, label = "上沿吸附")
    val animatedBottom by animateFloatAsState(raw.bottom, label = "下沿吸附")
    val localBounds = Rect(raw.left, animatedTop, raw.right, animatedBottom)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val save by rememberUpdatedState(onResize)
    val reportError by rememberUpdatedState(onError)
    val selected by rememberUpdatedState(target)

    fun commit(result: CourseResizeResult) {
        state.savingResize = true
        scope.launch {
            try { save(source, result) }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) { reportError(error.message ?: "无法调整课程") }
            finally { state.resize = null; state.savingResize = false; state.actions = null }
        }
    }

    Box(Modifier.fillMaxSize()) {
        val placement = Modifier.offset { IntOffset(localBounds.left.roundToInt(), localBounds.top.roundToInt()) }
            .requiredSize(with(density) { bounds.width.toDp() }, with(density) { localBounds.height.coerceAtLeast(1f).toDp() })
        if (state.resize != null) preview(source, current, placement.testTag("resizing-course"))
        val conflict = grid.cards.firstOrNull {
            it != source.course && it.dayOfWeek == source.course.dayOfWeek &&
                it.startSection < current.startSection + current.sectionCount &&
                current.startSection < it.startSection + it.sectionCount
        }
        val color = if (conflict != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        val handleSize = 36.dp
        val handleOutset = 6.dp
        CourseResizeCorner.values().forEach { corner ->
            var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
            val cornerPoint = Offset(if (corner.left) localBounds.left else localBounds.right,
                if (corner.top) localBounds.top else localBounds.bottom)
            Box(Modifier.offset {
                val handleSizePx = with(density) { handleSize.roundToPx() }
                val outsetPx = with(density) { handleOutset.roundToPx() }
                val x = if (corner.left) cornerPoint.x.roundToInt() - outsetPx
                    else cornerPoint.x.roundToInt() + outsetPx - handleSizePx
                val y = if (corner.top) cornerPoint.y.roundToInt() - outsetPx
                    else cornerPoint.y.roundToInt() + outsetPx - handleSizePx
                IntOffset(x, y)
            }.requiredSize(handleSize).testTag("course-resize-${corner.name}")
                .onGloballyPositioned { handleCoordinates = it }
                .semantics {
                    contentDescription = "调整${corner.label}"
                    stateDescription = current.label
                    customActions = listOf(-1 to "向上一节", 1 to "向下一节").map { (step, label) ->
                        CustomAccessibilityAction(label) {
                            if (state.savingResize || state.source != null) false else {
                                val edge = if (corner.top) source.course.startSection - 1 else source.course.startSection - 1 + source.course.sectionCount
                                val next = (edge + step).coerceIn(0, grid.rows.lastIndex)
                                commit(resizeCourse(grid.rows, source.course.startSection, source.course.sectionCount,
                                    originalWidth, cell.width, corner, Offset(0f, grid.rows[next] - grid.rows[edge])))
                                true
                            }
                        }
                    }
                }
                .pointerInput(state, corner, target.source) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (state.source != null || state.savingResize) return@awaitEachGesture
                        down.consume()
                        // 控制点会跟随预览移动，因此用窗口坐标计算总位移。
                        val origin = handleCoordinates?.takeIf { it.isAttached }?.localToRoot(down.position) ?: return@awaitEachGesture
                        val gridOrigin = grid.coordinates?.takeIf { it.isAttached }?.localToRoot(Offset.Zero) ?: return@awaitEachGesture
                        // 窄卡片的触控区可能重叠，按实际按下位置选择最近的角。
                        val activeCorner = CourseResizeCorner.values().minBy { candidate ->
                            (origin - Offset(if (candidate.left) bounds.left else bounds.right,
                                if (candidate.top) bounds.top else bounds.bottom)).getDistanceSquared()
                        }
                        val currentTarget = selected
                        val course = currentTarget.source.course
                        val initial = CourseResizeSession(currentTarget.source, activeCorner, grid.rows.toList(),
                            grid.widths[course.id] ?: CourseCardWidth.Full, cell.width, origin, gridOrigin.y,
                            CourseResizeResult(course.startSection, course.sectionCount, grid.widths[course.id] ?: CourseCardWidth.Full))
                        var moved = false
                        var committed = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                                if (change.id != down.id || change.isConsumed || !parent.isAttached) break
                                val point = handleCoordinates?.takeIf { it.isAttached }?.localToRoot(change.position) ?: break
                                if (!moved && (point - origin).getDistance() >= viewConfiguration.touchSlop) moved = true
                                if (moved) {
                                    val top = grid.coordinates?.takeIf { it.isAttached }?.localToRoot(Offset.Zero)?.y ?: break
                                    val next = initial.moved(point, top)
                                    if (next.result.startSection != state.resize?.result?.startSection ||
                                        next.result.sectionCount != state.resize?.result?.sectionCount) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    state.resize = next
                                }
                                change.consume()
                                if (!change.pressed) {
                                    state.resize?.takeIf { moved && it.result != initial.result }?.let { commit(it.result); committed = true }
                                    break
                                }
                            }
                        } finally { if (!committed) state.resize = null }
                    }
                }, contentAlignment = androidx.compose.ui.Alignment.Center) {
                val active = state.resize?.corner == corner
                val lift by animateFloatAsState(if (active) 1f else 0f, label = "拖动挂耳")
                val halo = MaterialTheme.colorScheme.surface
                Canvas(Modifier.requiredSize(handleSize)) {
                    val radius = cornerRadiusDp.dp.toPx().coerceIn(6.dp.toPx(), 14.dp.toPx())
                    val outer = radius + (3f + 2f * lift).dp.toPx()
                    val outset = handleOutset.toPx()
                    val cornerInCanvas = Offset(
                        if (corner.left) outset else size.width - outset,
                        if (corner.top) outset else size.height - outset
                    )
                    val pivot = cornerInCanvas + Offset(if (corner.left) radius else -radius, if (corner.top) radius else -radius)
                    val start = if (corner.top) { if (corner.left) 180f else 270f } else if (corner.left) 90f else 0f
                    fun arc(ink: androidx.compose.ui.graphics.Color, thickness: Float) = drawArc(
                        ink, start, 90f, false, pivot - Offset(outer, outer), Size(outer * 2, outer * 2),
                        style = Stroke(thickness.dp.toPx(), cap = StrokeCap.Round))
                    arc(halo, 5f + lift)
                    arc(color, 3f + lift)
                }
            }
        }
    }
}
