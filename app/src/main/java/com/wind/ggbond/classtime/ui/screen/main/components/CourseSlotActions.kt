package com.wind.ggbond.classtime.ui.screen.main.components

import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import com.kyant.shapes.Capsule
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassOverlayPopup
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassBackdropHost
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassChromeSurface
import kotlin.math.roundToInt

private val ActionStripShape = RoundedCornerShape(12.dp)

internal enum class PlacementSide {
    ABOVE,
    BELOW,
    LEFT,
    RIGHT,
    CENTER
}

internal data class CourseActionPlacement(
    val offset: IntOffset,
    val side: PlacementSide,
    val arrowCenterX: Float? = null
)

/**
 * 以目标课程卡片在父容器中的位置计算功能条放置方案：
 * 1. 优先放在卡片上方（ABOVE），紧贴 anchorGap；
 * 2. 上方空间不足（如第 1 节/左上角/右上角或靠近星期栏）时放在下方（BELOW）；
 * 3. 上下均放不下（如跨 10–12 节超长卡片或横屏极矮视口）时优先放在空间充裕的侧边（RIGHT / LEFT）；
 * 4. 侧边也放不下时回退至卡片可见区中心（CENTER）。
 */
internal class CourseActionPositionProvider(
    private val anchor: Rect,
    private val anchorGap: Int,
    private val edgeMargin: Int = anchorGap,
    private val viewportTop: Int = 0
) : PopupPositionProvider {

    fun calculatePlacement(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): CourseActionPlacement {
        val popupW = popupContentSize.width.coerceAtLeast(0)
        val popupH = popupContentSize.height.coerceAtLeast(0)

        val containerLeft = maxOf(0, anchorBounds.left)
        val containerRight = minOf(windowSize.width, anchorBounds.right)
        val containerTop = maxOf(0, maxOf(anchorBounds.top + viewportTop, anchorBounds.top))
        val containerBottom = minOf(windowSize.height, anchorBounds.bottom)

        val leftBound = if (containerRight - containerLeft >= popupW + edgeMargin * 2) {
            containerLeft + edgeMargin
        } else {
            containerLeft
        }
        val rightBound = if (containerRight - containerLeft >= popupW + edgeMargin * 2) {
            containerRight - edgeMargin
        } else {
            containerRight
        }
        val topBound = if (containerBottom - containerTop >= popupH + edgeMargin * 2) {
            containerTop + edgeMargin
        } else {
            containerTop
        }
        val bottomBound = if (containerBottom - containerTop >= popupH + edgeMargin * 2) {
            containerBottom - edgeMargin
        } else {
            containerBottom
        }

        val anchorLeft = anchorBounds.left + anchor.left
        val anchorRight = anchorBounds.left + anchor.right
        val anchorTop = anchorBounds.top + anchor.top
        val anchorBottom = anchorBounds.top + anchor.bottom
        val anchorCenterX = anchorBounds.left + anchor.center.x

        val maxX = maxOf(leftBound, rightBound - popupW)
        val maxY = maxOf(topBound, bottomBound - popupH)
        val horizontalX = (anchorCenterX - popupW / 2f).roundToInt().coerceIn(leftBound, maxX)

        // 1. 优先 ABOVE（卡片上方）
        val aboveY = anchorTop.roundToInt() - anchorGap - popupH
        if (aboveY >= topBound && aboveY + popupH <= bottomBound) {
            return CourseActionPlacement(
                offset = IntOffset(horizontalX, aboveY),
                side = PlacementSide.ABOVE,
                arrowCenterX = (anchorCenterX - horizontalX).coerceIn(0f, popupW.toFloat())
            )
        }

        // 2. 次选 BELOW（卡片下方）
        val belowY = anchorBottom.roundToInt() + anchorGap
        if (belowY >= topBound && belowY + popupH <= bottomBound) {
            return CourseActionPlacement(
                offset = IntOffset(horizontalX, belowY),
                side = PlacementSide.BELOW,
                arrowCenterX = (anchorCenterX - horizontalX).coerceIn(0f, popupW.toFloat())
            )
        }

        // 计算可见区垂直居中 Y（供侧边放置与中心回退复用）
        val visibleTop = anchorTop.coerceIn(topBound.toFloat(), bottomBound.toFloat())
        val visibleBottom = anchorBottom.coerceIn(topBound.toFloat(), bottomBound.toFloat())
        val centeredY = (((visibleTop + visibleBottom) / 2f) - popupH / 2f)
            .roundToInt()
            .coerceIn(topBound, maxY)

        // 3. 上下均放不下时优先侧边放置（卡片在左半边优先 RIGHT，右半边优先 LEFT）
        val containerCenterX = (containerLeft + containerRight) / 2f
        val rightX = anchorRight.roundToInt() + anchorGap
        val leftX = anchorLeft.roundToInt() - anchorGap - popupW
        val rightFits = rightX >= leftBound && rightX + popupW <= rightBound
        val leftFits = leftX >= leftBound && leftX + popupW <= rightBound

        if (anchorCenterX <= containerCenterX) {
            if (rightFits) {
                return CourseActionPlacement(IntOffset(rightX, centeredY), PlacementSide.RIGHT, null)
            }
            if (leftFits) {
                return CourseActionPlacement(IntOffset(leftX, centeredY), PlacementSide.LEFT, null)
            }
        } else {
            if (leftFits) {
                return CourseActionPlacement(IntOffset(leftX, centeredY), PlacementSide.LEFT, null)
            }
            if (rightFits) {
                return CourseActionPlacement(IntOffset(rightX, centeredY), PlacementSide.RIGHT, null)
            }
        }

        // 4. 侧边也放不下时回退至卡片可见区中心
        return CourseActionPlacement(
            offset = IntOffset(horizontalX, centeredY),
            side = PlacementSide.CENTER,
            arrowCenterX = null
        )
    }

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset = calculatePlacement(anchorBounds, windowSize, layoutDirection, popupContentSize).offset
}

