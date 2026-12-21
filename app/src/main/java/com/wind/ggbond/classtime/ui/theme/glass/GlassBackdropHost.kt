package com.wind.ggbond.classtime.ui.theme.glass

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * 分层静态/动态且严格互斥的玻璃背景采集宿主：
 * - [GlassMaterial.NONE]：挂载 0 个采集节点，保持零额外图层开销。
 * - [GlassMaterial.FROSTED] / [GlassMaterial.MATTE]：仅启用 Haze 采集链路（[staticHazeState] + [dynamicHazeState]）。
 * - [GlassMaterial.LIQUID]：仅启用单遍液态背景采集链路（[staticLiquidBackdrop] + [dynamicLiquidContentBackdrop]）。
 *
 * 顶栏与静态页面仅采样静态背景层，不因列表滚动而逐帧失效；
 * 仅在当前页面明确挂载滚动内容源（且非 API 31 Haze 特例）时，底栏才采样动态合并层。
 */
@Stable
class GlassBackdropHost(
    val staticHazeState: HazeState,
    val dynamicHazeState: HazeState,
    val staticLiquidBackdrop: SinglePassLayerBackdrop,
    val dynamicLiquidContentBackdrop: SinglePassLayerBackdrop,
    val overlayHazeState: HazeState = HazeState(),
    val overlayLiquidBackdrop: SinglePassLayerBackdrop = staticLiquidBackdrop,
) {
    /** 当前导航栈中是否存在位于底栏后方的动态滚动采集源。 */
    var hasDynamicContentBehindBottomBar: Boolean by mutableStateOf(false)

    /** 当前 `[Z=3]` 应用内玻璃弹层宿主是否处于活跃状态（有弹窗/面板/菜单打开）。 */
    var hasActiveOverlay: Boolean by mutableStateOf(false)

    private var activeDynamicSourceCount: Int = 0
    private var activeOverlayCount: Int = 0

    internal fun registerDynamicSource() {
        activeDynamicSourceCount += 1
        hasDynamicContentBehindBottomBar = activeDynamicSourceCount > 0
    }

    internal fun unregisterDynamicSource() {
        activeDynamicSourceCount = (activeDynamicSourceCount - 1).coerceAtLeast(0)
        hasDynamicContentBehindBottomBar = activeDynamicSourceCount > 0
    }

    internal fun registerOverlay() {
        activeOverlayCount += 1
        hasActiveOverlay = activeOverlayCount > 0
    }

    internal fun unregisterOverlay() {
        activeOverlayCount = (activeOverlayCount - 1).coerceAtLeast(0)
        hasActiveOverlay = activeOverlayCount > 0
    }

    /**
     * 按场景选择应采样的 [HazeState]：
     * - 同窗覆盖层（`useOverlayBackdrop = true`）优先采样包含完整场景 `[Z=0..2]` 的 [overlayHazeState]；
     * - API 31（Android 12）滚动底栏强制回落到 [staticHazeState]，规避 Haze 在 API 31 的 PreDraw 逐帧失效抖动。
     */
    fun hazeStateFor(
        useDynamicContent: Boolean,
        useOverlayBackdrop: Boolean = false,
    ): HazeState {
        if (useOverlayBackdrop && hasActiveOverlay) {
            return overlayHazeState
        }
        val allowDynamicHaze = useDynamicContent &&
            hasDynamicContentBehindBottomBar &&
            Build.VERSION.SDK_INT != Build.VERSION_CODES.S
        return if (allowDynamicHaze) dynamicHazeState else staticHazeState
    }

    /**
     * 按场景选择应采样的液态 [Backdrop]（全屏覆盖层源、静态层或静态+动态合并层）。
     */
    @Composable
    fun liquidBackdropFor(
        useDynamicContent: Boolean,
        useOverlayBackdrop: Boolean = false,
    ): Backdrop {
        if (useOverlayBackdrop && hasActiveOverlay) {
            return overlayLiquidBackdrop
        }
        return if (useDynamicContent && hasDynamicContentBehindBottomBar) {
            rememberCombinedBackdrop(staticLiquidBackdrop, dynamicLiquidContentBackdrop)
        } else {
            staticLiquidBackdrop
        }
    }
}

/**
 * 在 NavGraph 之上提升创建全局共享的 [GlassBackdropHost]。
 */
@Composable
fun rememberGlassBackdropHost(): GlassBackdropHost {
    val staticHazeState = remember { HazeState() }
    val dynamicHazeState = remember { HazeState() }
    val overlayHazeState = remember { HazeState() }
    val staticLiquidBackdrop = rememberSinglePassLayerBackdrop()
    val dynamicLiquidContentBackdrop = rememberSinglePassLayerBackdrop()
    val overlayLiquidBackdrop = rememberSinglePassLayerBackdrop()
    return remember(
        staticHazeState,
        dynamicHazeState,
        overlayHazeState,
        staticLiquidBackdrop,
        dynamicLiquidContentBackdrop,
        overlayLiquidBackdrop,
    ) {
        GlassBackdropHost(
            staticHazeState = staticHazeState,
            dynamicHazeState = dynamicHazeState,
            staticLiquidBackdrop = staticLiquidBackdrop,
            dynamicLiquidContentBackdrop = dynamicLiquidContentBackdrop,
            overlayHazeState = overlayHazeState,
            overlayLiquidBackdrop = overlayLiquidBackdrop,
        )
    }
}

