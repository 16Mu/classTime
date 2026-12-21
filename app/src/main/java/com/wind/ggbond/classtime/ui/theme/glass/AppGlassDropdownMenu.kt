package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 应用内同 Window 真玻璃下拉菜单（直接替代 `DropdownMenu` 与 `ExposedDropdownMenu`）：
 * - 在调用位置通过零尺寸探针自动捕获父锚点容器（`Box` / `ExposedDropdownMenuBox`）的根坐标矩形，
 *   展开时渲染在 `[Z=3] GlassOverlayHost` 内，自动判断向下/向上翻转与屏幕左右安全边距；
 * - 完整享受 `useOverlayBackdrop = true` 真毛玻璃柔焦、磨砂颗粒与液态 AGSL 折射，
 *   彻底根治此前 `crossWindowBlurSupported = false` 假透明菜单问题。
 */
@Composable
fun AppGlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    matchAnchorWidth: Boolean = false,
    shape: Shape = RoundedCornerShape(16.dp),
    maxHeight: Dp = 360.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val controller = LocalGlassOverlayController.current
    if (controller == null) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            offset = offset,
            shape = shape,
            containerColor = unifiedFlatDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = modifier,
            content = content,
        )
        return
    }

    var anchorBoundsInRoot by remember { mutableStateOf<Rect?>(null) }

    // 零尺寸锚点探针：自动定位父级 Box / ExposedDropdownMenuBox 的根矩形
    Box(
        modifier = Modifier
            .size(0.dp)
            .onGloballyPositioned { coords ->
                val target = coords.parentLayoutCoordinates ?: coords
                if (target.isAttached) {
                    val rect = target.boundsInRoot()
                    if (rect != anchorBoundsInRoot) {
                        anchorBoundsInRoot = rect
                    }
                }
            },
    )

    if (!expanded) return

    val applyGlass = shouldApplyOverlayGlass()
    val density = LocalDensity.current
    val flatColor = unifiedFlatDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh)
    val flatBorder = unifiedFlatDialogBorder()
    val marginPx = with(density) { 8.dp.roundToPx() }
    val offsetXPx = with(density) { offset.x.roundToPx() }
    val offsetYPx = with(density) { offset.y.roundToPx() }

    GlassOverlayEntryHost(
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        scrimColor = Color.Transparent,
        onDismissRequest = onDismissRequest,
    ) { hostMetrics ->
        var menuSize by remember { mutableStateOf(IntSize.Zero) }
        val enteredState = remember { MutableTransitionState(false).apply { targetState = true } }

        val relativeAnchor = anchorBoundsInRoot?.translate(
            -hostMetrics.originInRoot.x,
            -hostMetrics.originInRoot.y,
        )
        val hostW = hostMetrics.size.width.coerceAtLeast(1)
        val hostH = hostMetrics.size.height.coerceAtLeast(1)

        val (posX, posY, openUpwards) = if (relativeAnchor != null) {
            val preferredRightAlignedX = relativeAnchor.right.roundToInt() - menuSize.width + offsetXPx
            val preferredLeftAlignedX = relativeAnchor.left.roundToInt() + offsetXPx
            val rawX = if (preferredLeftAlignedX + menuSize.width <= hostW - marginPx) {
                preferredLeftAlignedX
            } else {
                preferredRightAlignedX
            }
            val clampedX = rawX.coerceIn(marginPx, (hostW - menuSize.width - marginPx).coerceAtLeast(marginPx))

            val spaceBelow = hostH - relativeAnchor.bottom.roundToInt() - marginPx
            val spaceAbove = relativeAnchor.top.roundToInt() - marginPx
            val flipUp = menuSize.height > 0 && spaceBelow < menuSize.height && spaceAbove > spaceBelow
            val rawY = if (flipUp) {
                relativeAnchor.top.roundToInt() - menuSize.height - offsetYPx
            } else {
                relativeAnchor.bottom.roundToInt() + offsetYPx
            }
            val clampedY = rawY.coerceIn(marginPx, (hostH - menuSize.height - marginPx).coerceAtLeast(marginPx))
            Triple(clampedX, clampedY, flipUp)
        } else {
            Triple(marginPx, marginPx, false)
        }

        val widthModifier = if (matchAnchorWidth && relativeAnchor != null && relativeAnchor.width > 0f) {
            Modifier.width(with(density) { relativeAnchor.width.toDp() }.coerceAtLeast(160.dp))
        } else {
            Modifier.widthIn(min = 160.dp, max = 300.dp)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visibleState = enteredState,
                enter = fadeIn(tween(120)) + scaleIn(
                    initialScale = 0.92f,
                    transformOrigin = TransformOrigin(0.5f, if (openUpwards) 1f else 0f),
                    animationSpec = tween(140),
                ),
                exit = fadeOut(tween(90)) + scaleOut(
                    targetScale = 0.95f,
                    transformOrigin = TransformOrigin(0.5f, if (openUpwards) 1f else 0f),
                    animationSpec = tween(90),
                ),
                modifier = Modifier
                    .offset { IntOffset(posX, posY) }
                    .onSizeChanged { if (it != menuSize) menuSize = it },
            ) {
                val clickInterceptor = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                val panelModifier = widthModifier
                    .heightIn(max = maxHeight)
                    .then(modifier)
                    .then(clickInterceptor)

                val innerColumn: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp),
                        content = content,
                    )
                }

                if (applyGlass) {
                    Box(
                        modifier = panelModifier.glassChromeSurface(
                            role = GlassSurfaceRole.DIALOG_PANEL,
                            shape = shape,
                            useOverlayBackdrop = true,
                            symmetricLens = true,
                            drawRim = true,
                        ),
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                        ) {
                            innerColumn()
                        }
                    }
                } else {
                    Surface(
                        modifier = panelModifier,
                        shape = shape,
                        color = flatColor,
                        border = flatBorder,
                        tonalElevation = 0.dp,
                        shadowElevation = 6.dp,
                    ) {
                        innerColumn()
                    }
                }
            }
        }
    }
}

/**
 * 应用内同 Window 真玻璃自由定位浮层（替代 `Popup`），供 `CourseSlotActionPopup` 等交互操作条使用，
 * 使其可以直接采样 `useOverlayBackdrop = true` 呈现真实玻璃折射与模糊，而不再强制传 `host = null` 降级。
 */
@Composable
fun AppGlassOverlayPopup(
    onDismissRequest: () -> Unit,
    positionProvider: (hostSize: IntSize, contentSize: IntSize) -> IntOffset,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable () -> Unit,
) {
    val controller = LocalGlassOverlayController.current
    if (controller == null) {
        androidx.compose.ui.window.Popup(
            onDismissRequest = onDismissRequest,
            properties = androidx.compose.ui.window.PopupProperties(
                focusable = true,
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = dismissOnClickOutside,
            ),
        ) {
            content()
        }
        return
    }

    GlassOverlayEntryHost(
        dismissOnBackPress = dismissOnBackPress,
        dismissOnClickOutside = dismissOnClickOutside,
        scrimColor = Color.Transparent,
        onDismissRequest = onDismissRequest,
    ) { hostMetrics ->
        var popupSize by remember { mutableStateOf(IntSize.Zero) }
        val offset = positionProvider(hostMetrics.size, popupSize)
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .offset { offset }
                    .onSizeChanged { if (it != popupSize) popupSize = it }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                content()
            }
        }
    }
}
