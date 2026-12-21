package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled

/**
 * 非弹层页面卡片与固定面板的玻璃分层策略：
 * - [REAL_GLASS]：适用于每屏仅 1–2 个的固定大面板/底部操作栏/悬浮横幅，直接走真玻璃实时模糊/折射；
 * - [LIGHTWEIGHT_GLASS]：适用于可滚列表内的常规分组卡片、详情信息卡、表单承托卡，使用零 `RenderNode`
 *   的深色烟熏提亮玻璃 + 磨砂颗粒 + 135° 定向高光描边，保证 60/120fps 顺滑滚动且三材质辨识度鲜明。
 */
enum class GlassPanelTier {
    REAL_GLASS,
    LIGHTWEIGHT_GLASS,
}

/**
 * 全仓统一的玻璃面板/分组卡片容器，替代零散的实色 `Card` 与静态 `.copy(alpha)` 假透明面板。
 */
@Composable
fun GlassPanelSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    tier: GlassPanelTier = GlassPanelTier.LIGHTWEIGHT_GLASS,
    role: GlassSurfaceRole = GlassSurfaceRole.FLOATING_PILL,
    useDynamicContent: Boolean = false,
    symmetricLens: Boolean = true,
    tonalFallbackColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    borderWhenFlat: Boolean = false,
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    passThroughTouch: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val material = LocalGlassMaterial.current
    val isDark = LocalAppDarkTheme.current
    val isWallpaperEnabled = LocalWallpaperEnabled.current
    val colors = MaterialTheme.colorScheme

    if (material == GlassMaterial.NONE) {
        val bgColor = if (isWallpaperEnabled) {
            if (isDark) {
                lerp(tonalFallbackColor, Color.White, 0.04f).copy(alpha = 0.78f)
            } else {
                tonalFallbackColor.copy(alpha = 0.84f)
            }
        } else {
            tonalFallbackColor
        }
        val border = if (borderWhenFlat || isWallpaperEnabled) {
            BorderStroke(
                width = 0.5.dp,
                color = if (isDark) {
                    Color.White.copy(alpha = if (isWallpaperEnabled) 0.14f else 0.08f)
                } else {
                    colors.outlineVariant.copy(alpha = if (isWallpaperEnabled) 0.45f else 0.30f)
                },
            )
        } else {
            null
        }
        if (passThroughTouch) {
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(bgColor, shape)
                    .then(if (border != null) Modifier.border(border, shape) else Modifier),
                content = content,
            )
        } else {
            Surface(
                modifier = modifier,
                shape = shape,
                color = bgColor,
                tonalElevation = if (isWallpaperEnabled) 0.dp else tonalElevation,
                shadowElevation = if (isWallpaperEnabled) 0.dp else shadowElevation,
                border = border,
            ) {
                Box(content = content)
            }
        }
        return
    }

    if (tier == GlassPanelTier.REAL_GLASS) {
        Box(
            modifier = modifier.glassChromeSurface(
                role = role,
                shape = shape,
                useDynamicContent = useDynamicContent,
                symmetricLens = symmetricLens,
                drawRim = true,
            ),
            content = content,
        )
        return
    }

    // LIGHTWEIGHT_GLASS：深色采用烟熏提亮玻璃，浅色采用通透冷白玻璃，三材质差异明确
    val liveParams = LocalGlassLiveParams.current
    val intensity by remember(liveParams) {
        derivedStateOf { liveParams.value.intensity }
    }
    val surfaceColor = colors.surface

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithContent {
                val factor = ((intensity - GlassPreferences.MIN_INTENSITY) /
                    (GlassPreferences.MAX_INTENSITY - GlassPreferences.MIN_INTENSITY)).coerceIn(0f, 1f)
                val outline = shape.createOutline(size, layoutDirection, this)

                val baseColor = if (isDark) {
                    val lift = when (material) {
                        GlassMaterial.LIQUID -> if (isWallpaperEnabled) 0.15f else 0.12f
                        GlassMaterial.MATTE -> if (isWallpaperEnabled) 0.14f else 0.11f
                        else -> if (isWallpaperEnabled) 0.12f else 0.09f
                    }
                    lerp(surfaceColor, Color.White, lift)
                } else {
                    val lift = when (material) {
                        GlassMaterial.LIQUID -> 0.48f
                        GlassMaterial.MATTE -> 0.34f
                        else -> 0.40f
                    }
                    lerp(tonalFallbackColor, Color.White, lift)
                }

                val bodyAlpha = when (material) {
                    GlassMaterial.LIQUID -> if (isDark) {
                        if (isWallpaperEnabled) lerpFloat(0.36f, 0.50f, factor) else lerpFloat(0.50f, 0.64f, factor)
                    } else {
                        if (isWallpaperEnabled) lerpFloat(0.52f, 0.66f, factor) else lerpFloat(0.68f, 0.80f, factor)
                    }
                    GlassMaterial.MATTE -> if (isDark) {
                        if (isWallpaperEnabled) lerpFloat(0.46f, 0.60f, factor) else lerpFloat(0.58f, 0.72f, factor)
                    } else {
                        if (isWallpaperEnabled) lerpFloat(0.60f, 0.74f, factor) else lerpFloat(0.74f, 0.84f, factor)
                    }
                    else -> if (isDark) {
                        if (isWallpaperEnabled) lerpFloat(0.42f, 0.56f, factor) else lerpFloat(0.54f, 0.68f, factor)
                    } else {
                        if (isWallpaperEnabled) lerpFloat(0.56f, 0.70f, factor) else lerpFloat(0.70f, 0.82f, factor)
                    }
                }

                val topTint = if (isDark) {
                    lerp(baseColor, Color.White, if (material == GlassMaterial.LIQUID) 0.10f else 0.05f)
                        .copy(alpha = (bodyAlpha + 0.04f).coerceIn(0f, 0.92f))
                } else {
                    lerp(baseColor, Color.White, 0.18f).copy(alpha = (bodyAlpha + 0.04f).coerceIn(0f, 0.94f))
                }
                val bottomTint = baseColor.copy(alpha = bodyAlpha)

                drawOutline(
                    outline = outline,
                    brush = Brush.verticalGradient(colors = listOf(topTint, bottomTint)),
                )

                if (material == GlassMaterial.MATTE) {
                    MatteNoiseCache.brush?.let { noiseBrush ->
                        drawOutline(
                            outline = outline,
                            brush = noiseBrush,
                            alpha = lerpFloat(0.032f, 0.055f, factor),
                        )
                    }
                }

                drawContent()

                val topRim = when (material) {
                    GlassMaterial.LIQUID -> Color.White.copy(alpha = if (isDark) lerpFloat(0.32f, 0.48f, factor) else lerpFloat(0.65f, 0.86f, factor))
                    GlassMaterial.MATTE -> Color.White.copy(alpha = if (isDark) lerpFloat(0.20f, 0.30f, factor) else lerpFloat(0.52f, 0.70f, factor))
                    else -> Color.White.copy(alpha = if (isDark) lerpFloat(0.24f, 0.36f, factor) else lerpFloat(0.58f, 0.78f, factor))
                }
                val bottomRim = when (material) {
                    GlassMaterial.LIQUID -> Color.White.copy(alpha = if (isDark) 0.14f else 0.24f)
                    else -> Color.Black.copy(alpha = if (isDark) 0.20f else 0.08f)
                }
                val outerEdge = if (isDark) {
                    Color.White.copy(alpha = if (material == GlassMaterial.LIQUID) 0.16f else 0.12f)
                } else {
                    Color.Black.copy(alpha = 0.08f)
                }
                drawGlassDirectionalRim(
                    shape = shape,
                    topHighlightColor = topRim,
                    bottomShadeColor = bottomRim,
                    borderWidth = if (material == GlassMaterial.MATTE) 1.dp else 0.8.dp,
                    outerEdgeColor = outerEdge,
                    outerEdgeWidth = 0.5.dp,
                )
            },
        content = content,
    )
}

