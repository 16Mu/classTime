package com.wind.ggbond.classtime.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.wind.ggbond.classtime.data.local.entity.Course

val LocalWallpaperEnabled = staticCompositionLocalOf { false }
internal val LocalPaletteCourses = staticCompositionLocalOf<List<Course>> { emptyList() }
internal val LocalCourseColors = compositionLocalOf<Map<String, String>> { emptyMap() }
internal val LocalWallpaperLibrary = staticCompositionLocalOf { WallpaperLibrary() }

@Composable
internal fun timetableCourseColors(grid: Boolean, courses: List<Course>, scheduleId: Long): Map<String, String> {
    val library = LocalWallpaperLibrary.current
    if (!grid || library.active != null) return LocalCourseColors.current
    val theme = library.courseTheme(scheduleId)
    return remember(courses, theme) { WallpaperCoursePalette.gridColors(courses, theme) }
}

// 明暗主题分别提亮、压暗壁纸，给透明区域的文字及系统图标提供对比度。
internal fun wallpaperScrim(surface: Color, dark: Boolean, transparency: Float = if (dark) 0.25f else 0.40f): Color =
    lerp(if (dark) Color.Black else Color.White, surface, 0.5f).copy(alpha = 1f - transparency.coerceIn(0f, 1f))

/** 按当前可见壁纸及遮罩判断系统栏图标明暗，保留每张壁纸独立的明暗透明度。 */
internal fun systemBarDarkBackground(dark: Boolean, surface: Color, wallpaper: BackgroundScheme?): Boolean {
    if (wallpaper == null) return dark
    val transparency = if (dark) wallpaper.darkScrimTransparency else wallpaper.lightScrimTransparency
    val background = wallpaperScrim(surface, dark, transparency).compositeOver(Color(wallpaper.seedColor))
    return background.luminance() < 0.5f
}

/** 弹层保留轮廓，同时透出当前壁纸；不改变实体课程的颜色。 */
@Composable
internal fun wallpaperPanelColor(): Color = MaterialTheme.colorScheme.surfaceContainer.let {
    if (LocalWallpaperEnabled.current) it.copy(alpha = 0.80f) else it
}

/** 表单和确认弹层更接近不透明，避免壁纸上的课程文字穿透干扰阅读。 */
@Composable
internal fun wallpaperDialogColor(): Color = MaterialTheme.colorScheme.surfaceContainer.let {
    if (LocalWallpaperEnabled.current) it.copy(alpha = 0.92f) else it
}

@Composable
internal fun wallpaperActionColor(): Color =
    if (LocalWallpaperEnabled.current) Color.Transparent else MaterialTheme.colorScheme.primaryContainer

@Composable
internal fun wallpaperActionContentColor(): Color =
    if (LocalWallpaperEnabled.current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun wallpaperTopAppBarColors(): TopAppBarColors {
    val immersive = LocalWallpaperEnabled.current
    val colors = MaterialTheme.colorScheme
    return if (immersive) TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = Color.Transparent,
        navigationIconContentColor = colors.onSurface,
        titleContentColor = colors.onSurface,
        actionIconContentColor = colors.onSurface,
    ) else TopAppBarDefaults.topAppBarColors()
}

@Composable
internal fun SystemBarAppearance(darkBackground: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    if (!view.isInEditMode) LaunchedEffect(window, view, darkBackground) {
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkBackground
            isAppearanceLightNavigationBars = !darkBackground
        }
    }
}
