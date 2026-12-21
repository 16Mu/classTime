package com.wind.ggbond.classtime.ui.theme.glass

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect

/**
 * 界面装饰容器的玻璃角色分类。
 */
enum class GlassSurfaceRole {
    BOTTOM_NAV_BAR,
    TOP_APP_BAR,
    FLOATING_PILL,
    DIALOG_PANEL,
}

/**
 * 统一的装饰栏/浮层玻璃材质修饰符：
 * - [GlassMaterial.NONE]：直接返回原 Modifier（零开销）。
 * - 结构上仅订阅 [LocalGlassMaterial]；连续强度参数通过 [LocalGlassLiveParams] 在
 *   `ObserverModifierNode` / `DrawScope` 阶段延迟读取，实现强度滑块拖动时 **0 根级重组**。
 * - Haze 路径严格设置 `inputScale = HazeInputScale.Auto`、`progressive = null`、
 *   `backgroundColor = surface`，且永不在 API < 31 强制 `blurEnabled = true`。
 * - Liquid 路径对 `Modifier.drawBackdrop(...)` 进行 `remember(...)` 缓存，彻底规避
 *   `Kyant0/backdrop:1.0.6` 中 `ShapeProvider` 缺失 `equals()` 导致的父级重组重建 RenderEffect；
 *   仅在 `symmetricLens == true && capability == FULL_LIQUID_AGSL` 时调用 `lens(...)`，
 *   常驻装饰栏绝不开启 `chromaticAberration = true`。
 */
