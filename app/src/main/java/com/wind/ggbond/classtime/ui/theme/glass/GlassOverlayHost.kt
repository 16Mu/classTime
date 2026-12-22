package com.wind.ggbond.classtime.ui.theme.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import java.util.concurrent.atomic.AtomicLong

private val overlayEntryIdGenerator = AtomicLong(1L)

/**
 * 位于 [GlassAppShell] `[Z=3]` 的应用内同 Window 弹层条目。
 *
 * 将弹窗、底部面板、下拉菜单与浮层统一渲染在主 Activity Window 内，使其可以直接复用
 * [GlassBackdropHost.overlayHazeState] 与 [GlassBackdropHost.overlayLiquidBackdrop]，
 * 在 API 31+ 上 100% 呈现真实毛玻璃柔焦、磨砂颗粒与液态 AGSL 折射，并实现像素级精确圆角裁剪。
 */
@Stable
class GlassOverlayEntry(
    val id: Long,
    initialDismissOnBackPress: Boolean,
    initialDismissOnClickOutside: Boolean,
    initialScrimColor: Color,
    initialOnDismissRequest: () -> Unit,
    initialContent: @Composable (GlassOverlayHostMetrics) -> Unit,
) {
    var dismissOnBackPress by mutableStateOf(initialDismissOnBackPress)
    var dismissOnClickOutside by mutableStateOf(initialDismissOnClickOutside)
    var scrimColor by mutableStateOf(initialScrimColor)
    var onDismissRequest by mutableStateOf(initialOnDismissRequest)
    var content by mutableStateOf(initialContent)
}

/**
 * [GlassOverlayHost] 在根坐标系中的原点与尺寸，供下拉菜单和定位浮层做像素精确对齐。
 */
data class GlassOverlayHostMetrics(
    val originInRoot: Offset = Offset.Zero,
    val size: IntSize = IntSize.Zero,
)

/**
 * 同 Window 玻璃弹层栈控制器，由 [GlassAppShell] 创建并通过 [LocalGlassOverlayController] 向下提供。
 */
@Stable
class GlassOverlayController(
    private val backdropHost: GlassBackdropHost,
) {
    internal val entries = mutableStateListOf<GlassOverlayEntry>()

    fun show(entry: GlassOverlayEntry) {
        if (entries.none { it.id == entry.id }) {
            entries.add(entry)
            backdropHost.registerOverlay()
        }
    }

    fun dismiss(id: Long) {
        val index = entries.indexOfFirst { it.id == id }
        if (index >= 0) {
            entries.removeAt(index)
            backdropHost.unregisterOverlay()
        }
    }
}

/**
 * 全局应用内玻璃弹层控制器；位于 [GlassAppShell] 之外（如独立 Activity、引导页或预览）时为 `null`，
 * 此时弹层组件自动优雅降级为原生 `Dialog` / `ModalBottomSheet` / `DropdownMenu`。
 */
val LocalGlassOverlayController = compositionLocalOf<GlassOverlayController?> { null }

@Composable
internal fun rememberGlassOverlayController(
    backdropHost: GlassBackdropHost,
): GlassOverlayController = remember(backdropHost) {
    GlassOverlayController(backdropHost)
}

/**
 * 在调用方组合树中声明式注册一条同 Window 弹层条目：
 * - 通过 `SideEffect` 实时同步调用方重组后的状态、回调与内容；
 * - 卸载时通过 `DisposableEffect.onDispose` 自动出栈并释放 `backdropHost` 的按需捕获标记。
 */
@Composable
fun GlassOverlayEntryHost(
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    scrimColor: Color = Color.Transparent,
    onDismissRequest: () -> Unit,
    content: @Composable (GlassOverlayHostMetrics) -> Unit,
) {
    val controller = LocalGlassOverlayController.current ?: return
    val entry = remember {
        GlassOverlayEntry(
            id = overlayEntryIdGenerator.getAndIncrement(),
            initialDismissOnBackPress = dismissOnBackPress,
            initialDismissOnClickOutside = dismissOnClickOutside,
            initialScrimColor = scrimColor,
            initialOnDismissRequest = onDismissRequest,
            initialContent = content,
        )
    }
    SideEffect {
        entry.dismissOnBackPress = dismissOnBackPress
        entry.dismissOnClickOutside = dismissOnClickOutside
        entry.scrimColor = scrimColor
        entry.onDismissRequest = onDismissRequest
        entry.content = content
    }
    DisposableEffect(controller, entry.id) {
        controller.show(entry)
        onDispose {
            controller.dismiss(entry.id)
        }
    }
}

/**
 * `[Z=3]` 应用内玻璃弹层承载层，按入栈顺序渲染所有打开的 Dialog / BottomSheet / DropdownMenu / Popup。
 */
@Composable
internal fun GlassOverlayHost(
    controller: GlassOverlayController,
    modifier: Modifier = Modifier,
) {
    var metrics by remember { mutableStateOf(GlassOverlayHostMetrics()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val newOrigin = coords.positionInRoot()
                    val newSize = coords.size
                    if (newOrigin != metrics.originInRoot || newSize != metrics.size) {
                        metrics = GlassOverlayHostMetrics(originInRoot = newOrigin, size = newSize)
                    }
                }
            },
    ) {
        val topEntryId = controller.entries.lastOrNull()?.id
        controller.entries.forEach { entry ->
            key(entry.id) {
                val isModalEntry = entry.dismissOnBackPress ||
                    entry.dismissOnClickOutside ||
                    entry.scrimColor.alpha > 0f
                // 在每个弹层条目入栈组合时动态注册 BackHandler，确保其始终位于 NavHost 与页面级
                // BackHandler 之上；栈顶模态弹层始终消费返回键，防止不可取消弹窗被穿透绕过，
                // 仅在 dismissOnBackPress 为 true 时执行关闭回调。
                BackHandler(enabled = entry.id == topEntryId && isModalEntry) {
                    if (entry.dismissOnBackPress) {
                        entry.onDismissRequest()
                    }
                }
                val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
                Box(modifier = Modifier.fillMaxSize()) {
                    // 仅在需要遮罩或点击外部关闭时才挂载全屏拦截层；按住拖动期间保持透传不吞噬底层手势
                    if (entry.dismissOnClickOutside || entry.scrimColor.alpha > 0f) {
                        AnimatedVisibility(
                            visibleState = visibleState,
                            enter = fadeIn(animationSpec = tween(durationMillis = 160)),
                            exit = fadeOut(animationSpec = tween(durationMillis = 120)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(entry.scrimColor)
                                    .pointerInput(entry.id) {
                                        detectTapGestures {
                                            if (entry.dismissOnClickOutside) {
                                                entry.onDismissRequest()
                                            }
                                        }
                                    },
                            )
                        }
                    }
                    entry.content(metrics)
                }
            }
        }
    }
}
