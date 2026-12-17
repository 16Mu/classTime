package com.wind.ggbond.classtime.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.wind.ggbond.classtime.data.local.entity.Course
import org.junit.Assert.*
import org.junit.Test

class SeedThemeTest {
    private val seeds = listOf(0x000000, 0xFFFFFF, 0x808080, 0xFFF000, 0x00FFFF, 0xFF0000,
        0x0058BC, 0x10B981, 0x8B5CF6, 0xD4A574).map { it or (0xFF shl 24) }

    @Test fun `极端基础色在明暗主题中均保持正文对比度`() {
        seeds.forEach { seed ->
            val palette = SeedTheme(seed)
            listOf(palette.light, palette.dark).forEach { scheme ->
                listOf(scheme.primary to scheme.onPrimary,
                    scheme.primaryContainer to scheme.onPrimaryContainer,
                    scheme.secondary to scheme.onSecondary,
                    scheme.tertiary to scheme.onTertiary,
                    scheme.background to scheme.onBackground,
                    scheme.surface to scheme.onSurface,
                    scheme.surfaceVariant to scheme.onSurfaceVariant,
                    scheme.surfaceContainerHighest to scheme.onSurface,
                    scheme.error to scheme.onError).forEach { (background, foreground) ->
                    assertTrue("基础色 $seed 的前景对比不足", contrast(background, foreground) >= 4.5f)
                }
            }
        }
    }

    @Test fun `典型课表生成可区分的课程色并与遍历顺序无关`() {
        val courses = (1..20).map { Course(courseName = "课程%02d".format(it), dayOfWeek = 1, startSection = 1) }
        seeds.forEach { seed ->
            val theme = WallpaperCourseTheme(seed, emptyMap(), true)
            val result = WallpaperCoursePalette.colors(courses, theme)
            assertEquals(20, result.values.toSet().size)
            assertEquals(result, WallpaperCoursePalette.colors(courses.reversed() + courses.first(), theme))
            val colors = result.values.toList()
            colors.forEachIndexed { index, value ->
                val color = Color(0xFF000000 or value.removePrefix("#").toLong(16))
                assertTrue(contrast(color, contentColorForBackground(color)) >= 4.5f)
                colors.drop(index + 1).forEach { other ->
                    assertFalse("基础色 $seed 的 $value 与 $other 太接近，整套应用会失败",
                        WallpaperCoursePalette.tooClose(value, other))
                }
            }
        }
    }

    @Test fun `基础色更改同步改变界面和课程色且保留手动颜色`() {
        val courses = listOf(Course(courseName = "数学", dayOfWeek = 1, startSection = 1),
            Course(courseName = "英语", dayOfWeek = 2, startSection = 1))
        val manual = mapOf("英语" to "#AABBCC")
        val first = WallpaperCoursePalette.colors(courses, WallpaperCourseTheme(seeds[6], manual, true))
        val second = WallpaperCoursePalette.colors(courses, WallpaperCourseTheme(seeds[8], manual, true))
        assertNotEquals(SeedTheme(seeds[6]).light.primary, SeedTheme(seeds[8]).light.primary)
        assertNotEquals(first["数学"], second["数学"])
        assertEquals("#AABBCC", second["英语"])
    }

    @Test fun `周课表独立使用经典色并保留指定颜色和壁纸配色`() {
        val rows = (1..7).map { Course(courseName = "课程$it", dayOfWeek = it, startSection = 1) }
        val theme = WallpaperLibrary().courseTheme(1)
        val grid = WallpaperCoursePalette.gridColors(rows, theme)
        assertEquals(listOf("#5B9BD5", "#F5A864", "#6FBE6E", "#9B7BD7", "#F57C82", "#52B3D9", "#FFD666"), grid.values.toList())
        assertEquals(grid, WallpaperCoursePalette.gridColors(rows.reversed() + rows.first(), theme))
        assertNotEquals(grid, WallpaperCoursePalette.colors(rows, theme))
        val explicit = listOf(rows[0].copy(color = "#FFD666"), rows[1].copy(importedColor = "#F5A864"), rows[2])
        val manual = theme.copy(manualColors = mapOf("课程3" to "#420088"))
        assertEquals(mapOf("课程1" to "#FFD666", "课程2" to "#F5A864", "课程3" to "#420088"),
            WallpaperCoursePalette.gridColors(explicit, manual))
        val wallpaper = manual.copy(fromWallpaper = true)
        assertEquals(WallpaperCoursePalette.colors(explicit, wallpaper), WallpaperCoursePalette.gridColors(explicit, wallpaper))
    }

    private fun contrast(first: Color, second: Color): Float =
        (maxOf(first.luminance(), second.luminance()) + .05f) /
            (minOf(first.luminance(), second.luminance()) + .05f)
}