@Composable
fun Modifier.glassChromeSurface(
    role: GlassSurfaceRole,
    shape: Shape,
    host: GlassBackdropHost? = LocalGlassBackdropHost.current,
    isDark: Boolean = LocalAppDarkTheme.current,
    isWallpaperEnabled: Boolean = LocalWallpaperEnabled.current,
    useDynamicContent: Boolean = false,
    symmetricLens: Boolean = true,
    drawRim: Boolean = true,
    useOverlayBackdrop: Boolean = false,
): Modifier {
    val material = LocalGlassMaterial.current
    if (material == GlassMaterial.NONE) return this

    val liveParamsState = LocalGlassLiveParams.current
    val reduceOnLowPower by remember(liveParamsState) {
        derivedStateOf { liveParamsState.value.reduceEffectsOnLowPower }
    }
    val capability = rememberGlassCapability(reduceOnLowPower)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val hazeEdgeFillColor = if (isDark) {
        androidx.compose.ui.graphics.lerp(surfaceColor, Color.White, 0.08f)
    } else {
        surfaceColor
    }

    return when (material) {
        GlassMaterial.NONE -> this

        GlassMaterial.FROSTED,
        GlassMaterial.MATTE,
        -> {
            if (host == null || capability == GlassCapabilityLevel.SCRIM_FALLBACK) {
                this.glassScrimFallbackModifier(
                    material = material,
                    role = role,
                    shape = shape,
                    liveParamsState = liveParamsState,
                    isDark = isDark,
                    isWallpaperEnabled = isWallpaperEnabled,
                    surfaceColor = surfaceColor,
                    drawRim = drawRim,
                )
            } else {
                val targetHazeState = host.hazeStateFor(
                    useDynamicContent = useDynamicContent,
                    useOverlayBackdrop = useOverlayBackdrop,
                )
                val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                this
                    .clip(shape)
                    .hazeEffect(state = targetHazeState) {
                        val currentPrefs = liveParamsState.value
                        val recipe = GlassTokens.hazeRecipe(
                            material = material,
                            role = role,
                            intensity = currentPrefs.intensity,
                            isDark = isDark,
                            isWallpaperEnabled = isWallpaperEnabled,
                            surfaceColor = surfaceColor,
                        )
                        style = HazeStyle(
                            backgroundColor = hazeEdgeFillColor,
                            tints = recipe.tints,
                            blurRadius = recipe.blurRadius,
                            noiseFactor = recipe.noiseFactor,
                            fallbackTint = recipe.fallbackTint,
                        )
                        backgroundColor = hazeEdgeFillColor
                        inputScale = HazeInputScale.Auto
                        progressive = null
                        blurEnabled = blurSupported
                    }
                    .then(
                        if (!drawRim) {
                            Modifier
                        } else {
                            Modifier.drawWithContent {
                                drawContent()
                                val recipe = GlassTokens.hazeRecipe(
                                    material = material,
                                    role = role,
                                    intensity = liveParamsState.value.intensity,
                                    isDark = isDark,
                                    isWallpaperEnabled = isWallpaperEnabled,
                                    surfaceColor = surfaceColor,
                                )
                                if (role == GlassSurfaceRole.TOP_APP_BAR) {
                                    drawGlassBottomHairline(
                                        specularColor = recipe.topHighlightColor,
                                        dividerColor = recipe.outerEdgeColor,
                                    )
                                } else {
                                    drawGlassDirectionalRim(
                                        shape = shape,
                                        topHighlightColor = recipe.topHighlightColor,
                                        bottomShadeColor = recipe.bottomShadeColor,
                                        borderWidth = recipe.borderWidth,
                                        outerEdgeColor = recipe.outerEdgeColor,
                                        outerEdgeWidth = recipe.outerEdgeWidth,
                                    )
                                }
                            }
                        }
                    )
            }
        }

        GlassMaterial.LIQUID -> {
            if (host == null || capability == GlassCapabilityLevel.SCRIM_FALLBACK) {
                this.glassScrimFallbackModifier(
                    material = GlassMaterial.LIQUID,
                    role = role,
                    shape = shape,
                    liveParamsState = liveParamsState,
                    isDark = isDark,
                    isWallpaperEnabled = isWallpaperEnabled,
                    surfaceColor = surfaceColor,
                    drawRim = drawRim,
                )
            } else {
                val backdrop = host.liquidBackdropFor(
                    useDynamicContent = useDynamicContent,
                    useOverlayBackdrop = useOverlayBackdrop,
                )
                val enableAgslLensAndHighlight =
                    symmetricLens && capability == GlassCapabilityLevel.FULL_LIQUID_AGSL
                val cachedLiquidModifier = remember(
                    backdrop,
                    shape,
                    role,
                    isDark,
                    isWallpaperEnabled,
                    surfaceColor,
                    enableAgslLensAndHighlight,
                    drawRim,
                    liveParamsState,
                ) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { shape },
                        effects = {
                            val recipe = GlassTokens.liquidRecipe(
                                role = role,
                                intensity = liveParamsState.value.intensity,
                                isDark = isDark,
                                isWallpaperEnabled = isWallpaperEnabled,
                                surfaceColor = surfaceColor,
                            )
                            // 关键顺序：先执行 blur（此时 renderEffect == null，使用原生 TileMode.Clamp 且不扩展越界 padding，
                            // 彻底根治 y=0 贴顶状态栏采样层外透明黑导致的顶部发黑带），再应用 colorControls 与 AGSL lens。
                            val blurPx = recipe.blurRadius.toPx()
                            if (blurPx > 0f) {
                                blur(blurPx)
                            }
                            colorControls(
                                brightness = recipe.brightnessOffset,
                                contrast = recipe.contrast,
                                saturation = recipe.vibrancySaturation,
                            )
                            if (enableAgslLensAndHighlight) {
                                lens(
                                    refractionHeight = recipe.refractionHeight.toPx(),
                                    refractionAmount = recipe.refractionAmount.toPx(),
                                    depthEffect = recipe.depthEffect,
                                    chromaticAberration = false,
                                )
                            }
                        },
                        highlight = if (enableAgslLensAndHighlight) {
                            {
                                val recipe = GlassTokens.liquidRecipe(
                                    role = role,
                                    intensity = liveParamsState.value.intensity,
                                    isDark = isDark,
                                    isWallpaperEnabled = isWallpaperEnabled,
                                    surfaceColor = surfaceColor,
                                )
                                Highlight(
                                    width = recipe.highlightWidth,
                                    blurRadius = recipe.highlightBlurRadius,
                                    alpha = recipe.highlightAlpha,
                                    style = HighlightStyle.Default(
                                        color = Color.White.copy(alpha = if (isDark) 0.58f else 0.72f),
                                        angle = recipe.highlightAngleDegrees,
                                        falloff = recipe.highlightFalloff,
                                    ),
                                )
                            }
                        } else {
                            null
                        },
                        shadow = if (role != GlassSurfaceRole.TOP_APP_BAR) {
                            {
                                val recipe = GlassTokens.liquidRecipe(
                                    role = role,
                                    intensity = liveParamsState.value.intensity,
                                    isDark = isDark,
                                    isWallpaperEnabled = isWallpaperEnabled,
                                    surfaceColor = surfaceColor,
                                )
                                Shadow(
                                    radius = recipe.shadowRadius,
                                    offset = DpOffset(0.dp, recipe.shadowOffsetY),
                                    color = Color.Black.copy(alpha = recipe.shadowAlpha),
                                )
                            }
                        } else {
                            null
                        },
                        onDrawSurface = {
                            val recipe = GlassTokens.liquidRecipe(
                                role = role,
                                intensity = liveParamsState.value.intensity,
                                isDark = isDark,
                                isWallpaperEnabled = isWallpaperEnabled,
                                surfaceColor = surfaceColor,
                            )
                            val outline = shape.createOutline(size, layoutDirection, this)
                            drawOutline(outline = outline, color = recipe.surfaceTintColor)
                            if (role == GlassSurfaceRole.TOP_APP_BAR && isDark) {
                                // 深色液态顶栏叠加极柔顶部玻璃光泽渐变，与状态栏浑然一体且摆脱扁平暗条感
                                drawOutline(
                                    outline = outline,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.06f),
                                            Color.White.copy(alpha = 0.02f),
                                            Color.Transparent,
                                        ),
                                    ),
                                )
                            }
                        },
                        onDrawFront = {
                            if (!drawRim) return@drawBackdrop
                            val recipe = GlassTokens.liquidRecipe(
                                role = role,
                                intensity = liveParamsState.value.intensity,
                                isDark = isDark,
                                isWallpaperEnabled = isWallpaperEnabled,
                                surfaceColor = surfaceColor,
                            )
                            if (role == GlassSurfaceRole.TOP_APP_BAR) {
                                drawGlassBottomHairline(
                                    specularColor = recipe.fallbackRimTopColor,
                                    dividerColor = recipe.outerContrastColor,
                                )
                            } else if (enableAgslLensAndHighlight) {
                                // AGSL 45° 高光已由 HighlightNode 绘制，此处仅叠 0.7dp 外轮廓对比细线
                                drawGlassOuterEdge(
                                    shape = shape,
                                    edgeColor = recipe.outerContrastColor,
                                    edgeWidth = recipe.outerContrastWidth,
                                )
                            } else {
                                // API 31–32 或非对称圆角容器：绘制精调 135° 定向高光边 + 0.7dp 外轮廓线
                                drawGlassDirectionalRim(
                                    shape = shape,
                                    topHighlightColor = recipe.fallbackRimTopColor,
                                    bottomShadeColor = recipe.fallbackRimBottomColor,
                                    borderWidth = 0.85.dp,
                                    outerEdgeColor = recipe.outerContrastColor,
                                    outerEdgeWidth = recipe.outerContrastWidth,
                                )
                            }
                        },
                    )
                }
                this.then(cachedLiquidModifier)
            }
        }
    }
}

