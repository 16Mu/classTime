package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.chrisbanes.haze.HazeTint

/**
 * 毛玻璃 / 磨砂玻璃（Haze 路径）的完整光学参数配方。
 */
@Immutable
data class GlassHazeRecipe(
    val blurRadius: Dp,
    val noiseFactor: Float,
    val tints: List<HazeTint>,
    val fallbackTint: HazeTint,
    val topHighlightColor: Color,
    val bottomShadeColor: Color,
    val outerEdgeColor: Color,
    val borderWidth: Dp,
    val outerEdgeWidth: Dp,
)

/**
 * 液态玻璃（Backdrop + AGSL 路径）的完整光学参数配方。
 */
@Immutable
data class GlassLiquidRecipe(
    val blurRadius: Dp,
    val vibrancySaturation: Float,
    val brightnessOffset: Float,
    val contrast: Float,
    val surfaceTintColor: Color,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val depthEffect: Boolean,
    val highlightWidth: Dp,
    val highlightBlurRadius: Dp,
    val highlightAlpha: Float,
    val highlightAngleDegrees: Float,
    val highlightFalloff: Float,
    val outerContrastColor: Color,
    val outerContrastWidth: Dp,
    val shadowRadius: Dp,
    val shadowOffsetY: Dp,
    val shadowAlpha: Float,
    val fallbackScrimColor: Color,
    val fallbackRimTopColor: Color,
    val fallbackRimBottomColor: Color,
)

/**
 * API 26–30 或低功耗降级时使用的高可读性半透明质感衬底配方（不透明度严格维持在 0.84–0.92）。
 */
@Immutable
data class GlassScrimFallbackRecipe(
    val containerColor: Color,
    val topRimColor: Color,
    val bottomRimColor: Color,
    val outerEdgeColor: Color,
    val borderWidth: Dp,
)

/**
 * 玻璃材质光学 Token 中心：
 * 统一管理 Light / Dark × 壁纸开 / 关 × 3 种玻璃材质（毛玻璃 / 磨砂玻璃 / 液态玻璃）
 * × 4 种界面角色（底栏 / 顶栏 / 悬浮胶囊 / 弹窗面板）的物理光学参数与降级参数。
 */
object GlassTokens {

    private fun intensityFactor(intensity: Float): Float {
        val clamped = intensity.coerceIn(GlassPreferences.MIN_INTENSITY, GlassPreferences.MAX_INTENSITY)
        return ((clamped - GlassPreferences.MIN_INTENSITY) /
            (GlassPreferences.MAX_INTENSITY - GlassPreferences.MIN_INTENSITY)).coerceIn(0f, 1f)
    }

    private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
        start + (stop - start) * fraction.coerceIn(0f, 1f)

    /**
     * 计算毛玻璃（[GlassMaterial.FROSTED]）与磨砂玻璃（[GlassMaterial.MATTE]）的 Haze 光学配方。
     */
    fun hazeRecipe(
        material: GlassMaterial,
        role: GlassSurfaceRole,
        intensity: Float,
        isDark: Boolean,
        isWallpaperEnabled: Boolean,
        surfaceColor: Color,
    ): GlassHazeRecipe {
        val factor = intensityFactor(intensity)
        return when (material) {
            GlassMaterial.MATTE -> matteRecipe(role, factor, isDark, isWallpaperEnabled, surfaceColor)
            else -> frostedRecipe(role, factor, isDark, isWallpaperEnabled, surfaceColor)
        }
    }

