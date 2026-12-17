package com.wind.ggbond.classtime.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.ktx.toDynamicScheme
import com.materialkolor.palettes.TonalPalette

/** 界面与课程共享一套 HCT 色系；明度承担层次，色相关系承担课程区分。 */
internal class SeedTheme(seedColor: Int) {
    private val seed = Color(seedColor or (0xFF shl 24))
    private val style = PaletteStyle.TonalSpot
    private val palettes = seed.toDynamicScheme(isDark = false, style = style)

    val light: ColorScheme by lazy { colorScheme(false) }
    val dark: ColorScheme by lazy { colorScheme(true) }

    private fun colorScheme(dark: Boolean): ColorScheme = dynamicColorScheme(
        seedColor = seed, isDark = dark, isAmoled = false, style = style,
    )

    // 先用主色、辅助色，再扩展相邻和互补色。所有色阶仍使用相同的感知色度。
    private val courseFamilies by lazy {
        val primary = palettes.primaryPalette
        listOf(primary, palettes.tertiaryPalette, palettes.secondaryPalette) +
            listOf(-60.0, 180.0, 120.0, 240.0, 30.0, -30.0, 90.0, -90.0, 150.0, -150.0).map {
                TonalPalette.fromHueAndChroma((primary.hue + it + 360.0) % 360.0, primary.chroma)
            }
    }

    val courseCandidates: List<Int> by lazy {
        listOf(80, 65, 90, 50, 72, 58, 85).flatMap { tone ->
            courseFamilies.map { it.tone(tone) and 0xFFFFFF }
        }.distinct()
    }

    fun additionalCourseColor(index: Int): Int {
        val family = courseFamilies[index % courseFamilies.size]
        val tone = 35 + (index / courseFamilies.size) % 60
        return family.tone(tone) and 0xFFFFFF
    }
}
