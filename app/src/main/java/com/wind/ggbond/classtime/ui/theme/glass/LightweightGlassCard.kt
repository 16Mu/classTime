package com.wind.ggbond.classtime.ui.theme.glass

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * 轻量玻璃课程卡片绘制规格：
 * 全量使用不可变基础值，避免卡片网格滚动期间触发多余重组。
 */
@Immutable
data class GlassCardSpec(
    val material: GlassMaterial = GlassMaterial.NONE,
    val intensity: Float = GlassPreferences.DEFAULT_INTENSITY,
    val baseColor: Color,
    val cornerRadius: Dp = 8.dp,
    val isDark: Boolean = false,
    val isWallpaperEnabled: Boolean = false,
    /** 与 `CourseCardStyle.outline` 对齐：0 = 无边框，1 = 实线，2 = 虚线。 */
    val outlineStyle: Int = 0,
    val outlineColor: Color = Color.Unspecified,
    val ongoingBorderColor: Color? = null,
    val borderWidth: Dp = 2.dp,
)

/**
 * 确定性单例磨砂颗粒缓存：
 * 使用固定种子 LCG 生成 64×64（16KB，常驻 L1/L2 缓存）单色细颗粒位图与 `BitmapShader`，
 * 所有课程卡片共享同一张纹理，零逐卡分配且截图测试 100% 可复现。
 */
object MatteNoiseCache {
    internal const val TILE_SIZE: Int = 64
    private const val LCG_SEED: Long = 0x5EED1234L
    private const val LCG_MULTIPLIER: Long = 1664525L
    private const val LCG_INCREMENT: Long = 1013904223L

    internal fun generateNoisePixels(size: Int = TILE_SIZE): IntArray {
        val pixels = IntArray(size * size)
        var state = LCG_SEED
        for (i in pixels.indices) {
            state = (state * LCG_MULTIPLIER + LCG_INCREMENT) and 0xFFFF_FFFFL
            val sample = ((state ushr 16) and 0xFFL).toInt()
            // 约 40% 亮微粒、40% 暗微粒、20% 透明空隙，在任意课程卡片底色上保持细腻均衡的磨砂肌理
            pixels[i] = when {
                sample < 102 -> {
                    val alpha = 14 + (sample * 28 / 102)
                    (alpha shl 24) or 0x00FF_FFFF
                }
                sample < 204 -> {
                    val alpha = 12 + ((sample - 102) * 26 / 102)
                    (alpha shl 24)
                }
                else -> 0
            }
        }
        return pixels
    }

    private val cachedBrush: ShaderBrush? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        runCatching {
            val bitmap = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
                ?: return@runCatching null
            val pixels = generateNoisePixels(TILE_SIZE)
            bitmap.setPixels(pixels, 0, TILE_SIZE, 0, 0, TILE_SIZE, TILE_SIZE)
            val shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            ShaderBrush(shader)
        }.getOrNull()
    }

    val brush: ShaderBrush?
        get() = cachedBrush
}

/**
 * 面向高频课表网格的零开销轻量玻璃卡片修饰符：
 * - 单一 `Modifier.drawWithCache` 通道完成全部绘制；
 * - **0 `RenderNode`、0 `.clip()`、0 `saveLayer`、0 `onGloballyPositioned`、0 逐帧对象分配**；
 * - 当 `spec.material == GlassMaterial.NONE` 时，仅执行平铺 `drawRoundRect` 与可选轮廓/正在上课边框，
 *   与原生渲染保持 100% 像素一致。
 */