    private fun frostedRecipe(
        role: GlassSurfaceRole,
        factor: Float,
        isDark: Boolean,
        isWallpaperEnabled: Boolean,
        surfaceColor: Color,
    ): GlassHazeRecipe {
        val blurRange = when (role) {
            GlassSurfaceRole.TOP_APP_BAR -> 16.dp to 20.dp
            GlassSurfaceRole.FLOATING_PILL -> 17.dp to 22.dp
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 18.dp to 24.dp
            GlassSurfaceRole.DIALOG_PANEL -> 20.dp to 24.dp
        }
        val blurRadius = lerp(blurRange.first, blurRange.second, factor)

        val baseSurface = if (isDark) {
            lerp(surfaceColor, Color.Black, if (isWallpaperEnabled) 0.30f else 0.14f)
        } else {
            lerp(surfaceColor, Color.White, if (isWallpaperEnabled) 0.45f else 0.25f)
        }

        val roleAlphaBoost = when (role) {
            GlassSurfaceRole.DIALOG_PANEL -> 0.10f
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 0.04f
            GlassSurfaceRole.FLOATING_PILL -> 0.02f
            GlassSurfaceRole.TOP_APP_BAR -> 0.0f
        }
        val primaryAlpha = when {
            isDark && isWallpaperEnabled -> lerpFloat(0.54f, 0.66f, factor)
            isDark -> lerpFloat(0.62f, 0.74f, factor)
            isWallpaperEnabled -> lerpFloat(0.52f, 0.64f, factor)
            else -> lerpFloat(0.60f, 0.72f, factor)
        }.plus(roleAlphaBoost).coerceIn(0.45f, 0.84f)

        val vibrancySheenColor = if (isDark) {
            Color.White.copy(alpha = lerpFloat(0.05f, 0.09f, factor))
        } else {
            Color.White.copy(alpha = lerpFloat(0.14f, 0.22f, factor))
        }

        val fallback = scrimFallbackRecipe(
            material = GlassMaterial.FROSTED,
            role = role,
            intensity = GlassPreferences.MIN_INTENSITY + factor *
                (GlassPreferences.MAX_INTENSITY - GlassPreferences.MIN_INTENSITY),
            isDark = isDark,
            isWallpaperEnabled = isWallpaperEnabled,
            surfaceColor = surfaceColor,
        )

        val topHighlight = if (isDark) {
            Color.White.copy(alpha = lerpFloat(0.24f, 0.36f, factor))
        } else {
            Color.White.copy(alpha = lerpFloat(0.68f, 0.88f, factor))
        }
        val bottomShade = if (isDark) {
            Color.Black.copy(alpha = lerpFloat(0.28f, 0.42f, factor))
        } else {
            Color.Black.copy(alpha = lerpFloat(0.06f, 0.11f, factor))
        }
        val outerEdge = if (isDark) {
            Color.White.copy(alpha = 0.12f)
        } else {
            Color.Black.copy(alpha = 0.08f)
        }

        return GlassHazeRecipe(
            blurRadius = blurRadius,
            noiseFactor = 0f,
            tints = listOf(
                HazeTint(color = baseSurface.copy(alpha = primaryAlpha), blendMode = BlendMode.SrcOver),
                HazeTint(color = vibrancySheenColor, blendMode = BlendMode.Plus),
            ),
            fallbackTint = HazeTint(color = fallback.containerColor, blendMode = BlendMode.SrcOver),
            topHighlightColor = topHighlight,
            bottomShadeColor = bottomShade,
            outerEdgeColor = outerEdge,
            borderWidth = 0.75.dp,
            outerEdgeWidth = 0.5.dp,
        )
    }