private class ActionPlacementHolder {
    var placement: CourseActionPlacement? = null
    var toolbarRect: Rect? = null
}

@Composable
internal fun CourseSlotActionPopup(
    anchor: Rect,
    course: Course?,
    hasClipboard: Boolean,
    onDismiss: () -> Unit,
    onAdjust: (Course) -> Unit = {},
    onCopy: (Course) -> Unit = {},
    onDelete: (Course) -> Unit = {},
    onAdd: () -> Unit = {},
    onPaste: () -> Unit = {},
    waitingForDrag: Boolean = false
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val anchorGap = with(density) { 6.dp.roundToPx() }
    val edgeMargin = with(density) { 6.dp.roundToPx() }
    var parentBoundsInRoot by remember { mutableStateOf<IntRect?>(null) }
    var placementSide by remember(anchor) { mutableStateOf(PlacementSide.ABOVE) }
    val holdProgress by rememberHoldProgress(waitingForDrag, anchor)
    val delegate = remember(anchor, anchorGap, edgeMargin) {
        CourseActionPositionProvider(
            anchor = anchor,
            anchorGap = anchorGap,
            edgeMargin = edgeMargin
        )
    }

    // 零尺寸探针：捕获父容器在根坐标系中的边界，确保同窗浮层精确定位在目标课格旁
    Box(
        modifier = Modifier
            .size(0.dp)
            .onGloballyPositioned { coords ->
                val target = coords.parentLayoutCoordinates ?: coords
                if (target.isAttached) {
                    val rect = target.boundsInRoot()
                    val intRect = IntRect(
                        left = rect.left.roundToInt(),
                        top = rect.top.roundToInt(),
                        right = rect.right.roundToInt(),
                        bottom = rect.bottom.roundToInt(),
                    )
                    if (intRect != parentBoundsInRoot) {
                        parentBoundsInRoot = intRect
                    }
                }
            }
    )

    AppGlassOverlayPopup(
        onDismissRequest = onDismiss,
        // 按住期间保留原窗口的手势，松手后让菜单接收返回键和外部点击。
        dismissOnBackPress = !waitingForDrag,
        dismissOnClickOutside = !waitingForDrag,
        positionProvider = { hostSize, contentSize ->
            val anchorBounds = parentBoundsInRoot ?: IntRect(0, 0, hostSize.width, hostSize.height)
            val placement = delegate.calculatePlacement(
                anchorBounds = anchorBounds,
                windowSize = hostSize,
                layoutDirection = layoutDirection,
                popupContentSize = contentSize,
            )
            if (contentSize != IntSize.Zero && placementSide != placement.side) {
                placementSide = placement.side
            }
            val minX = if (hostSize.width >= contentSize.width + edgeMargin * 2) edgeMargin else 0
            val minY = if (hostSize.height >= contentSize.height + edgeMargin * 2) edgeMargin else 0
            val maxX = (hostSize.width - contentSize.width - minX).coerceAtLeast(minX)
            val maxY = (hostSize.height - contentSize.height - minY).coerceAtLeast(minY)
            IntOffset(
                x = placement.offset.x.coerceIn(minX, maxX),
                y = placement.offset.y.coerceIn(minY, maxY),
            )
        },
    ) {
        val side = placementSide
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (waitingForDrag && side != PlacementSide.BELOW) {
                AwaitingDragHintPill(progress = holdProgress, useOverlayBackdrop = true)
            }
            if (course != null) {
                CourseToolbar(
                    onAdjust = { onDismiss(); onAdjust(course) },
                    onCopy = { onDismiss(); onCopy(course) },
                    onDelete = { onDismiss(); onDelete(course) },
                    inPopup = true,
                )
            } else {
                ActionStrip(inPopup = true) {
                    CourseActionButton(Icons.Default.Add, "新增", it) { onDismiss(); onAdd() }
                    if (hasClipboard) CourseActionButton(Icons.Default.ContentPaste, "粘贴", it) { onDismiss(); onPaste() }
                }
            }
            if (waitingForDrag && side == PlacementSide.BELOW) {
                AwaitingDragHintPill(progress = holdProgress, useOverlayBackdrop = true)
            }
        }
    }
}

