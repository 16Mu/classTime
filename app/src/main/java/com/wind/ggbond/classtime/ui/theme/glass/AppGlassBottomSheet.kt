package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 应用内同 Window 真玻璃底部抽屉面板（替代 Material3 `ModalBottomSheet`）：
 * - 彻底消除原生 `ModalBottomSheet`（全屏 Window）调用 `setBackgroundBlurRadius` 导致整屏 scrim 误模糊的缺陷；
 * - 玻璃模式下采用四边对称圆角悬浮抽屉（`RoundedCornerShape(28.dp)` + 8dp 呼吸边距），完整解锁液态玻璃
 *   AGSL 光学折射与 45° 镜面高光，并实现像素级精确圆角裁剪；
 * - 当指定 [initialHeightFraction]（如 `0.50f`）时启用两段式高度阻尼展开：初始半展开至
 *   `initialHeightFraction`，向上拖动把手或正文平滑展开至最高 `maxHeightFraction`（如 `0.80f`），
 *   向下拖动先回到半展开态，再次下滑关闭；
 * - 自动适配 `imePadding()` 与 `navigationBarsPadding()`，并挂载 `Modifier.semantics { dialog() }`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppGlassBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    initialHeightFraction: Float? = null,
    maxHeightFraction: Float = 0.90f,
    expandToMax: Boolean = false,
    showDragHandle: Boolean = true,
    dragHandle: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val controller = LocalGlassOverlayController.current
    val applyGlass = shouldApplyOverlayGlass()
    val isDark = LocalAppDarkTheme.current
    val normalizedMaxFraction = maxHeightFraction.coerceIn(0.30f, 0.95f)
    val normalizedInitialFraction = initialHeightFraction?.coerceIn(0.25f, normalizedMaxFraction)

    if (controller == null) {
        val configuration = LocalConfiguration.current
        val maxSheetHeight = (configuration.screenHeightDp * normalizedMaxFraction).dp
        val sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = normalizedInitialFraction == null || expandToMax,
        )
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            containerColor = unifiedFlatDialogColor(containerColor),
            dragHandle = if (showDragHandle) dragHandle else null,
            modifier = modifier,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight),
                content = content,
            )
        }
        return
    }

    val scrim = overlayScrimColor(isDark)
    val flatColor = unifiedFlatDialogColor(containerColor)
    val flatBorder = unifiedFlatDialogBorder()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 96.dp.toPx() }
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val sheetShape: Shape = if (applyGlass) {
        RoundedCornerShape(28.dp)
    } else {
        RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    }

    GlassOverlayEntryHost(
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        scrimColor = scrim,
        onDismissRequest = onDismissRequest,
    ) {
        val enteredState = remember { MutableTransitionState(false).apply { targetState = true } }
        val dragOffsetY = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            // 总视觉高度计入玻璃模式下的底部导航栏 insets 与 8dp 呼吸边距，确保整块抽屉严格符合 50% / 80% 屏占比。
            val outerVerticalAllowanceDp = if (applyGlass) navBarBottomDp + 16.dp else 0.dp
            val maxPanelHeightDp = (maxHeight * normalizedMaxFraction - outerVerticalAllowanceDp).coerceAtLeast(160.dp)
            val initialPanelHeightDp = normalizedInitialFraction?.let { fraction ->
                (maxHeight * fraction - outerVerticalAllowanceDp).coerceIn(140.dp, maxPanelHeightDp)
            }
            val maxPanelHeightPx = with(density) { maxPanelHeightDp.toPx() }
            val halfPanelHeightPx = with(density) { (initialPanelHeightDp ?: maxPanelHeightDp).toPx() }
            val twoStageEnabled = normalizedInitialFraction != null && maxPanelHeightPx > halfPanelHeightPx + 4f

            val startHeightPx = if (twoStageEnabled && !expandToMax) halfPanelHeightPx else maxPanelHeightPx
            val sheetHeightPx = remember { Animatable(startHeightPx) }

            LaunchedEffect(halfPanelHeightPx, maxPanelHeightPx, twoStageEnabled) {
                if (twoStageEnabled) {
                    val clamped = sheetHeightPx.value.coerceIn(halfPanelHeightPx, maxPanelHeightPx)
                    if (clamped != sheetHeightPx.value) {
                        sheetHeightPx.snapTo(clamped)
                    }
                } else if (sheetHeightPx.value != maxPanelHeightPx) {
                    sheetHeightPx.snapTo(maxPanelHeightPx)
                }
            }

            LaunchedEffect(expandToMax, twoStageEnabled, maxPanelHeightPx) {
                if (twoStageEnabled && expandToMax && sheetHeightPx.value < maxPanelHeightPx - 1f) {
                    sheetHeightPx.animateTo(
                        targetValue = maxPanelHeightPx,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
            }

            fun applyVerticalDragDelta(deltaY: Float): Float {
                if (deltaY == 0f) return 0f
                if (!twoStageEnabled) {
                    if (deltaY > 0f || dragOffsetY.value > 0f) {
                        val next = (dragOffsetY.value + deltaY).coerceAtLeast(0f)
                        val consumed = next - dragOffsetY.value
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(next) }
                        return consumed
                    }
                    return 0f
                }

                var remaining = deltaY
                var totalConsumed = 0f

                if (remaining < 0f) {
                    // 向上拖：先消掉下拉关闭位移，再把抽屉从 50% 展开到 80%
                    if (dragOffsetY.value > 0f) {
                        val nextOffset = (dragOffsetY.value + remaining).coerceAtLeast(0f)
                        val consumed = nextOffset - dragOffsetY.value
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(nextOffset) }
                        remaining -= consumed
                        totalConsumed += consumed
                    }
                    if (remaining < 0f && sheetHeightPx.value < maxPanelHeightPx) {
                        val currentHeight = sheetHeightPx.value
                        val nextHeight = (currentHeight - remaining).coerceAtMost(maxPanelHeightPx)
                        val heightDelta = nextHeight - currentHeight
                        if (heightDelta > 0f) {
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { sheetHeightPx.snapTo(nextHeight) }
                            totalConsumed -= heightDelta
                        }
                    }
                } else {
                    // 向下拖：先从 80% 收缩回 50%，到 50% 后继续下滑进入关闭位移
                    if (sheetHeightPx.value > halfPanelHeightPx) {
                        val currentHeight = sheetHeightPx.value
                        val nextHeight = (currentHeight - remaining).coerceAtLeast(halfPanelHeightPx)
                        val heightDelta = currentHeight - nextHeight
                        if (heightDelta > 0f) {
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { sheetHeightPx.snapTo(nextHeight) }
                            remaining -= heightDelta
                            totalConsumed += heightDelta
                        }
                    }
                    if (remaining > 0f) {
                        val nextOffset = (dragOffsetY.value + remaining).coerceAtLeast(0f)
                        val consumed = nextOffset - dragOffsetY.value
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(nextOffset) }
                        totalConsumed += consumed
                    }
                }
                return totalConsumed
            }

            fun settleAfterDrag(velocityY: Float, startedExpanded: Boolean) {
                if (!twoStageEnabled) {
                    if (dragOffsetY.value > dismissThresholdPx || velocityY > 900f) {
                        currentOnDismissRequest()
                    } else {
                        scope.launch {
                            dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            )
                        }
                    }
                    return
                }

                val currentOffset = dragOffsetY.value
                val currentHeight = sheetHeightPx.value
                if (currentOffset > 0f) {
                    val shouldDismiss = if (startedExpanded) {
                        currentOffset > dismissThresholdPx * 1.6f
                    } else {
                        currentOffset > dismissThresholdPx || velocityY > 900f
                    }
                    if (shouldDismiss) {
                        currentOnDismissRequest()
                    } else {
                        scope.launch {
                            dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            )
                        }
                        if (currentHeight != halfPanelHeightPx) {
                            scope.launch {
                                sheetHeightPx.animateTo(
                                    targetValue = halfPanelHeightPx,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            }
                        }
                    }
                    return
                }

                val midpoint = (halfPanelHeightPx + maxPanelHeightPx) * 0.5f
                val targetHeight = when {
                    velocityY < -450f -> maxPanelHeightPx
                    velocityY > 450f -> halfPanelHeightPx
                    currentHeight >= midpoint -> maxPanelHeightPx
                    else -> halfPanelHeightPx
                }
                scope.launch {
                    sheetHeightPx.animateTo(
                        targetValue = targetHeight,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
            }

            // 嵌套滚动桥接：正文上滑时先将抽屉从 50% 展开至 80%，正文到顶下滑时先收缩回 50% 再关闭
            var nestedGestureActive by remember { mutableStateOf(false) }
            var nestedStartedExpanded by remember { mutableStateOf(false) }
            val sheetNestedScroll = remember(twoStageEnabled, halfPanelHeightPx, maxPanelHeightPx, dismissThresholdPx) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput) return Offset.Zero
                        val dy = available.y
                        val shouldInterceptUp = dy < 0f && (dragOffsetY.value > 0f || (twoStageEnabled && sheetHeightPx.value < maxPanelHeightPx))
                        val shouldInterceptDown = dy > 0f && dragOffsetY.value > 0f
                        if (!shouldInterceptUp && !shouldInterceptDown) return Offset.Zero
                        if (!nestedGestureActive) {
                            nestedGestureActive = true
                            nestedStartedExpanded = twoStageEnabled && sheetHeightPx.value > halfPanelHeightPx + 4f
                        }
                        val consumedY = applyVerticalDragDelta(dy)
                        return Offset(0f, consumedY)
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (source != NestedScrollSource.UserInput) return Offset.Zero
                        val dy = available.y
                        if (dy <= 0f) return Offset.Zero
                        if (!nestedGestureActive) {
                            nestedGestureActive = true
                            nestedStartedExpanded = twoStageEnabled && sheetHeightPx.value > halfPanelHeightPx + 4f
                        }
                        val consumedY = applyVerticalDragDelta(dy)
                        return Offset(0f, consumedY)
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (nestedGestureActive && (dragOffsetY.value > 0f || (twoStageEnabled && sheetHeightPx.value < maxPanelHeightPx - 1f))) {
                            val started = nestedStartedExpanded
                            nestedGestureActive = false
                            settleAfterDrag(velocityY = available.y, startedExpanded = started)
                            return available
                        }
                        return Velocity.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        if (nestedGestureActive) {
                            val started = nestedStartedExpanded
                            nestedGestureActive = false
                            settleAfterDrag(velocityY = available.y, startedExpanded = started)
                        }
                        return Velocity.Zero
                    }
                }
            }

            AnimatedVisibility(
                visibleState = enteredState,
                enter = slideInVertically(
                    initialOffsetY = { it / 2 },
                    animationSpec = tween(durationMillis = 200),
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(durationMillis = 140),
                ),
            ) {
                val outerPadding = if (applyGlass) {
                    Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                } else {
                    Modifier
                }
                val clickInterceptor = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                val currentMaxHeightDp = with(density) {
                    if (twoStageEnabled) sheetHeightPx.value.toDp() else maxPanelHeightDp
                }
                val panelModifier = Modifier
                    .fillMaxWidth()
                    .then(outerPadding)
                    .heightIn(max = currentMaxHeightDp)
                    .offset { IntOffset(0, dragOffsetY.value.roundToInt().coerceAtLeast(0)) }
                    .nestedScroll(sheetNestedScroll)
                    .then(modifier)
                    .semantics { dialog() }
                    .then(clickInterceptor)

                val dragHandleModifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(twoStageEnabled, halfPanelHeightPx, maxPanelHeightPx, dismissThresholdPx) {
                        val velocityTracker = VelocityTracker()
                        var startedExpanded = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                                startedExpanded = twoStageEnabled && sheetHeightPx.value > halfPanelHeightPx + 4f
                            },
                            onDragEnd = {
                                val velocityY = velocityTracker.calculateVelocity().y
                                settleAfterDrag(velocityY = velocityY, startedExpanded = startedExpanded)
                            },
                            onDragCancel = {
                                settleAfterDrag(velocityY = 0f, startedExpanded = startedExpanded)
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                applyVerticalDragDelta(dragAmount)
                            },
                        )
                    }

                val sheetInnerContent: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(dragHandleModifier)
                            .then(if (applyGlass) Modifier else Modifier.navigationBarsPadding()),
                    ) {
                        if (showDragHandle) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (dragHandle != null) {
                                    dragHandle()
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .width(36.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isDark) {
                                                    Color.White.copy(alpha = 0.28f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
                                                }
                                            ),
                                    )
                                }
                            }
                        }
                        content()
                    }
                }

                if (applyGlass) {
                    Box(
                        modifier = panelModifier.glassChromeSurface(
                            role = GlassSurfaceRole.DIALOG_PANEL,
                            shape = sheetShape,
                            useOverlayBackdrop = true,
                            symmetricLens = true,
                            drawRim = true,
                        ),
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                        ) {
                            sheetInnerContent()
                        }
                    }
                } else {
                    Surface(
                        modifier = panelModifier,
                        shape = sheetShape,
                        color = flatColor,
                        border = flatBorder,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                    ) {
                        sheetInnerContent()
                    }
                }
            }
        }
    }
}