    private fun matteRecipe(
        role: GlassSurfaceRole,
        factor: Float,
        isDark: Boolean,
        isWallpaperEnabled: Boolean,
        surfaceColor: Color,
    ): GlassHazeRecipe {
        val blurRange = when (role) {
            GlassSurfaceRole.TOP_APP_BAR -> 28.dp to 34.dp
            GlassSurfaceRole.FLOATING_PILL -> 29.dp to 36.dp
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 30.dp to 38.dp
            GlassSurfaceRole.DIALOG_PANEL -> 32.dp to 40.dp
        }
        val blurRadius = lerp(blurRange.first, blurRange.second, factor)
        val noiseFactor = lerpFloat(0.025f, 0.042f, factor)

        val stableSurface = if (isDark) {
            lerp(surfaceColor, Color.Black, if (isWallpaperEnabled) 0.24f else 0.10f)
        } else {
            lerp(surfaceColor, Color.White, if (isWallpaperEnabled) 0.34f else 0.18f)
        }

        val roleBoost = when (role) {
            GlassSurfaceRole.DIALOG_PANEL -> 0.08f
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 0.04f
            GlassSurfaceRole.FLOATING_PILL -> 0.02f
            GlassSurfaceRole.TOP_APP_BAR -> 0.0f
        }

        // Fluent Acrylic 双通道：Luminosity 稳定壁纸局部极亮/极暗尖峰，Color 融入主题暖色调。
        val luminosityAlpha = when {
            isDark && isWallpaperEnabled -> lerpFloat(0.56f, 0.68f, factor)
            isDark -> lerpFloat(0.60f, 0.72f, factor)
            isWallpaperEnabled -> lerpFloat(0.54f, 0.66f, factor)
            else -> lerpFloat(0.58f, 0.70f, factor)
        }.plus(roleBoost).coerceIn(0.48f, 0.84f)

        val colorBlendAlpha = when {
            isDark -> lerpFloat(0.32f, 0.44f, factor)
            else -> lerpFloat(0.28f, 0.40f, factor)
        }.coerceIn(0.22f, 0.52f)

        val fallback = scrimFallbackRecipe(
            material = GlassMaterial.MATTE,
            role = role,
            intensity = GlassPreferences.MIN_INTENSITY + factor *
                (GlassPreferences.MAX_INTENSITY - GlassPreferences.MIN_INTENSITY),
            isDark = isDark,
            isWallpaperEnabled = isWallpaperEnabled,
            surfaceColor = surfaceColor,
        )

        val topBevel = if (isDark) {
            Color.White.copy(alpha = lerpFloat(0.18f, 0.28f, factor))
        } else {
            Color.White.copy(alpha = lerpFloat(0.56f, 0.74f, factor))
        }
        val bottomBevel = if (isDark) {
            Color.Black.copy(alpha = lerpFloat(0.36f, 0.50f, factor))
        } else {
            Color.Black.copy(alpha = lerpFloat(0.10f, 0.16f, factor))
        }
        val outerEdge = if (isDark) {
            Color.White.copy(alpha = 0.10f)
        } else {
            Color.Black.copy(alpha = 0.09f)
        }

        return GlassHazeRecipe(
            blurRadius = blurRadius,
            noiseFactor = noiseFactor,
            tints = listOf(
                HazeTint(color = stableSurface.copy(alpha = luminosityAlpha), blendMode = BlendMode.Luminosity),
                HazeTint(color = stableSurface.copy(alpha = colorBlendAlpha), blendMode = BlendMode.Color),
            ),
            fallbackTint = HazeTint(color = fallback.containerColor, blendMode = BlendMode.SrcOver),
            topHighlightColor = topBevel,
            bottomShadeColor = bottomBevel,
            outerEdgeColor = outerEdge,
            borderWidth = 1.dp,
            outerEdgeWidth = 0.5.dp,
        )
    }