@Composable
internal fun CourseDragActions(
    state: CourseDragState,
    onAdjust: (Course) -> Unit,
    onCopy: (Course, Int) -> Unit,
    onDelete: (Course) -> Unit = {},
    onResize: suspend (CourseDragSource, CourseResizeResult) -> Unit = { _, _ -> },
    onError: (String) -> Unit = {},
    preview: @Composable (CourseDragSource, CourseResizeResult, Modifier) -> Unit = { _, _, _ -> },
    cornerRadiusDp: Float = 8f
) {
    val target = state.actions ?: return
    val parent = state.parent?.takeIf { it.isAttached } ?: return
    val course = target.source.course
    val result = state.resize?.result
    val grid = state.grids[target.source.week]
    val bounds = if (result == null) grid?.cardRectangle(course) ?: target.bounds else
        grid?.rectangle(course.dayOfWeek, result.startSection, result.sectionCount)?.withWidth(result.width) ?: target.bounds
    val density = LocalDensity.current
    val anchorGapPx = with(density) { 6.dp.roundToPx() }
    val edgeMarginPx = with(density) { 6.dp.roundToPx() }
    val hintGapPx = with(density) { 4.dp.roundToPx() }
    val caretWidthPx = with(density) { 10.dp.toPx() }
    val caretHeightPx = with(density) { 5.dp.toPx() }
    val stripCornerPx = with(density) { 12.dp.toPx() }
    val parentOrigin = parent.localToRoot(Offset.Zero)
    val anchor = bounds.translate(-parentOrigin)
    val viewportTop = grid?.coordinates?.takeIf { it.isAttached }?.let { coords ->
        val visibleTop = coords.boundsInRoot().top
        val rawTop = coords.localToRoot(Offset.Zero).y
        (maxOf(visibleTop, rawTop) - parentOrigin.y).roundToInt().coerceAtLeast(0)
    } ?: 0
    val conflict = result?.let { resized -> grid?.cards?.firstOrNull {
        it != course && it.dayOfWeek == course.dayOfWeek && it.startSection < resized.startSection + resized.sectionCount &&
            resized.startSection < it.startSection + it.sectionCount
    } }
    val awaitingDrag = state.phase == CoursePressPhase.AwaitingDrag
    val holdProgress by rememberHoldProgress(awaitingDrag, target.source)
    val placementHolder = remember { ActionPlacementHolder() }
    val isGlassEnabled = LocalGlassMaterial.current != GlassMaterial.NONE
    val stripColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val stripBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .7f)

    BackHandler(enabled = state.source == null && !state.savingResize) { state.actions = null }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().pointerInput(state) {
            detectTapGestures { if (!state.savingResize) state.actions = null }
        })
        if (awaitingDrag && result == null) {
            AwaitingDragCardHighlight(
                anchor = anchor,
                progress = holdProgress,
                cornerRadiusDp = cornerRadiusDp
            )
        }
        CourseResizeHandles(state, onResize, onError, preview, cornerRadiusDp)
        Layout(
            content = {
                if (result == null) {
                    Box(Modifier.layoutId("toolbar")) {
                        CourseToolbar(
                            onAdjust = { state.actions = null; onAdjust(course) },
                            onCopy = { state.actions = null; onCopy(course, target.source.week) },
                            onDelete = { state.actions = null; onDelete(course) }
                        )
                    }
                }
                if (result != null) {
                    Box(Modifier.layoutId("hint")) {
                        ResizeStatusPill(
                            text = if (conflict != null) "与「${conflict.courseName}」时间冲突" else result.label,
                            isConflict = conflict != null
                        )
                    }
                } else if (awaitingDrag) {
                    Box(Modifier.layoutId("hint")) {
                        AwaitingDragHintPill(progress = holdProgress)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    drawContent()
                    if (isGlassEnabled) return@drawWithContent
                    val placement = placementHolder.placement ?: return@drawWithContent
                    val rect = placementHolder.toolbarRect ?: return@drawWithContent
                    val arrowX = placement.arrowCenterX ?: return@drawWithContent
                    if (placement.side != PlacementSide.ABOVE && placement.side != PlacementSide.BELOW) {
                        return@drawWithContent
                    }
                    drawActionStripCaret(
                        toolbarRect = rect,
                        side = placement.side,
                        arrowCenterX = arrowX,
                        caretWidthPx = caretWidthPx,
                        caretHeightPx = caretHeightPx,
                        cornerRadiusPx = stripCornerPx,
                        fillColor = stripColor,
                        borderColor = stripBorderColor
                    )
                }
        ) { measurables, constraints ->
            val maxChildWidth = (constraints.maxWidth - edgeMarginPx * 2).coerceAtLeast(0)
            val childConstraints = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = maxChildWidth)
            val toolbarPlaceable = measurables.firstOrNull { it.layoutId == "toolbar" }?.measure(childConstraints)
            val hintPlaceable = measurables.firstOrNull { it.layoutId == "hint" }?.measure(childConstraints)
            val size = IntSize(constraints.maxWidth, constraints.maxHeight)
            val boundsRect = IntRect(0, 0, size.width, size.height)
            val provider = CourseActionPositionProvider(
                anchor = anchor,
                anchorGap = anchorGapPx,
                edgeMargin = edgeMarginPx,
                viewportTop = viewportTop
            )

            var toolbarPos: IntOffset? = null
            var hintPos: IntOffset? = null

            if (toolbarPlaceable != null) {
                val placement = provider.calculatePlacement(
                    anchorBounds = boundsRect,
                    windowSize = size,
                    layoutDirection = layoutDirection,
                    popupContentSize = IntSize(toolbarPlaceable.width, toolbarPlaceable.height)
                )
                toolbarPos = placement.offset
                placementHolder.placement = placement
                placementHolder.toolbarRect = Rect(
                    left = placement.offset.x.toFloat(),
                    top = placement.offset.y.toFloat(),
                    right = (placement.offset.x + toolbarPlaceable.width).toFloat(),
                    bottom = (placement.offset.y + toolbarPlaceable.height).toFloat()
                )
                if (hintPlaceable != null) {
                    val leftSafe = if (size.width >= hintPlaceable.width + edgeMarginPx * 2) edgeMarginPx else 0
                    val rightSafe = if (size.width >= hintPlaceable.width + edgeMarginPx * 2) size.width - edgeMarginPx else size.width
                    val topSafe = viewportTop.coerceAtLeast(0) + edgeMarginPx
                    val bottomSafe = (size.height - edgeMarginPx).coerceAtLeast(topSafe)
                    val maxHintX = maxOf(leftSafe, rightSafe - hintPlaceable.width)
                    val maxHintY = maxOf(topSafe, bottomSafe - hintPlaceable.height)
                    val toolbarCenterX = placement.offset.x + toolbarPlaceable.width / 2f
                    val hintX = (toolbarCenterX - hintPlaceable.width / 2f).roundToInt().coerceIn(leftSafe, maxHintX)
                    val hintY = when (placement.side) {
                        PlacementSide.ABOVE -> {
                            val aboveToolbar = placement.offset.y - hintGapPx - hintPlaceable.height
                            if (aboveToolbar >= topSafe) {
                                aboveToolbar
                            } else {
                                val belowAnchor = anchor.bottom.roundToInt() + anchorGapPx
                                if (belowAnchor + hintPlaceable.height <= bottomSafe) belowAnchor else topSafe
                            }
                        }
                        PlacementSide.BELOW -> {
                            val belowToolbar = placement.offset.y + toolbarPlaceable.height + hintGapPx
                            if (belowToolbar + hintPlaceable.height <= bottomSafe) {
                                belowToolbar
                            } else {
                                val aboveAnchor = anchor.top.roundToInt() - anchorGapPx - hintPlaceable.height
                                if (aboveAnchor >= topSafe) aboveAnchor else maxHintY
                            }
                        }
                        PlacementSide.LEFT, PlacementSide.RIGHT, PlacementSide.CENTER -> {
                            val aboveToolbar = placement.offset.y - hintGapPx - hintPlaceable.height
                            val belowToolbar = placement.offset.y + toolbarPlaceable.height + hintGapPx
                            when {
                                aboveToolbar >= topSafe -> aboveToolbar
                                belowToolbar + hintPlaceable.height <= bottomSafe -> belowToolbar
                                else -> aboveToolbar.coerceIn(topSafe, maxHintY)
                            }
                        }
                    }
                    hintPos = IntOffset(hintX, hintY)
                }
            } else if (hintPlaceable != null) {
                placementHolder.placement = null
                placementHolder.toolbarRect = null
                val hintPlacement = provider.calculatePlacement(
                    anchorBounds = boundsRect,
                    windowSize = size,
                    layoutDirection = layoutDirection,
                    popupContentSize = IntSize(hintPlaceable.width, hintPlaceable.height)
                )
                hintPos = hintPlacement.offset
            } else {
                placementHolder.placement = null
                placementHolder.toolbarRect = null
            }

            layout(size.width, size.height) {
                if (toolbarPlaceable != null && toolbarPos != null) {
                    toolbarPlaceable.place(toolbarPos.x, toolbarPos.y)
                }
                if (hintPlaceable != null && hintPos != null) {
                    hintPlaceable.place(hintPos.x, hintPos.y)
                }
            }
        }
    }
}