private fun Modifier.glassScrimFallbackModifier(
    material: GlassMaterial,
    role: GlassSurfaceRole,
    shape: Shape,
    liveParamsState: GlassLiveParamsState,
    isDark: Boolean,
    isWallpaperEnabled: Boolean,
    surfaceColor: Color,
    drawRim: Boolean = true,
): Modifier = this
    .clip(shape)
    .drawWithContent {
        val fallback = GlassTokens.scrimFallbackRecipe(
            material = material,
            role = role,
            intensity = liveParamsState.value.intensity,
            isDark = isDark,
            isWallpaperEnabled = isWallpaperEnabled,
            surfaceColor = surfaceColor,
        )
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline = outline, color = fallback.containerColor)
        drawContent()
        if (drawRim) {
            if (role == GlassSurfaceRole.TOP_APP_BAR) {
                drawGlassBottomHairline(
                    specularColor = fallback.topRimColor,
                    dividerColor = fallback.outerEdgeColor,
                )
            } else {
                drawGlassDirectionalRim(
                    shape = shape,
                    topHighlightColor = fallback.topRimColor,
                    bottomShadeColor = fallback.bottomRimColor,
                    borderWidth = fallback.borderWidth,
                    outerEdgeColor = fallback.outerEdgeColor,
                    outerEdgeWidth = 0.5.dp,
                )
            }
        }
    }

internal fun DrawScope.drawGlassBottomHairline(
    specularColor: Color,
    dividerColor: Color,
) {
    val linePx = 0.75.dp.toPx()
    if (size.width <= 0f || size.height <= linePx * 2f) return
    val dividerY = size.height - linePx * 0.5f
    drawLine(
        color = dividerColor,
        start = Offset(0f, dividerY),
        end = Offset(size.width, dividerY),
        strokeWidth = linePx,
    )
    val specularY = size.height - linePx * 1.5f
    if (specularY > 0f && specularColor.alpha > 0f) {
        drawLine(
            color = specularColor.copy(alpha = specularColor.alpha * 0.45f),
            start = Offset(0f, specularY),
            end = Offset(size.width, specularY),
            strokeWidth = 0.5.dp.toPx(),
        )
    }
}

internal fun DrawScope.drawGlassDirectionalRim(
    shape: Shape,
    topHighlightColor: Color,
    bottomShadeColor: Color,
    borderWidth: Dp,
    outerEdgeColor: Color,
    outerEdgeWidth: Dp,
) {
    val borderPx = borderWidth.toPx()
    if (borderPx > 0f && size.width > borderPx * 2f && size.height > borderPx * 2f) {
        val halfBorder = borderPx * 0.5f
        inset(horizontal = halfBorder, vertical = halfBorder) {
            val innerOutline = shape.createOutline(size, layoutDirection, this)
            val directionalBrush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to topHighlightColor,
                    0.46f to topHighlightColor.copy(alpha = topHighlightColor.alpha * 0.18f),
                    1.0f to bottomShadeColor,
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            drawOutline(
                outline = innerOutline,
                brush = directionalBrush,
                style = Stroke(width = borderPx),
            )
        }
    }
    drawGlassOuterEdge(shape = shape, edgeColor = outerEdgeColor, edgeWidth = outerEdgeWidth)
}

internal fun DrawScope.drawGlassOuterEdge(
    shape: Shape,
    edgeColor: Color,
    edgeWidth: Dp,
) {
    val edgePx = edgeWidth.toPx()
    if (edgePx <= 0f || edgeColor.alpha <= 0f) return
    if (size.width <= edgePx * 2f || size.height <= edgePx * 2f) return
    val halfEdge = edgePx * 0.5f
    inset(horizontal = halfEdge, vertical = halfEdge) {
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(
            outline = outline,
            color = edgeColor,
            style = Stroke(width = edgePx),
        )
    }
}