    /**
     * 计算液态玻璃（[GlassMaterial.LIQUID]）光学配方。
     */
    fun liquidRecipe(
        role: GlassSurfaceRole,
        intensity: Float,
        isDark: Boolean,
        isWallpaperEnabled: Boolean,
        surfaceColor: Color,
    ): GlassLiquidRecipe {
        val factor = intensityFactor(intensity)

        // iOS 26 晶莹通透：浅模糊 5–8dp
        val blurRange = when (role) {
            GlassSurfaceRole.TOP_APP_BAR -> 5.dp to 7.dp
            GlassSurfaceRole.FLOATING_PILL -> 5.dp to 7.5.dp
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 5.5.dp to 8.dp
            GlassSurfaceRole.DIALOG_PANEL -> 6.dp to 8.dp
        }
        val blurRadius = lerp(blurRange.first, blurRange.second, factor)

        val refractionRange = when (role) {
            GlassSurfaceRole.TOP_APP_BAR -> (6.dp to 10.dp) to (8.dp to 14.dp)
            GlassSurfaceRole.FLOATING_PILL -> (7.dp to 12.dp) to (10.dp to 18.dp)
            GlassSurfaceRole.BOTTOM_NAV_BAR -> (8.dp to 14.dp) to (12.dp to 22.dp)
            GlassSurfaceRole.DIALOG_PANEL -> (10.dp to 16.dp) to (14.dp to 24.dp)
        }
        val refractionHeight = lerp(refractionRange.first.first, refractionRange.first.second, factor)
        val refractionAmount = lerp(refractionRange.second.first, refractionRange.second.second, factor)

        // 深色模式亮度/对比度压制，确保浅色高光壁纸永不冲淡白色文字与图标
        val brightnessOffset = when {
            isDark && isWallpaperEnabled -> lerpFloat(-0.08f, -0.14f, factor)
            isDark -> lerpFloat(-0.03f, -0.06f, factor)
            isWallpaperEnabled -> lerpFloat(0.02f, 0.05f, factor)
            else -> lerpFloat(0.01f, 0.03f, factor)
        }
        val contrast = when {
            isDark && isWallpaperEnabled -> lerpFloat(0.94f, 0.88f, factor)
            isDark -> lerpFloat(0.98f, 0.94f, factor)
            isWallpaperEnabled -> lerpFloat(0.98f, 0.95f, factor)
            else -> 1.00f
        }
        val vibrancySaturation = lerpFloat(1.22f, 1.35f, factor)

        val roleSurfaceBoost = when (role) {
            GlassSurfaceRole.DIALOG_PANEL -> 0.14f
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 0.03f
            GlassSurfaceRole.FLOATING_PILL -> 0.02f
            GlassSurfaceRole.TOP_APP_BAR -> 0.0f
        }
        val surfaceTint = if (isDark) {
            val darkGlass = lerp(surfaceColor, Color.Black, if (isWallpaperEnabled) 0.48f else 0.28f)
            val alpha = (if (isWallpaperEnabled) lerpFloat(0.32f, 0.44f, factor) else lerpFloat(0.28f, 0.38f, factor))
                .plus(roleSurfaceBoost)
                .coerceIn(0.24f, 0.62f)
            darkGlass.copy(alpha = alpha)
        } else {
            val lightGlass = lerp(Color.White, surfaceColor, 0.25f)
            val alpha = (if (isWallpaperEnabled) lerpFloat(0.18f, 0.28f, factor) else lerpFloat(0.24f, 0.34f, factor))
                .plus(roleSurfaceBoost)
                .coerceIn(0.16f, 0.56f)
            lightGlass.copy(alpha = alpha)
        }

        val fallback = scrimFallbackRecipe(
            material = GlassMaterial.LIQUID,
            role = role,
            intensity = intensity,
            isDark = isDark,
            isWallpaperEnabled = isWallpaperEnabled,
            surfaceColor = surfaceColor,
        )

        val shadowRadius = when (role) {
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 16.dp
            GlassSurfaceRole.FLOATING_PILL -> 12.dp
            GlassSurfaceRole.DIALOG_PANEL -> 22.dp
            GlassSurfaceRole.TOP_APP_BAR -> 0.dp
        }
        val shadowOffsetY = when (role) {
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 5.dp
            GlassSurfaceRole.FLOATING_PILL -> 3.dp
            GlassSurfaceRole.DIALOG_PANEL -> 8.dp
            GlassSurfaceRole.TOP_APP_BAR -> 0.dp
        }
        val shadowAlpha = when (role) {
            GlassSurfaceRole.TOP_APP_BAR -> 0f
            else -> if (isDark) 0.34f else 0.14f
        }

        return GlassLiquidRecipe(
            blurRadius = blurRadius,
            vibrancySaturation = vibrancySaturation,
            brightnessOffset = brightnessOffset,
            contrast = contrast,
            surfaceTintColor = surfaceTint,
            refractionHeight = refractionHeight,
            refractionAmount = refractionAmount,
            depthEffect = role == GlassSurfaceRole.BOTTOM_NAV_BAR || role == GlassSurfaceRole.FLOATING_PILL,
            highlightWidth = 0.85.dp,
            highlightBlurRadius = 0.45.dp,
            highlightAlpha = if (isDark) lerpFloat(0.44f, 0.66f, factor) else lerpFloat(0.62f, 0.86f, factor),
            highlightAngleDegrees = 45f,
            highlightFalloff = 1.15f,
            outerContrastColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
            outerContrastWidth = 0.7.dp,
            shadowRadius = shadowRadius,
            shadowOffsetY = shadowOffsetY,
            shadowAlpha = shadowAlpha,
            fallbackScrimColor = fallback.containerColor,
            fallbackRimTopColor = fallback.topRimColor,
            fallbackRimBottomColor = fallback.bottomRimColor,
        )
    }