private fun DrawScope.drawActionStripCaret(
    toolbarRect: Rect,
    side: PlacementSide,
    arrowCenterX: Float,
    caretWidthPx: Float,
    caretHeightPx: Float,
    cornerRadiusPx: Float,
    fillColor: Color,
    borderColor: Color
) {
    val halfW = caretWidthPx / 2f
    val inset = cornerRadiusPx + halfW
    val cx = if (toolbarRect.width > inset * 2f) {
        (toolbarRect.left + arrowCenterX).coerceIn(toolbarRect.left + inset, toolbarRect.right - inset)
    } else {
        toolbarRect.center.x
    }
    val overlap = 1.dp.toPx()
    val strokeWidth = Dp.Hairline.toPx().coerceAtLeast(1f)
    val fillPath = Path()
    val strokePath = Path()
    when (side) {
        PlacementSide.ABOVE -> {
            // 工具栏在卡片上方，小三角向下指向卡片
            val edgeY = toolbarRect.bottom
            val tipY = edgeY + caretHeightPx
            fillPath.moveTo(cx - halfW, edgeY - overlap)
            fillPath.lineTo(cx + halfW, edgeY - overlap)
            fillPath.lineTo(cx + halfW, edgeY)
            fillPath.lineTo(cx, tipY)
            fillPath.lineTo(cx - halfW, edgeY)
            fillPath.close()

            strokePath.moveTo(cx - halfW, edgeY)
            strokePath.lineTo(cx, tipY)
            strokePath.lineTo(cx + halfW, edgeY)
        }
        PlacementSide.BELOW -> {
            // 工具栏在卡片下方，小三角向上指向卡片
            val edgeY = toolbarRect.top
            val tipY = edgeY - caretHeightPx
            fillPath.moveTo(cx - halfW, edgeY + overlap)
            fillPath.lineTo(cx + halfW, edgeY + overlap)
            fillPath.lineTo(cx + halfW, edgeY)
            fillPath.lineTo(cx, tipY)
            fillPath.lineTo(cx - halfW, edgeY)
            fillPath.close()

            strokePath.moveTo(cx - halfW, edgeY)
            strokePath.lineTo(cx, tipY)
            strokePath.lineTo(cx + halfW, edgeY)
        }
        else -> return
    }
    drawPath(path = fillPath, color = fillColor)
    drawPath(path = strokePath, color = borderColor, style = Stroke(width = strokeWidth))
}

