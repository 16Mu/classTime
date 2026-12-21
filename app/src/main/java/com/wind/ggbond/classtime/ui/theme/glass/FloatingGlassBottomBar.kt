package com.wind.ggbond.classtime.ui.theme.glass

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.shapes.Capsule
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.navigation.BottomNavItem
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private val FloatingBarOuterHeight = 64.dp
private val FloatingBarIndicatorHeight = 56.dp
private val FloatingBarHorizontalPadding = 16.dp
private val FloatingBarBottomFloat = 10.dp
private val FloatingBarInnerInset = 4.dp
private val FloatingBarCapsuleShape = Capsule()

private val PillSlideSpring = SpringSpec<Float>(
    dampingRatio = 0.78f,
    stiffness = 460f,
    visibilityThreshold = 0.001f,
)

private val PillPressSpring = SpringSpec<Float>(
    dampingRatio = 0.75f,
    stiffness = 520f,
    visibilityThreshold = 0.001f,
)

/**
 * 悬浮玻璃底栏胶囊阻尼弹簧与手势控制器：
 * - 使用 `Modifier.onSizeChanged` 采集容器宽度，杜绝 `BoxWithConstraints` 二次子组合；
 * - 使用 `SystemClock.uptimeMillis()` 追踪水平拖拽瞬时速度，驱动弹性压缩形变与惯性吸附；
 * - 将外部路由同步（仅驱动视觉弹簧）与用户主动点击/拖拽回调彻底分离，避免返回键或深链二次导航。
 */