fun Modifier.lightweightGlassCard(spec: GlassCardSpec): Modifier = this.drawWithCache {
    val maxRadius = min(size.width, size.height) * 0.5f
    val radiusPx = spec.cornerRadius.toPx().coerceIn(0f, maxRadius)
    val corner = CornerRadius(radiusPx, radiusPx)

    val borderWidthPx = spec.borderWidth.toPx().coerceAtLeast(0f)
    val halfBorderPx = borderWidthPx * 0.5f
    val borderTopLeft = Offset(halfBorderPx, halfBorderPx)
    val borderSize = Size(
        width = (size.width - borderWidthPx).coerceAtLeast(0f),
        height = (size.height - borderWidthPx).coerceAtLeast(0f),
    )
    val borderCorner = CornerRadius((radiusPx - halfBorderPx).coerceAtLeast(0f))

    val drawOutlineBorder = spec.outlineStyle != 0 &&
        spec.outlineColor.isSpecified &&
        borderWidthPx > 0f &&
        borderSize.width > 0f &&
        borderSize.height > 0f
    val outlineStroke = if (drawOutlineBorder) {
        val dash = if (spec.outlineStyle == 2) {
            PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))
        } else {
            null
        }
        Stroke(width = borderWidthPx, pathEffect = dash)
    } else {
        null
    }

    val ongoingColor = spec.ongoingBorderColor
    val drawOngoingBorder = ongoingColor != null &&
        borderWidthPx > 0f &&
        borderSize.width > 0f &&
        borderSize.height > 0f
    val ongoingStroke = if (drawOngoingBorder) {
        Stroke(width = borderWidthPx)
    } else {
        null
    }

    if (spec.material == GlassMaterial.NONE) {
        onDrawWithContent {
            drawRoundRect(
                color = spec.baseColor,
                cornerRadius = corner,
            )
            drawContent()
            if (outlineStroke != null) {
                drawRoundRect(
                    color = spec.outlineColor,
                    topLeft = borderTopLeft,
                    size = borderSize,
                    cornerRadius = borderCorner,
                    style = outlineStroke,
                )
            }
            if (ongoingStroke != null && ongoingColor != null) {
                drawRoundRect(
                    color = ongoingColor,
                    topLeft = borderTopLeft,
                    size = borderSize,
                    cornerRadius = borderCorner,
                    style = ongoingStroke,
                )
            }
        }
    } else {
        val clampedIntensity = spec.intensity.coerceIn(
            GlassPreferences.MIN_INTENSITY,
            GlassPreferences.MAX_INTENSITY,
        )
        val factor = ((clampedIntensity - GlassPreferences.MIN_INTENSITY) /
            (GlassPreferences.MAX_INTENSITY - GlassPreferences.MIN_INTENSITY)).coerceIn(0f, 1f)
        val presence = spec.baseColor.alpha.coerceIn(0f, 1f)
        val opaqueBase = spec.baseColor.copy(alpha = 1f)

        val alphaScale = when (spec.material) {
            GlassMaterial.FROSTED -> if (spec.isWallpaperEnabled) {
                lerpFloat(0.92f, 0.80f, factor)
            } else {
                lerpFloat(0.96f, 0.88f, factor)
            }
            GlassMaterial.MATTE -> if (spec.isWallpaperEnabled) {
                lerpFloat(0.94f, 0.85f, factor)
            } else {
                lerpFloat(0.97f, 0.90f, factor)
            }
            GlassMaterial.LIQUID -> if (spec.isWallpaperEnabled) {
                lerpFloat(0.88f, 0.74f, factor)
            } else {
                lerpFloat(0.94f, 0.84f, factor)
            }
            GlassMaterial.NONE -> 1f
        }
        val bodyAlpha = (presence * alphaScale).coerceIn(0f, 1f)

        val topMixAmount = when (spec.material) {
            GlassMaterial.FROSTED -> if (spec.isDark) lerpFloat(0.11f, 0.18f, factor) else lerpFloat(0.14f, 0.22f, factor)
            GlassMaterial.MATTE -> if (spec.isDark) lerpFloat(0.08f, 0.13f, factor) else lerpFloat(0.08f, 0.14f, factor)
            GlassMaterial.LIQUID -> if (spec.isDark) lerpFloat(0.16f, 0.26f, factor) else lerpFloat(0.20f, 0.30f, factor)
            GlassMaterial.NONE -> 0f
        }
        val bottomTintTarget = when (spec.material) {
            GlassMaterial.LIQUID -> Color.White
            else -> if (spec.isDark) Color.White else Color.Black
        }
        val bottomMixAmount = when (spec.material) {
            GlassMaterial.FROSTED -> if (spec.isDark) 0.04f else 0.05f
            GlassMaterial.MATTE -> if (spec.isDark) 0.03f else 0.06f
            GlassMaterial.LIQUID -> if (spec.isDark) 0.08f else 0.10f
            GlassMaterial.NONE -> 0f
        }

        val topColor = lerp(opaqueBase, Color.White, topMixAmount).copy(alpha = bodyAlpha)
        val midColor = opaqueBase.copy(alpha = bodyAlpha)
        val bottomColor = lerp(opaqueBase, bottomTintTarget, bottomMixAmount).copy(alpha = bodyAlpha)

        val bodyBrush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to topColor,
                0.42f to midColor,
                1.0f to bottomColor,
            ),
            startY = 0f,
            endY = size.height.coerceAtLeast(1f),
        )

        val noiseBrush = if (spec.material == GlassMaterial.MATTE) MatteNoiseCache.brush else null
        val noiseAlpha = (lerpFloat(0.035f, 0.065f, factor) * presence).coerceIn(0f, 0.10f)

        val rimWidthPx = when (spec.material) {
            GlassMaterial.FROSTED -> 0.75.dp.toPx()
            GlassMaterial.MATTE -> 0.9.dp.toPx()
            GlassMaterial.LIQUID -> 1.0.dp.toPx()
            GlassMaterial.NONE -> 0f
        }
        val rimHalfPx = rimWidthPx * 0.5f
        val rimTopLeft = Offset(rimHalfPx, rimHalfPx)
        val rimSize = Size(
            width = (size.width - rimWidthPx).coerceAtLeast(0f),
            height = (size.height - rimWidthPx).coerceAtLeast(0f),
        )
        val rimCorner = CornerRadius((radiusPx - rimHalfPx).coerceAtLeast(0f))
        val rimStroke = Stroke(width = rimWidthPx)

        val rimHighlightAlpha = when (spec.material) {
            GlassMaterial.FROSTED -> if (spec.isDark) lerpFloat(0.28f, 0.42f, factor) else lerpFloat(0.46f, 0.66f, factor)
            GlassMaterial.MATTE -> if (spec.isDark) lerpFloat(0.22f, 0.32f, factor) else lerpFloat(0.38f, 0.54f, factor)
            GlassMaterial.LIQUID -> if (spec.isDark) lerpFloat(0.42f, 0.60f, factor) else lerpFloat(0.62f, 0.84f, factor)
            GlassMaterial.NONE -> 0f
        } * presence

        val rimBottomColor = when (spec.material) {
            GlassMaterial.LIQUID -> Color.White.copy(alpha = (if (spec.isDark) 0.20f else 0.28f) * presence)
            else -> Color.Black.copy(alpha = (if (spec.isDark) 0.18f else 0.09f) * presence)
        }
        val rimBrush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = rimHighlightAlpha.coerceIn(0f, 1f)),
                0.48f to Color.White.copy(alpha = (rimHighlightAlpha * 0.14f).coerceIn(0f, 1f)),
                1.0f to rimBottomColor,
            ),
            start = Offset.Zero,
            end = Offset(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f)),
        )
        val drawRim = rimWidthPx > 0f && rimSize.width > 0f && rimSize.height > 0f

        onDrawWithContent {
            drawRoundRect(
                brush = bodyBrush,
                cornerRadius = corner,
            )
            if (noiseBrush != null && noiseAlpha > 0f) {
                drawRoundRect(
                    brush = noiseBrush,
                    cornerRadius = corner,
                    alpha = noiseAlpha,
                )
            }
            drawContent()
            if (drawRim) {
                drawRoundRect(
                    brush = rimBrush,
                    topLeft = rimTopLeft,
                    size = rimSize,
                    cornerRadius = rimCorner,
                    style = rimStroke,
                )
            }
            if (outlineStroke != null) {
                drawRoundRect(
                    color = spec.outlineColor,
                    topLeft = borderTopLeft,
                    size = borderSize,
                    cornerRadius = borderCorner,
                    style = outlineStroke,
                )
            }
            if (ongoingStroke != null && ongoingColor != null) {
                drawRoundRect(
                    color = ongoingColor,
                    topLeft = borderTopLeft,
                    size = borderSize,
                    cornerRadius = borderCorner,
                    style = ongoingStroke,
                )
            }
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)
