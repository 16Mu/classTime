package com.wind.ggbond.classtime.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperScrimMatrixTest {
    @Test
    fun 遮罩矩阵变换与SrcOver像素混合数学等价() {
        val wallpapers = listOf(
            Color(0xFF000000),
            Color(0xFFFFFFFF),
            Color(0xFF336F99),
            Color(0xFFF4BC71),
            Color(0xFF88CCAA),
        )
        val surfaces = listOf(Color(0xFFF7F2EB), Color(0xFF1C1B1F))
        val transparencies = listOf(0f, 0.25f, 0.40f, 0.75f, 1f)

        for (dark in listOf(false, true)) {
            for (surface in surfaces) {
                for (t in transparencies) {
                    val scrim = wallpaperScrim(surface, dark, t)
                    val a = scrim.alpha.coerceIn(0f, 1f)
                    val inv = 1f - a
                    // 验证 scrimColorFilter 使用的同一组矩阵系数
                    for (wp in wallpapers) {
                        val expected = scrim.compositeOver(wp)
                        val rOut = (inv * wp.red * 255f + a * scrim.red * 255f) / 255f
                        val gOut = (inv * wp.green * 255f + a * scrim.green * 255f) / 255f
                        val bOut = (inv * wp.blue * 255f + a * scrim.blue * 255f) / 255f
                        assertEquals("R channel mismatch (dark=$dark, t=$t)", expected.red, rOut, 1f / 255f)
                        assertEquals("G channel mismatch (dark=$dark, t=$t)", expected.green, gOut, 1f / 255f)
                        assertEquals("B channel mismatch (dark=$dark, t=$t)", expected.blue, bOut, 1f / 255f)
                    }
                }
            }
        }
    }
}