    /**
     * API 26–30 或低功耗/动画关闭降级时的高质感衬底配方：
     * 保证不透明度处于 0.84–0.92 之间，配合 135° 定向高光边，杜绝低对比度糊灰盒。
     */
    fun scrimFallbackRecipe(
        material: GlassMaterial,
        role: GlassSurfaceRole,
        intensity: Float,
        isDark: Boolean,
        isWallpaperEnabled: Boolean,
        surfaceColor: Color,
    ): GlassScrimFallbackRecipe {
        val factor = intensityFactor(intensity)
        val baseOpacity = when (role) {
            GlassSurfaceRole.DIALOG_PANEL -> 0.90f
            GlassSurfaceRole.BOTTOM_NAV_BAR -> 0.87f
            GlassSurfaceRole.FLOATING_PILL -> 0.86f
            GlassSurfaceRole.TOP_APP_BAR -> 0.86f
        }
        val materialDelta = when (material) {
            GlassMaterial.MATTE -> 0.02f
            GlassMaterial.FROSTED -> 0.0f
            GlassMaterial.LIQUID -> -0.01f
            GlassMaterial.NONE -> 0.02f
        }
        val wallpaperDelta = if (isWallpaperEnabled) 0.01f else 0.0f
        // 收敛至 0.844f..0.917f，确保经 Compose 8-bit sRGB Color 量化后 alpha 仍严格落在 0.84f..0.92f（215..234 / 255）
        val opacity = (baseOpacity + materialDelta + wallpaperDelta + lerpFloat(-0.01f, 0.02f, factor))
            .coerceIn(0.844f, 0.917f)

        val tintedSurface = if (isDark) {
            lerp(surfaceColor, Color.Black, 0.16f)
        } else {
            lerp(surfaceColor, Color.White, 0.28f)
        }

        val topRim = if (isDark) {
            Color.White.copy(alpha = 0.24f)
        } else {
            Color.White.copy(alpha = 0.78f)
        }
        val bottomRim = if (isDark) {
            Color.Black.copy(alpha = 0.34f)
        } else {
            Color.Black.copy(alpha = 0.10f)
        }
        val outerEdge = if (isDark) {
            Color.White.copy(alpha = 0.12f)
        } else {
            Color.Black.copy(alpha = 0.09f)
        }

        return GlassScrimFallbackRecipe(
            containerColor = tintedSurface.copy(alpha = opacity),
            topRimColor = topRim,
            bottomRimColor = bottomRim,
            outerEdgeColor = outerEdge,
            borderWidth = if (material == GlassMaterial.MATTE) 1.dp else 0.75.dp,
        )
    }
}