/**
 * 按需全屏覆盖层捕获源：仅当 `[Z=3]` 有弹层打开（`host.hasActiveOverlay == true`）且玻璃开启时挂载，
 * 将 `[Z=0..2]`（壁纸 + 页面内容 + 顶栏 + 底栏）录入弹层专用采集层；无弹窗时返回原 Modifier，0 额外图层开销。
 */
fun Modifier.glassOverlayCaptureSource(
    host: GlassBackdropHost?,
    material: GlassMaterial,
): Modifier {
    if (host == null || material == GlassMaterial.NONE || !host.hasActiveOverlay) return this
    return when (material) {
        GlassMaterial.NONE -> this
        GlassMaterial.FROSTED,
        GlassMaterial.MATTE,
        -> this.hazeSource(state = host.overlayHazeState, zIndex = 0f)
        GlassMaterial.LIQUID -> this.singlePassLayerBackdrop(host.overlayLiquidBackdrop)
    }
}

/**
 * 挂载在 `[Z=0] StaticBackgroundHost` 上的静态背景采集修饰符（壁纸或主题背景色）。
 *
 * 严格互斥：
 * - [GlassMaterial.NONE] -> 返回原 Modifier（0 采集节点）；
 * - [GlassMaterial.FROSTED] / [GlassMaterial.MATTE] -> 仅挂载 `hazeSource(zIndex = 0f)`；
 * - [GlassMaterial.LIQUID] -> 仅挂载 `singlePassLayerBackdrop(staticLiquidBackdrop)`。
 */
fun Modifier.glassStaticBackgroundSource(
    host: GlassBackdropHost?,
    material: GlassMaterial,
): Modifier {
    if (host == null || material == GlassMaterial.NONE) return this
    return when (material) {
        GlassMaterial.NONE -> this
        GlassMaterial.FROSTED,
        GlassMaterial.MATTE,
        -> {
            val withStatic = this.hazeSource(state = host.staticHazeState, zIndex = 0f)
            if (host.hasDynamicContentBehindBottomBar && Build.VERSION.SDK_INT != Build.VERSION_CODES.S) {
                // 仅当滚动页面激活时同步为 dynamicHazeState 提供 zIndex=0 底层壁纸；
                // 静态背景本身滚动期不重绘，零额外帧开销。
                withStatic.hazeSource(state = host.dynamicHazeState, zIndex = 0f)
            } else {
                withStatic
            }
        }
        GlassMaterial.LIQUID -> this.singlePassLayerBackdrop(host.staticLiquidBackdrop)
    }
}

/**
 * 挂载在滚动内容容器上的动态采集修饰符，仅在 [enabled] 为 true 且玻璃开启时激活。
 *
 * 在 API 31（[Build.VERSION_CODES.S]）上专门关闭 Haze 动态内容采集，避免 Haze 的
 * `invalidateOnHazeAreaPreDraw = true` 在每次滚动帧中触发全屏 GraphicsLayer 重建。
 */
fun Modifier.glassScrollableContentSource(
    host: GlassBackdropHost?,
    material: GlassMaterial,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || host == null || material == GlassMaterial.NONE) return this
    return when (material) {
        GlassMaterial.NONE -> this
        GlassMaterial.FROSTED,
        GlassMaterial.MATTE,
        -> {
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.S) {
                this
            } else {
                this
                    .then(DynamicGlassSourceRegistrationElement(host))
                    .hazeSource(state = host.dynamicHazeState, zIndex = 1f)
            }
        }
        GlassMaterial.LIQUID -> {
            this
                .then(DynamicGlassSourceRegistrationElement(host))
                .singlePassLayerBackdrop(host.dynamicLiquidContentBackdrop)
        }
    }
}

private data class DynamicGlassSourceRegistrationElement(
    val host: GlassBackdropHost,
) : ModifierNodeElement<DynamicGlassSourceRegistrationNode>() {
    override fun create(): DynamicGlassSourceRegistrationNode =
        DynamicGlassSourceRegistrationNode(host)

    override fun update(node: DynamicGlassSourceRegistrationNode) {
        node.updateHost(host)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "dynamicGlassSourceRegistration"
        properties["host"] = host
    }
}

private class DynamicGlassSourceRegistrationNode(
    private var host: GlassBackdropHost,
) : Modifier.Node() {
    private var registered: Boolean = false

    override fun onAttach() {
        if (!registered) {
            host.registerDynamicSource()
            registered = true
        }
    }

    override fun onDetach() {
        if (registered) {
            host.unregisterDynamicSource()
            registered = false
        }
    }

    fun updateHost(newHost: GlassBackdropHost) {
        if (host === newHost) return
        if (registered) {
            host.unregisterDynamicSource()
            newHost.registerDynamicSource()
        }
        host = newHost
    }
}
