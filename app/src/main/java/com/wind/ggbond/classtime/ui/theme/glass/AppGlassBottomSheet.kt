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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 应用内同 Window 真玻璃底部抽屉面板（替代 Material3 `ModalBottomSheet`）：
 * - 彻底消除原生 `ModalBottomSheet`（全屏 Window）调用 `setBackgroundBlurRadius` 导致整屏 scrim 误模糊的缺陷；
 * - 玻璃模式下采用四边对称圆角悬浮抽屉（`RoundedCornerShape(28.dp)` + 8dp 呼吸边距），完整解锁液态玻璃
 *   AGSL 光学折射与 45° 镜面高光，并实现像素级精确圆角裁剪；
 * - 支持顶部把手竖向下滑关闭与弹性回弹，自动适配 `imePadding()` 与 `navigationBarsPadding()`；
 * - 挂载 `Modifier.semantics { dialog() }` 确保无障碍与 UI 测试完全兼容。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppGlassBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    maxHeightFraction: Float = 0.90f,
    showDragHandle: Boolean = true,
    dragHandle: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val controller = LocalGlassOverlayController.current
    val applyGlass = shouldApplyOverlayGlass()
    val isDark = LocalAppDarkTheme.current

    if (controller == null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            containerColor = unifiedFlatDialogColor(containerColor),
            dragHandle = if (showDragHandle) dragHandle else null,
            modifier = modifier,
        ) {
            content()
        }
        return
    }

    val scrim = overlayScrimColor(isDark)
    val flatColor = unifiedFlatDialogColor(containerColor)
    val flatBorder = unifiedFlatDialogBorder()
    val configuration = LocalConfiguration.current
    val maxSheetHeight = (configuration.screenHeightDp * maxHeightFraction).dp
    val dismissThresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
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
                val panelModifier = Modifier
                    .fillMaxWidth()
                    .then(outerPadding)
                    .heightIn(max = maxSheetHeight)
                    .offset { IntOffset(0, dragOffsetY.value.roundToInt().coerceAtLeast(0)) }
                    .then(modifier)
                    .semantics { dialog() }
                    .then(clickInterceptor)

                val dragHandleModifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffsetY.value > dismissThresholdPx) {
                                    currentOnDismissRequest()
                                } else {
                                    scope.launch {
                                        dragOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                }
                            },
                            onVerticalDrag = { _, dragAmount ->
                                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                scope.launch { dragOffsetY.snapTo(next) }
                            },
                        )
                    }

                val sheetInnerContent: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (applyGlass) Modifier else Modifier.navigationBarsPadding()),
                    ) {
                        if (showDragHandle) {
                            Box(
                                modifier = dragHandleModifier.padding(top = 10.dp, bottom = 6.dp),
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