@Composable
private fun rememberHoldProgress(active: Boolean, key: Any?): State<Float> {
    val progress = remember(key) { mutableFloatStateOf(0f) }
    DisposableEffect(active, key) {
        if (!active) {
            progress.floatValue = 0f
            return@DisposableEffect onDispose {}
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            progress.floatValue = 0.5f
            return@DisposableEffect onDispose {}
        }
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = COURSE_DRAG_HOLD_MILLIS
            interpolator = LinearInterpolator()
            addUpdateListener { progress.floatValue = it.animatedValue as Float }
            start()
        }
        onDispose {
            animator.cancel()
            progress.floatValue = 0f
        }
    }
    return progress
}

@Composable
private fun AwaitingDragHintPill(
    progress: Float,
    modifier: Modifier = Modifier,
    useOverlayBackdrop: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val isGlassEnabled = LocalGlassMaterial.current != GlassMaterial.NONE
    val shape = if (isGlassEnabled) Capsule() else RoundedCornerShape(14.dp)
    val contentColor = if (isGlassEnabled) colors.onSurface else colors.onPrimaryContainer
    val iconTint = if (isGlassEnabled) colors.primary else colors.onPrimaryContainer
    Surface(
        modifier = modifier.then(
            if (isGlassEnabled) {
                Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.FLOATING_PILL,
                    shape = shape,
                    useDynamicContent = false,
                    symmetricLens = true,
                    useOverlayBackdrop = useOverlayBackdrop,
                )
            } else {
                Modifier
            }
        ),
        shape = shape,
        color = if (isGlassEnabled) Color.Transparent else colors.primaryContainer,
        contentColor = contentColor,
        shadowElevation = if (isGlassEnabled) 0.dp else 4.dp,
        border = if (isGlassEnabled) null else BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f))
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .drawBehind {
                    val clamped = progress.coerceIn(0f, 1f)
                    if (clamped > 0f) {
                        drawRect(
                            color = colors.primary.copy(alpha = 0.24f),
                            size = Size(size.width * clamped, size.height)
                        )
                        val barHeight = 2.5.dp.toPx()
                        drawRect(
                            color = colors.primary,
                            topLeft = Offset(0f, size.height - barHeight),
                            size = Size(size.width * clamped, barHeight)
                        )
                    }
                }
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.OpenWith,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = iconTint
                )
                Text(
                    text = "继续按住以拖动",
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ResizeStatusPill(
    text: String,
    isConflict: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isGlassEnabled = LocalGlassMaterial.current != GlassMaterial.NONE
    val shape = if (isGlassEnabled) Capsule() else RoundedCornerShape(10.dp)
    val pillColor = if (isGlassEnabled) {
        if (isConflict) colors.errorContainer.copy(alpha = 0.58f) else Color.Transparent
    } else {
        if (isConflict) colors.errorContainer else colors.inverseSurface
    }
    val pillContentColor = if (isGlassEnabled) {
        if (isConflict) colors.onErrorContainer else colors.onSurface
    } else {
        if (isConflict) colors.onErrorContainer else colors.inverseOnSurface
    }
    Surface(
        modifier = modifier.then(
            if (isGlassEnabled) {
                Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.FLOATING_PILL,
                    shape = shape,
                    useDynamicContent = false,
                    symmetricLens = true,
                    useOverlayBackdrop = false,
                )
            } else {
                Modifier
            }
        ),
        shape = shape,
        color = pillColor,
        contentColor = pillContentColor,
        shadowElevation = if (isGlassEnabled) 0.dp else 4.dp,
        border = if (isConflict) BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)) else null
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = pillContentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun CourseToolbar(
    onAdjust: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    inPopup: Boolean = false,
) {
    val iconsOnly = LocalDensity.current.fontScale >= 1.5f
    ActionStrip(inPopup = inPopup) { compact ->
        CourseActionButton(Icons.Default.EditCalendar, "调课", compact, iconsOnly = iconsOnly, onClick = onAdjust)
        CourseActionButton(Icons.Default.ContentCopy, "复制", compact, iconsOnly = iconsOnly, onClick = onCopy)
        VerticalDivider(Modifier.height(14.dp), thickness = Dp.Hairline, color = MaterialTheme.colorScheme.outlineVariant)
        CourseActionButton(
            Icons.Default.DeleteOutline, "删除", compact, iconsOnly = iconsOnly,
            destructive = true, onClick = onDelete
        )
    }
}