@Stable
internal class FloatingPillDragController(
    private val tabCount: Int,
    initialIndex: Int,
    private val scope: CoroutineScope,
) {
    private val safeMaxIndex: Float = (tabCount - 1).coerceAtLeast(0).toFloat()

    private val offsetAnimatable = Animatable(initialIndex.coerceIn(0, (tabCount - 1).coerceAtLeast(0)).toFloat())
    private val pressAnimatable = Animatable(0f)

    var innerWidthPx by mutableFloatStateOf(0f)
    var isDragging by mutableStateOf(false)
        private set
    var velocityTabsPerSec by mutableFloatStateOf(0f)
        private set

    private var lastEventUptimeMs: Long = 0L
    private var slideJob: Job? = null
    private var pressJob: Job? = null

    val currentOffset: Float
        get() = offsetAnimatable.value

    val pressProgress: Float
        get() = pressAnimatable.value

    val isAnimating: Boolean
        get() = isDragging || offsetAnimatable.isRunning || pressAnimatable.isRunning

    val tabWidthPx: Float
        get() = if (tabCount > 0) innerWidthPx / tabCount.toFloat() else 0f

    fun animateToIndexExternal(targetIndex: Int) {
        if (isDragging) return
        val clamped = targetIndex.coerceIn(0, (tabCount - 1).coerceAtLeast(0)).toFloat()
        if (abs(offsetAnimatable.targetValue - clamped) < 0.001f && !offsetAnimatable.isRunning) {
            return
        }
        slideJob?.cancel()
        slideJob = scope.launch {
            offsetAnimatable.animateTo(clamped, animationSpec = PillSlideSpring)
            velocityTabsPerSec = 0f
        }
    }

    fun onTapIndex(targetIndex: Int) {
        val clamped = targetIndex.coerceIn(0, (tabCount - 1).coerceAtLeast(0)).toFloat()
        val distance = abs(offsetAnimatable.value - clamped)
        slideJob?.cancel()
        slideJob = scope.launch {
            offsetAnimatable.animateTo(clamped, animationSpec = PillSlideSpring)
            velocityTabsPerSec = 0f
        }
        if (distance > 0.05f) {
            pressJob?.cancel()
            pressJob = scope.launch {
                pressAnimatable.animateTo(0.85f, animationSpec = PillPressSpring)
                pressAnimatable.animateTo(0f, animationSpec = PillPressSpring)
            }
        }
    }

    fun beginDrag(initialPointerXInInner: Float) {
        if (tabWidthPx <= 0f) return
        isDragging = true
        lastEventUptimeMs = SystemClock.uptimeMillis()
        velocityTabsPerSec = 0f
        slideJob?.cancel()
        pressJob?.cancel()
        pressJob = scope.launch {
            pressAnimatable.animateTo(1f, animationSpec = PillPressSpring)
        }
        val pointerIndex = ((initialPointerXInInner / tabWidthPx) - 0.5f).coerceIn(0f, safeMaxIndex)
        scope.launch {
            // 若手指从当前选中项之外启动横滑，平滑吸附至指尖位置
            if (abs(pointerIndex - offsetAnimatable.value) > 0.65f) {
                offsetAnimatable.snapTo(pointerIndex)
            }
        }
    }

    fun dragBy(deltaXPx: Float) {
        val width = tabWidthPx
        if (!isDragging || width <= 0f) return
        val nowMs = SystemClock.uptimeMillis()
        val dtMs = (nowMs - lastEventUptimeMs).coerceAtLeast(1L)
        lastEventUptimeMs = nowMs

        val deltaTabs = deltaXPx / width
        val rawNext = offsetAnimatable.value + deltaTabs
        val dampedNext = applyRubberBand(rawNext, 0f, safeMaxIndex)

        val instantVelocity = (deltaTabs / (dtMs / 1000f)).coerceIn(-12f, 12f)
        velocityTabsPerSec = velocityTabsPerSec * 0.65f + instantVelocity * 0.35f

        scope.launch {
            offsetAnimatable.snapTo(dampedNext)
        }
    }

    fun finishDrag(): Int {
        isDragging = false
        val projected = (offsetAnimatable.value + velocityTabsPerSec * 0.08f)
            .roundToInt()
            .coerceIn(0, (tabCount - 1).coerceAtLeast(0))
        slideJob?.cancel()
        slideJob = scope.launch {
            offsetAnimatable.animateTo(projected.toFloat(), animationSpec = PillSlideSpring)
            velocityTabsPerSec = 0f
        }
        pressJob?.cancel()
        pressJob = scope.launch {
            pressAnimatable.animateTo(0f, animationSpec = PillPressSpring)
        }
        return projected
    }

    fun cancelDrag(fallbackIndex: Int) {
        isDragging = false
        velocityTabsPerSec = 0f
        val clamped = fallbackIndex.coerceIn(0, (tabCount - 1).coerceAtLeast(0)).toFloat()
        slideJob?.cancel()
        slideJob = scope.launch {
            offsetAnimatable.animateTo(clamped, animationSpec = PillSlideSpring)
        }
        pressJob?.cancel()
        pressJob = scope.launch {
            pressAnimatable.animateTo(0f, animationSpec = PillPressSpring)
        }
    }

    private fun applyRubberBand(value: Float, minVal: Float, maxVal: Float): Float {
        return when {
            value < minVal -> {
                val overscroll = minVal - value
                minVal - (overscroll * 0.24f).coerceAtMost(0.18f)
            }
            value > maxVal -> {
                val overscroll = value - maxVal
                maxVal + (overscroll * 0.24f).coerceAtMost(0.18f)
            }
            else -> value
        }
    }
}

/**
 * 统一的底栏路由跳转逻辑（与 `BottomNavigationBar` 完全一致，避免状态丢失或重复入栈）。
 */
