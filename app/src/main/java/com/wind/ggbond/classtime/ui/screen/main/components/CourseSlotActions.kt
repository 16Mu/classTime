package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.foundation.layout.Arrangement
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.wind.ggbond.classtime.data.local.entity.Course
import kotlin.math.roundToInt

/** 以格子在父容器中的位置定位，优先放在上方；边缘处向内避让。 */
internal class CourseActionPositionProvider(
    private val anchor: Rect,
    private val gap: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val left = maxOf(gap, anchorBounds.left)
        val right = minOf(windowSize.width - gap, anchorBounds.right)
        val top = maxOf(gap, anchorBounds.top)
        val bottom = minOf(windowSize.height - gap, anchorBounds.bottom)
        val x = (anchorBounds.left + anchor.center.x - popupContentSize.width / 2f).roundToInt()
        val above = (anchorBounds.top + anchor.top).roundToInt() - gap - popupContentSize.height
        val below = (anchorBounds.top + anchor.bottom).roundToInt() + gap
        val y = when {
            above >= top && above + popupContentSize.height <= bottom -> above
            below >= top && below + popupContentSize.height <= bottom -> below
            // 长卡片两侧都放不下时居中，避免菜单压住四角控制点。
            else -> (anchorBounds.top + anchor.center.y - popupContentSize.height / 2f).roundToInt()
        }
        return IntOffset(
            x.coerceIn(left, maxOf(left, right - popupContentSize.width)),
            y.coerceIn(top, maxOf(top, bottom - popupContentSize.height))
        )
    }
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
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(anchor, gap) { CourseActionPositionProvider(anchor, gap) },
        onDismissRequest = onDismiss,
        // 按住期间保留原窗口的手势，松手后让菜单接收返回键和外部点击。
        properties = PopupProperties(focusable = !waitingForDrag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (waitingForDrag) {
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.inverseSurface) {
                    Text("继续按住以拖动", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            if (course != null) {
                CourseToolbar(
                    onAdjust = { onDismiss(); onAdjust(course) },
                    onCopy = { onDismiss(); onCopy(course) },
                    onDelete = { onDismiss(); onDelete(course) }
                )
            } else {
                ActionStrip {
                    CourseActionButton(Icons.Default.Add, "新增", it) { onDismiss(); onAdd() }
                    if (hasClipboard) CourseActionButton(Icons.Default.ContentPaste, "粘贴", it) { onDismiss(); onPaste() }
                }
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
    // 控件锚定在课程边缘；为边界手柄完整的 48 dp 命中区留出 4 dp 净空。
    val gap = with(LocalDensity.current) { 28.dp.roundToPx() }
    val anchor = bounds.translate(-parent.localToRoot(Offset.Zero))
    val conflict = result?.let { resized -> grid?.cards?.firstOrNull {
        it != course && it.dayOfWeek == course.dayOfWeek && it.startSection < resized.startSection + resized.sectionCount &&
            resized.startSection < it.startSection + it.sectionCount
    } }
    BackHandler(enabled = state.source == null && !state.savingResize) { state.actions = null }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().pointerInput(state) {
            detectTapGestures { if (!state.savingResize) state.actions = null }
        })
        CourseResizeHandles(state, onResize, onError, preview, cornerRadiusDp)
        Layout(content = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.phase == CoursePressPhase.AwaitingDrag || result != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.inverseSurface) {
                        Text(if (conflict != null) "与「${conflict.courseName}」时间冲突" else result?.label ?: "继续按住以拖动", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                if (result == null) CourseToolbar(
                    onAdjust = { state.actions = null; onAdjust(course) },
                    onCopy = { state.actions = null; onCopy(course, target.source.week) },
                    onDelete = { state.actions = null; onDelete(course) }
                )
            }
        }, modifier = Modifier.fillMaxSize()) { children, constraints ->
        val placeable = children.single().measure(constraints.copy(minWidth = 0, minHeight = 0,
                maxWidth = (constraints.maxWidth - gap * 2).coerceAtLeast(0)))
            val size = IntSize(constraints.maxWidth, constraints.maxHeight)
            val position = CourseActionPositionProvider(anchor, gap).calculatePosition(
                IntRect(0, 0, size.width, size.height), size, layoutDirection, IntSize(placeable.width, placeable.height))
            layout(size.width, size.height) { placeable.place(position.x, position.y) }
        }
    }
}

@Composable
private fun CourseToolbar(onAdjust: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit) {
    ActionStrip { compact ->
        CourseActionButton(Icons.Default.EditCalendar, "调课", compact, iconsOnly = LocalDensity.current.fontScale >= 1.5f, onClick = onAdjust)
        CourseActionButton(Icons.Default.ContentCopy, "复制", compact, iconsOnly = LocalDensity.current.fontScale >= 1.5f, onClick = onCopy)
        VerticalDivider(Modifier.height(18.dp), thickness = Dp.Hairline, color = MaterialTheme.colorScheme.outlineVariant)
        CourseActionButton(Icons.Default.DeleteOutline, "删除", compact, iconsOnly = LocalDensity.current.fontScale >= 1.5f,
            destructive = true, onClick = onDelete)
    }
}

@Composable
private fun ActionStrip(content: @Composable (compact: Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.testTag("course-action-strip"),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
        shadowElevation = 3.dp,
        border = BorderStroke(Dp.Hairline, colors.outlineVariant.copy(alpha = .7f))
    ) {
        BoxWithConstraints {
            val compact = maxWidth < 232.dp || LocalDensity.current.fontScale > 1.25f
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                content(compact)
            }
        }
    }
}

@Composable
private fun CourseActionButton(icon: ImageVector, label: String, compact: Boolean, iconsOnly: Boolean = false,
    destructive: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val color = if (destructive) colors.error else colors.onSurface
    Row(
        modifier = Modifier.sizeIn(minWidth = if (iconsOnly) 48.dp else 56.dp, minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (iconsOnly) 6.dp else if (compact) 8.dp else 12.dp)
            .then(if (iconsOnly) Modifier.semantics { contentDescription = label } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!compact || iconsOnly) Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp), tint = color)
        if (!iconsOnly) Text(label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
    }
}