@Composable
private fun ActionStrip(
    inPopup: Boolean = false,
    content: @Composable (compact: Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val glassMaterial = LocalGlassMaterial.current
    val isGlassEnabled = glassMaterial != GlassMaterial.NONE
    val backdropHost = LocalGlassBackdropHost.current
    Surface(
        modifier = Modifier
            .testTag("course-action-strip")
            .then(
                if (isGlassEnabled) {
                    Modifier.glassChromeSurface(
                        role = GlassSurfaceRole.FLOATING_PILL,
                        shape = ActionStripShape,
                        host = backdropHost,
                        useDynamicContent = false,
                        symmetricLens = true,
                        useOverlayBackdrop = inPopup,
                    )
                } else {
                    Modifier
                }
            ),
        shape = ActionStripShape,
        color = if (isGlassEnabled) Color.Transparent else colors.surfaceContainerHigh,
        shadowElevation = if (isGlassEnabled) 0.dp else 4.dp,
        border = if (isGlassEnabled) null else BorderStroke(Dp.Hairline, colors.outlineVariant.copy(alpha = .7f))
    ) {
        BoxWithConstraints {
            val compact = maxWidth < 176.dp || LocalDensity.current.fontScale > 1.35f
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 3.dp)) {
                content(compact)
            }
        }
    }
}

@Composable
private fun CourseActionButton(
    icon: ImageVector,
    label: String,
    compact: Boolean,
    iconsOnly: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val color = if (destructive) colors.error else colors.onSurface
    val minHeight = if (LocalDensity.current.fontScale >= 1.3f) 42.dp else 36.dp
    Row(
        modifier = Modifier
            .sizeIn(minWidth = if (iconsOnly) 40.dp else 44.dp, minHeight = minHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (iconsOnly) 6.dp else if (compact) 6.dp else 8.dp)
            .then(if (iconsOnly) Modifier.semantics { contentDescription = label } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!compact || iconsOnly) Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = color)
        if (!iconsOnly) Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}
