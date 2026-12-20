package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardFontFamily
import com.wind.ggbond.classtime.data.model.CourseCardHorizontalAlignment
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.normalized
import com.wind.ggbond.classtime.ui.screen.main.components.safeParseColor
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground

@Immutable
internal data class CourseCardVisualColors(
    val displayColor: Color,
    val textColor: Color,
    val secondaryColor: Color,
    val locationBackground: Color,
)

/**
 * 整页提升的网格卡片样式与颜色/省略号预计算缓存：
 * - 将 cardStyle.normalized()、textScale/centerX 缩放、RoundedCornerShape、Color.parseColor
 *   以及 WCAG 对比度/次要文字亮度（Math.pow）从每张卡片提升至整页/容器级一次计算；
 * - effectiveFieldStyle 保持稳定实例引用，让 CourseCardFields 在 Strong Skipping 下可被跳过。
 */
@Stable
internal class PreparedGridCardStyle(
    val normalizedStyle: CourseCardStyle,
    val effectiveFieldStyle: CourseCardStyle,
    val cardShape: RoundedCornerShape,
    val locationShape: RoundedCornerShape,
    val fontFamily: FontFamily,
    val ellipsisLayout: TextLayoutResult,
    val isWallpaperEnabled: Boolean,
    private val surfaceColor: Color,
    private val parsedCourseColors: Map<String, Color>,
) {
    private val wallpaperAlpha = if (isWallpaperEnabled) 0.88f else 1f
    private val cardInkColor = normalizedStyle.cardInk?.let { Color(it) }
    private val fallbackParsedCache = HashMap<String, Color>(16)
    private val visualCache = HashMap<Long, CourseCardVisualColors>(64)

    fun resolveBaseColor(courseName: String, fallbackHex: String): Color {
        parsedCourseColors[courseName]?.let { return it }
        return fallbackParsedCache.getOrPut(fallbackHex) { safeParseColor(fallbackHex) }
    }

    fun resolveVisual(
        courseName: String,
        fallbackHex: String,
        shouldShowThisWeek: Boolean,
        isPast: Boolean,
        isOngoing: Boolean,
    ): CourseCardVisualColors {
        val baseColor = resolveBaseColor(courseName, fallbackHex)
        val bucket = when {
            !shouldShowThisWeek -> 0L
            isPast -> 1L
            isOngoing -> 2L
            else -> 3L
        }
        val key = (baseColor.toArgb().toLong() shl 4) or bucket
        visualCache[key]?.let { return it }

        val stateAlpha = when (bucket) {
            0L -> 0.18f
            1L -> 0.42f
            2L -> 1f
            else -> 0.95f
        }
        val displayColor = baseColor.copy(alpha = baseColor.alpha * stateAlpha * wallpaperAlpha * normalizedStyle.opacity)
        val baseTextColor = cardInkColor
            ?: contentColorForBackground(displayColor.compositeOver(surfaceColor))
        val textAlpha = when (bucket) {
            0L -> 0.42f
            1L -> 0.58f
            else -> 1f
        }
        val textColor = baseTextColor.copy(alpha = baseTextColor.alpha * textAlpha)
        val inkBase = textColor.copy(alpha = 1f)
        val basePillAlpha = if (inkBase.luminance() > 0.5f) 0.16f else 0.13f
        val locationBackground = inkBase.copy(alpha = (basePillAlpha * textColor.alpha).coerceIn(0.03f, 0.18f))
        val secondaryColor = computeGridSecondaryColor(textColor, displayColor)

        return CourseCardVisualColors(
            displayColor = displayColor,
            textColor = textColor,
            secondaryColor = secondaryColor,
            locationBackground = locationBackground,
        ).also { visualCache[key] = it }
    }
}

internal fun computeGridSecondaryColor(text: Color, fill: Color): Color {
    val muted = lerp(text, fill, 0.32f)
    val a = muted.luminance()
    val b = fill.luminance()
    return if ((maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f) >= 4.5f) muted else text
}

internal fun CourseCardFontFamily.toComposeFontFamilyShared(): FontFamily = when (this) {
    CourseCardFontFamily.DEFAULT -> FontFamily.Default
    CourseCardFontFamily.SANS_SERIF -> FontFamily.SansSerif
    CourseCardFontFamily.SERIF -> FontFamily.Serif
    CourseCardFontFamily.MONOSPACE -> FontFamily.Monospace
}

@Composable
internal fun rememberPreparedGridCardStyle(
    rawStyle: CourseCardStyle,
    isWallpaperEnabled: Boolean,
    surfaceColor: Color,
    courseColorMap: Map<String, String>,
): PreparedGridCardStyle {
    val textMeasurer = rememberTextMeasurer(cacheSize = 8)
    val parsedColors = remember(courseColorMap) {
        HashMap<String, Color>(courseColorMap.size * 2).apply {
            courseColorMap.forEach { (name, hex) ->
                put(name, safeParseColor(hex))
            }
        }
    }
    return remember(rawStyle, isWallpaperEnabled, surfaceColor, parsedColors, textMeasurer) {
        val normalized = rawStyle.normalized(CourseCardMode.GRID)
        val effectiveFields = normalized.copy(
            fieldStyles = normalized.fieldStyles.mapValues { (_, f) ->
                f.copy(
                    fontSizeSp = f.fontSizeSp * normalized.textScale,
                    horizontalAlignment = if (normalized.centerX) {
                        CourseCardHorizontalAlignment.CENTER
                    } else {
                        f.horizontalAlignment
                    },
                )
            }
        )
        val fontFamily = effectiveFields.fontFamily.toComposeFontFamilyShared()
        val leadField = effectiveFields.fieldOrder.firstOrNull { effectiveFields.fieldStyles[it]?.visible == true }
            ?: CourseCardField.COURSE_NAME
        val leadFontSp = effectiveFields.fieldStyles[leadField]?.fontSizeSp ?: 10f
        val leadLineHeightSp = gridLineHeightSp(leadField, leadFontSp, effectiveFields)
        val ellipsisLayout = textMeasurer.measure(
            text = "…",
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = leadFontSp.sp,
                lineHeight = leadLineHeightSp.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
        PreparedGridCardStyle(
            normalizedStyle = normalized,
            effectiveFieldStyle = effectiveFields,
            cardShape = RoundedCornerShape(normalized.cornerRadiusDp.dp),
            locationShape = RoundedCornerShape(minOf(8f, normalized.cornerRadiusDp).dp),
            fontFamily = fontFamily,
            ellipsisLayout = ellipsisLayout,
            isWallpaperEnabled = isWallpaperEnabled,
            surfaceColor = surfaceColor,
            parsedCourseColors = parsedColors,
        )
    }
}

private fun gridLineHeightSp(field: CourseCardField, fontSizeSp: Float, style: CourseCardStyle): Float {
    val baselineRatio = when (field) {
        CourseCardField.COURSE_NAME -> 15f / 12f
        CourseCardField.CLASSROOM -> 14f / 11f
        else -> 13f / 10f
    }
    return fontSizeSp * baselineRatio * style.lineHeightScale
}
