package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.navigation.BottomNavItem

/**
 * 全局玻璃渲染壳层，供 `MainContent.kt` 轻量接入：
 * - 在 `LaunchedEffect` 中订阅 [GlassPreferencesRepository.livePreferences] 并直接写入
 *   [GlassLiveParamsState.value]，滑块实时预览期间不触发外层 `SuccessContent` 或 `NavGraph` 重组；
 * - 仅在离散材质 [GlassMaterial] 变化时更新 [LocalGlassMaterial]；
 * - 统一提供 [LocalGlassMaterial]、[LocalGlassLiveParams]、[LocalGlassBackdropHost]、
 *   [LocalGlassOverlayController]、[LocalBottomBarClearance]；
 * - 状态栏区域不再单独切片绘制独立玻璃条，而是由全仓统一的 [GlassTopAppBar] 将状态栏与顶栏合并进
 *   同一连续玻璃节点，彻底消除状态栏接缝与 20+ 二级页顶部孤立黑条断层；
 * - 严格按四层 Z 序编排：
 *   - Capture Scope（仅当 `[Z=3]` 有弹层打开时按需激活 [glassOverlayCaptureSource]，平时 0 开销）：
 *     - `[Z=0] StaticBackgroundHost`（挂载 [glassStaticBackgroundSource]）；
 *     - `[Z=1] content`（主内容 / NavGraph）；
 *     - `[Z=2] FloatingGlassBottomBar`（仅在 `showBottomBar && material != GlassMaterial.NONE` 时覆盖显示）；
 *   - `[Z=3] GlassOverlayHost`（应用内同 Window 弹窗 / BottomSheet / DropdownMenu / Popup）。
 */
@Composable
fun GlassAppShell(
    glassPreferencesRepository: GlassPreferencesRepository?,
    initialGlassPreferences: GlassPreferences = GlassPreferences(),
    showBottomBar: Boolean,
    currentRoute: String?,
    onSelectBottomNavItem: (BottomNavItem) -> Unit,
    backgroundContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val liveParamsState = remember { GlassLiveParamsState(initialGlassPreferences) }
    var material by remember { mutableStateOf(initialGlassPreferences.material) }
    val backdropHost = rememberGlassBackdropHost()
    val overlayController = rememberGlassOverlayController(backdropHost)

    LaunchedEffect(glassPreferencesRepository) {
        if (glassPreferencesRepository == null) return@LaunchedEffect
        glassPreferencesRepository.livePreferences.collect { prefs ->
            liveParamsState.value = prefs
            if (material != prefs.material) {
                material = prefs.material
            }
        }
    }

    LaunchedEffect(glassPreferencesRepository, initialGlassPreferences) {
        if (glassPreferencesRepository != null) return@LaunchedEffect
        val normalized = initialGlassPreferences.normalized()
        liveParamsState.value = normalized
        if (material != normalized.material) {
            material = normalized.material
        }
    }

    val bottomBarClearance = if (showBottomBar && material != GlassMaterial.NONE) {
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        FloatingGlassBottomBarClearance + navBarBottom
    } else {
        0.dp
    }

    CompositionLocalProvider(
        LocalGlassMaterial provides material,
        LocalGlassLiveParams provides liveParamsState,
        LocalGlassBackdropHost provides backdropHost,
        LocalGlassOverlayController provides overlayController,
        LocalBottomBarClearance provides bottomBarClearance,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            // [Z=0..2] 场景容器：仅在存在活跃同窗弹层时按需开启全屏 Overlay 捕获源
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassOverlayCaptureSource(backdropHost, material),
            ) {
                // [Z=0] StaticBackgroundHost（壁纸与主题静态背景）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .glassStaticBackgroundSource(backdropHost, material),
                ) {
                    backgroundContent()
                }

                // [Z=1] 主内容区域（NavGraph / Scaffold）
                Box(modifier = Modifier.fillMaxSize()) {
                    content()
                }

                // [Z=2] 悬浮玻璃底栏覆盖层（仅在开启玻璃材质且当前路由展示底栏时挂载）
                if (showBottomBar && material != GlassMaterial.NONE) {
                    FloatingGlassBottomBar(
                        selectedRoute = currentRoute,
                        onSelectItem = onSelectBottomNavItem,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            // [Z=3] 应用内同 Window 玻璃弹层宿主（弹窗 / BottomSheet / 下拉菜单 / Popup）
            GlassOverlayHost(
                controller = overlayController,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 面向 `NavController` 的便捷 [GlassAppShell] 重载。
 */
@Composable
fun GlassAppShell(
    glassPreferencesRepository: GlassPreferencesRepository?,
    initialGlassPreferences: GlassPreferences = GlassPreferences(),
    showBottomBar: Boolean,
    navController: NavController,
    currentRoute: String?,
    backgroundContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    GlassAppShell(
        glassPreferencesRepository = glassPreferencesRepository,
        initialGlassPreferences = initialGlassPreferences,
        showBottomBar = showBottomBar,
        currentRoute = currentRoute,
        onSelectBottomNavItem = { item -> navigateBottomNavItem(navController, item) },
        backgroundContent = backgroundContent,
        modifier = modifier,
        content = content,
    )
}
