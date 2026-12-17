package com.wind.ggbond.classtime.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBarAppearanceTest {
    @Test fun `没有可见壁纸时系统栏跟随应用主题`() {
        assertFalse(systemBarDarkBackground(false, Color.White, null))
        assertTrue(systemBarDarkBackground(true, Color.Black, null))
    }

    @Test fun `不透明遮罩按明暗主题提供系统栏对比`() {
        val wallpaper = BackgroundScheme(uri = "test", seedColor = 0xFF000000.toInt(),
            lightScrimTransparency = 0f, darkScrimTransparency = 0f)
        assertFalse(systemBarDarkBackground(false, Color.White, wallpaper))
        assertTrue(systemBarDarkBackground(true, Color.Black, wallpaper.copy(seedColor = 0xFFFFFFFF.toInt())))
    }

    @Test fun `透明壁纸按实际底色选择系统图标而不是固定跟随主题`() {
        val darkWallpaper = BackgroundScheme(uri = "dark", seedColor = 0xFF000000.toInt(),
            lightScrimTransparency = 1f)
        val lightWallpaper = BackgroundScheme(uri = "light", seedColor = 0xFFFFFFFF.toInt(),
            darkScrimTransparency = 1f)
        assertTrue(systemBarDarkBackground(false, Color.White, darkWallpaper))
        assertFalse(systemBarDarkBackground(true, Color.Black, lightWallpaper))
    }
}