fun navigateBottomNavItem(
    navController: NavController,
    item: BottomNavItem,
) {
    navController.navigate(item.route) {
        popUpTo(navController.graph.startDestinationId) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * 面向 `NavController` 的便捷悬浮玻璃底栏重载。
 */
@Composable
fun FloatingGlassBottomBar(
    navController: NavController,
    currentRoute: String?,
    modifier: Modifier = Modifier,
) {
    FloatingGlassBottomBar(
        selectedRoute = currentRoute,
        onSelectItem = { item -> navigateBottomNavItem(navController, item) },
        modifier = modifier,
    )
}

/**
 * iOS 26 风格悬浮胶囊玻璃底部导航栏：
 * - 外壳 64dp `Capsule()`，左右 16dp 边距，底部 `navigationBarsPadding() + 10.dp` 悬浮，内置 56dp 滑动指示胶囊；
 * - 完整支持毛玻璃（FROSTED）、磨砂玻璃（MATTE）、液态玻璃（LIQUID）三种材质及 API 26–32 优雅降级；
 * - **空闲门控液态放大镜**：液态模式下，隐藏 `.alpha(0f)` 强调色传送门 `Row`、`CombinedBackdrop`、
 *   按压/拖拽形变与 7 通道色散 `chromaticAberration = true` 严格门控在
 *   `controller.pressProgress > 0.001f || controller.isAnimating` 内；静态静止态（占 99% 时长）
 *   仅通过轻量 `drawBehind` 渲染清晰静止胶囊，0 隐藏传送门、0 色散开销；
 * - 完整保留 `selectableGroup`、`Role.Tab`、`testTag("bottom-nav-${item.route}")` 与精确中文标签，
 *   水平拖拽仅在超出 `touchSlop` 后拦截，绝不吞没点击或 UI 测试 `performClick()`。
 */
@Composable
fun FloatingGlassBottomBar(
    selectedRoute: String?,
    onSelectItem: (BottomNavItem) -> Unit,
    modifier: Modifier = Modifier,
    items: List<BottomNavItem> = BottomNavItem.items,
) {
    if (items.isEmpty()) return

    val material = LocalGlassMaterial.current
    val host = LocalGlassBackdropHost.current
    val liveParamsState = LocalGlassLiveParams.current
    val isDark = LocalAppDarkTheme.current
    val isWallpaperEnabled = LocalWallpaperEnabled.current
    val colors = MaterialTheme.colorScheme
    val haptic = rememberAppHapticFeedback()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val reduceOnLowPower by remember(liveParamsState) {
        derivedStateOf { liveParamsState.value.reduceEffectsOnLowPower }
    }
    val capability = rememberGlassCapability(reduceOnLowPower)

    val selectedIndex = remember(items, selectedRoute) {
        items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    }

    val controller = remember(items.size, scope) {
        FloatingPillDragController(
            tabCount = items.size,
            initialIndex = selectedIndex,
            scope = scope,
        )
    }

    // 外部路由变更同步：仅驱动弹簧动画，绝不回调 onSelectItem 防止返回键/深链重复导航
    LaunchedEffect(selectedIndex) {
        controller.animateToIndexExternal(selectedIndex)
    }

    val latestItems by rememberUpdatedState(items)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestOnSelectItem by rememberUpdatedState(onSelectItem)

    val isMorphing by remember(controller) {
        derivedStateOf { controller.pressProgress > 0.001f || controller.isAnimating }
    }
    val useLiquidMorphLens =
        material == GlassMaterial.LIQUID &&
            capability == GlassCapabilityLevel.FULL_LIQUID_AGSL &&
            host != null

    val innerInsetPx = with(density) { FloatingBarInnerInset.toPx() }

    val indicatorFillColor = remember(colors, isDark, material) {
        when (material) {
            GlassMaterial.LIQUID -> if (isDark) {
                colors.primary.copy(alpha = 0.28f)
            } else {
                Color.White.copy(alpha = 0.52f)
            }
            GlassMaterial.MATTE -> if (isDark) {
                colors.primaryContainer.copy(alpha = 0.42f)
            } else {
                colors.primaryContainer.copy(alpha = 0.72f)
            }
            else -> if (isDark) {
                colors.primaryContainer.copy(alpha = 0.44f)
            } else {
                colors.primaryContainer.copy(alpha = 0.76f)
            }
        }
    }
    val indicatorRimTop = remember(isDark) {
        if (isDark) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.85f)
    }
    val indicatorRimBottom = remember(isDark) {
        if (isDark) Color.Black.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.08f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = FloatingBarHorizontalPadding)
            .padding(bottom = FloatingBarBottomFloat),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(FloatingBarOuterHeight)
                .glassChromeSurface(
                    role = GlassSurfaceRole.BOTTOM_NAV_BAR,
                    shape = FloatingBarCapsuleShape,
                    host = host,
                    isDark = isDark,
                    isWallpaperEnabled = isWallpaperEnabled,
                    useDynamicContent = true,
                    symmetricLens = true,
                )
                .onSizeChanged { size ->
                    controller.innerWidthPx = (size.width - innerInsetPx * 2f).coerceAtLeast(0f)
                }
                .pointerInput(controller) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalDx = 0f
                        var totalDy = 0f
                        var dragEngaged = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (dragEngaged) {
                                    change.consume()
                                    val targetIndex = controller.finishDrag()
                                    val targetItem = latestItems.getOrNull(targetIndex)
                                    if (targetItem != null && targetIndex != latestSelectedIndex) {
                                        haptic.tick()
                                        latestOnSelectItem(targetItem)
                                    }
                                }
                                break
                            }

                            val delta = change.positionChange()
                            if (!dragEngaged) {
                                totalDx += delta.x
                                totalDy += delta.y
                                if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                    dragEngaged = true
                                    controller.beginDrag(change.position.x - innerInsetPx)
                                    controller.dragBy(delta.x)
                                    change.consume()
                                } else if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx)) {
                                    // 竖向滑动不拦截，交还页面滚动
                                    break
                                }
                            } else {
                                if (delta.x != 0f) {
                                    controller.dragBy(delta.x)
                                }
                                change.consume()
                            }
                        }

                        if (dragEngaged && controller.isDragging) {
                            controller.cancelDrag(latestSelectedIndex)
                        }
                    }
                },
        ) {
            if (useLiquidMorphLens && isMorphing && host != null) {
                // 仅在按压/滑动形变瞬间（~300ms）挂载强调色隐藏传送门 + CombinedBackdrop + 7通道色散放大透镜
                val outerBackdrop = host.liquidBackdropFor(useDynamicContent = true)
                LiquidMorphingPillOverlay(
                    items = items,
                    controller = controller,
                    outerBackdrop = outerBackdrop,
                    accentTint = indicatorFillColor,
                    accentContentColor = colors.primary,
                    isDark = isDark,
                )
            } else {
                // 静态空闲态与毛玻璃/磨砂/降级模式：零隐藏传送门、零色散，单层 drawBehind 零重组渲染滑动胶囊
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(FloatingBarInnerInset)
                        .drawBehind {
                            val tabWidth = controller.tabWidthPx
                            if (tabWidth <= 0f || size.height <= 0f) return@drawBehind
                            val pillHeight = minOf(size.height, FloatingBarIndicatorHeight.toPx())
                            val topY = (size.height - pillHeight) * 0.5f
                            val offsetX = controller.currentOffset * tabWidth
                            val press = controller.pressProgress
                            val velocityStretch = (abs(controller.velocityTabsPerSec) * 0.015f).coerceAtMost(0.08f)
                            val scaleX = 1f + press * 0.04f + velocityStretch
                            val scaleY = 1f + press * 0.03f - velocityStretch * 0.45f
                            val pivot = Offset(offsetX + tabWidth * 0.5f, topY + pillHeight * 0.5f)
                            val cornerRadius = CornerRadius(pillHeight * 0.5f, pillHeight * 0.5f)

                            withTransform({
                                scale(scaleX = scaleX, scaleY = scaleY, pivot = pivot)
                            }) {
                                drawRoundRect(
                                    color = indicatorFillColor,
                                    topLeft = Offset(offsetX, topY),
                                    size = Size(tabWidth, pillHeight),
                                    cornerRadius = cornerRadius,
                                )
                                val rimStrokePx = 0.8.dp.toPx()
                                val halfRim = rimStrokePx * 0.5f
                                if (tabWidth > rimStrokePx && pillHeight > rimStrokePx) {
                                    val rimBrush = Brush.linearGradient(
                                        colors = listOf(indicatorRimTop, indicatorRimBottom),
                                        start = Offset(offsetX, topY),
                                        end = Offset(offsetX + tabWidth, topY + pillHeight),
                                    )
                                    drawRoundRect(
                                        brush = rimBrush,
                                        topLeft = Offset(offsetX + halfRim, topY + halfRim),
                                        size = Size(tabWidth - rimStrokePx, pillHeight - rimStrokePx),
                                        cornerRadius = CornerRadius((pillHeight - rimStrokePx) * 0.5f),
                                        style = Stroke(width = rimStrokePx),
                                    )
                                }
                            }
                        },
                )
            }

            // 可见语义导航行：严格保持 selectableGroup + Role.Tab + testTag + 精确标签文本
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(FloatingBarInnerInset)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    key(item.route) {
                        val interactionSource = remember { MutableInteractionSource() }
                        val iconTint = if (selected) {
                            if (material == GlassMaterial.LIQUID) colors.primary else colors.onPrimaryContainer
                        } else {
                            if (isDark) colors.onSurface.copy(alpha = 0.72f) else colors.onSurfaceVariant
                        }
                        val labelTint = if (selected) {
                            if (material == GlassMaterial.LIQUID) colors.primary else colors.onSurface
                        } else {
                            if (isDark) colors.onSurface.copy(alpha = 0.72f) else colors.onSurfaceVariant
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("bottom-nav-${item.route}")
                                .selectable(
                                    selected = selected,
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = {
                                        if (!selected) {
                                            haptic.tick()
                                            onSelectItem(item)
                                        }
                                        controller.onTapIndex(index)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.icon,
                                    contentDescription = item.label,
                                    tint = iconTint,
                                    modifier = Modifier.size(23.dp),
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = labelTint,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 液态玻璃按压/滑动形变期间挂载的放大镜指示胶囊：
 * - 隐藏 `.alpha(0f)` 强调色传送门 `Row` 强制附加 `.clearAndSetSemantics {}`，
 *   防止无障碍与 Compose UI 测试节点树出现重复的“课表 / 工具 / 我的”节点；
 * - 使用 `rememberCombinedBackdrop(outerBackdrop, portalBackdrop)` + 缓存 `drawBackdrop` 渲染
 *   按压弹性形变与 7 通道色散折射透镜。
 */
@Composable
private fun LiquidMorphingPillOverlay(
    items: List<BottomNavItem>,
    controller: FloatingPillDragController,
    outerBackdrop: Backdrop,
    accentTint: Color,
    accentContentColor: Color,
    isDark: Boolean,
) {
    val portalBackdrop = rememberSinglePassLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(outerBackdrop, portalBackdrop)
    val density = LocalDensity.current
    val pillWidthDp = with(density) { controller.tabWidthPx.coerceAtLeast(1f).toDp() }

    val cachedLensModifier = remember(combinedBackdrop, controller, accentTint, isDark) {
        Modifier.drawBackdrop(
            backdrop = combinedBackdrop,
            shape = { FloatingBarCapsuleShape },
            effects = {
                blur(2.dp.toPx())
                lens(
                    refractionHeight = 10.dp.toPx(),
                    refractionAmount = 16.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = true,
                )
            },
            highlight = {
                Highlight(
                    width = 1.dp,
                    blurRadius = 0.5.dp,
                    alpha = if (isDark) 0.70f else 0.90f,
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = if (isDark) 0.60f else 0.85f),
                        angle = 45f,
                        falloff = 1.0f,
                    ),
                )
            },
            shadow = null,
            layerBlock = {
                val tabWidth = controller.tabWidthPx
                val press = controller.pressProgress
                val velocityStretch = (abs(controller.velocityTabsPerSec) * 0.02f).coerceAtMost(0.11f)
                val directionBias = sign(controller.velocityTabsPerSec) * velocityStretch * 12f
                translationX = controller.currentOffset * tabWidth + directionBias
                scaleX = 1f + press * 0.08f + velocityStretch
                scaleY = 1f + press * 0.06f - velocityStretch * 0.45f
            },
            onDrawSurface = {
                val outline = FloatingBarCapsuleShape.createOutline(size, layoutDirection, this)
                drawOutline(outline = outline, color = accentTint)
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(FloatingBarInnerInset),
    ) {
        // 隐藏强调色传送门层：仅向透镜提供放大折射内容，彻底清除语义避免 UI 测试冲突
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics {}
                .alpha(0f)
                .singlePassLayerBackdrop(portalBackdrop),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = item.selectedIcon,
                            contentDescription = null,
                            tint = accentContentColor,
                            modifier = Modifier.size(23.dp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = accentContentColor,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 滑动液态放大镜胶囊
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(pillWidthDp)
                .height(FloatingBarIndicatorHeight)
                .then(cachedLensModifier),
        )
    }
}
