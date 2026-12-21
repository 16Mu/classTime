package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors

/**
 * 全仓统一的玻璃顶部栏组件：
 * - 将系统状态栏区域（`statusBarsPadding()`）与 `TopAppBar` 合并进同一个连续的
 *   `glassChromeSurface(TOP_APP_BAR)` 节点内，彻底消除旧版 `[Z=0.5]` 状态栏独立玻璃条与
 *   页面 `TopAppBar` 之间的水平接缝、页面转场脱节及 20+ 二级页顶部孤立黑条断层；
 * - 玻璃关闭（`GlassMaterial.NONE`）时自动退回原有 [wallpaperTopAppBarColors]，100% 保持既有行为。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    useDynamicContent: Boolean = false,
    showDividerWhenFlat: Boolean = false,
    extraBottomContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val isGlassEnabled = LocalGlassMaterial.current != GlassMaterial.NONE
    val isWallpaperEnabled = LocalWallpaperEnabled.current
    val colors = MaterialTheme.colorScheme

    val containerModifier = if (isGlassEnabled) {
        modifier
            .fillMaxWidth()
            .glassChromeSurface(
                role = GlassSurfaceRole.TOP_APP_BAR,
                shape = RectangleShape,
                useDynamicContent = useDynamicContent,
                symmetricLens = false,
                drawRim = true,
            )
    } else {
        modifier.fillMaxWidth()
    }

    val topBarColors = if (isGlassEnabled) {
        TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            navigationIconContentColor = colors.onSurface,
            titleContentColor = colors.onSurface,
            actionIconContentColor = colors.onSurface,
        )
    } else {
        wallpaperTopAppBarColors()
    }

    Column(modifier = containerModifier) {
        TopAppBar(
            title = title,
            navigationIcon = navigationIcon,
            actions = actions,
            modifier = Modifier.statusBarsPadding(),
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = topBarColors,
        )
        if (extraBottomContent != null) {
            extraBottomContent()
        }
        if (showDividerWhenFlat && !isGlassEnabled && !isWallpaperEnabled) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colors.outlineVariant.copy(alpha = 0.35f),
            )
        }
    }
}
