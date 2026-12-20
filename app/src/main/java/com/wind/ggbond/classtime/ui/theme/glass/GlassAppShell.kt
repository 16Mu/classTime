package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.navigation.BottomNavItem

/**
 * 全局玻璃渲染壳层，供 `MainContent.kt` 轻量接入：
 * - 在 `LaunchedEffect` 中订阅 [GlassPreferencesRepository.livePreferences] 并直接写入
 *   [GlassLiveParamsState.value]，滑块实时预览期间不触发外层 `SuccessContent` 或 `NavGraph` 重组；
 * - 仅在离散材质 [GlassMaterial] 变化时更新 [LocalGlassMaterial]；
 * - 统一提供 [LocalGlassMaterial]、[LocalGlassLiveParams]、[LocalGlassBackdropHost]、
 *   [LocalBottomBarClearance]；
 * - 严格按三层 Z 序编排：
 *   - `[Z=0] StaticBackgroundHost`（挂载 [glassStaticBackgroundSource]）；
 *   - `[Z=1] content`（主内容 / NavGraph）；
 *   - `[Z=2] FloatingGlassBottomBar`（仅在 `showBottomBar && material != GlassMaterial.NONE` 时覆盖显示）。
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
        LocalBottomBarClearance provides bottomBarClearance,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            // [Z=0] StaticBackgroundHost（壁纸与主题静态背景）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassStaticBackgroundSource(backdropHost, material),
            ) {
                backgroundContent()
            }

            // [Z=0.5] 状态栏无接缝玻璃延展层：与各页顶栏玻璃材质连成一体，消除状态栏下方割裂横线
            if (material != GlassMaterial.NONE) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .align(Alignment.TopCenter)
                        .glassChromeSurface(
                            role = GlassSurfaceRole.TOP_APP_BAR,
                            shape = RectangleShape,
                            host = backdropHost,
                            useDynamicContent = false,
                            symmetricLens = false,
                            drawRim = false,
                        ),
                )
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