/**
 * 面向全局壁纸与玻璃材质的 `OutlinedTextField` 配色辅助：
 * 为原本全透明的输入框提供柔和烟熏/浅雾容器底色与清晰边框，彻底解决深色壁纸上输入框隐身的问题。
 */
@Composable
fun glassOutlinedTextFieldColors(): TextFieldColors {
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val isWallpaper = LocalWallpaperEnabled.current
    val isDark = LocalAppDarkTheme.current
    val colors = MaterialTheme.colorScheme

    if (!isGlass && !isWallpaper) {
        return OutlinedTextFieldDefaults.colors()
    }

    val containerAlpha = if (isDark) 0.48f else 0.58f
    val unfocusedContainer = if (isDark) {
        lerp(colors.surfaceContainerHigh, Color.White, 0.04f).copy(alpha = containerAlpha)
    } else {
        lerp(colors.surface, Color.White, 0.30f).copy(alpha = containerAlpha)
    }
    val focusedContainer = if (isDark) {
        lerp(colors.surfaceContainerHigh, Color.White, 0.08f).copy(alpha = (containerAlpha + 0.12f).coerceAtMost(0.75f))
    } else {
        lerp(colors.surface, Color.White, 0.45f).copy(alpha = (containerAlpha + 0.14f).coerceAtMost(0.82f))
    }
    val unfocusedBorder = if (isDark) {
        Color.White.copy(alpha = 0.26f)
    } else {
        colors.outline.copy(alpha = 0.55f)
    }

    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = focusedContainer,
        unfocusedContainerColor = unfocusedContainer,
        disabledContainerColor = unfocusedContainer.copy(alpha = containerAlpha * 0.6f),
        unfocusedBorderColor = unfocusedBorder,
        focusedBorderColor = colors.primary,
    )
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)
