package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.BackgroundScheme
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperLayer
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground
import com.wind.ggbond.classtime.ui.theme.glass.GlassCardSpec
import com.wind.ggbond.classtime.ui.theme.glass.GlassLiveParamsState
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassBackdropHost
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassChromeSurface
import com.wind.ggbond.classtime.ui.theme.glass.glassStaticBackgroundSource
import com.wind.ggbond.classtime.ui.theme.glass.lightweightGlassCard
import com.wind.ggbond.classtime.ui.theme.glass.rememberGlassBackdropHost
import kotlin.math.roundToInt

private val UnifiedPreviewCapsuleShape = Capsule()
private val PreviewTopBarHeight = 32.dp
private val PreviewBottomBarHeight = 44.dp
private val PreviewBottomBarMargin = 8.dp

/**
 * 顶部固定的合一实时预览台：
 * - 玻璃开启时，将底层壁纸/主题背景与按真实课表比例排布的微缩课程卡片共同纳入采集源，
 *   使可拖动玻璃胶囊、迷你弹窗和悬浮底栏能够真实透出并折射下方的课程卡片；
 * - 玻璃关闭（`GlassMaterial.NONE`）时干净透出真实壁纸/主题背景（兼容壁纸模糊度像素采样测试）。
 */
@Composable
internal fun UnifiedThemeGlassPreview(
    glassPrefs: GlassPreferences,
    selectedWallpaper: BackgroundScheme?,
    wallpaperEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalAppDarkTheme.current
    val density = LocalDensity.current
    val haptic = rememberAppHapticFeedback()
    val colors = MaterialTheme.colorScheme
    val visibleWallpaper = selectedWallpaper?.takeIf { wallpaperEnabled }
    val hasWallpaper = visibleWallpaper != null
    val isGlassActive = glassPrefs.material != GlassMaterial.NONE

    var compactPreview by rememberSaveable { mutableStateOf(false) }
    var showMiniDialogPreview by rememberSaveable { mutableStateOf(false) }
    val previewHeight by animateDpAsState(
        targetValue = if (compactPreview) 152.dp else 248.dp,
        animationSpec = tween(durationMillis = 200),
        label = "unifiedPreviewHeight",
    )

    val previewHost = rememberGlassBackdropHost()
    val previewLiveParams = remember { GlassLiveParamsState(glassPrefs) }
    SideEffect {
        if (previewLiveParams.value != glassPrefs) {
            previewLiveParams.value = glassPrefs
        }
    }

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var pillSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampDragOffsets(x: Float, y: Float): Pair<Float, Float> {
        if (previewSize.width <= 0 || previewSize.height <= 0 || pillSize.width <= 0 || pillSize.height <= 0) {
            return x to y
        }
        val edgePaddingPx = with(density) { 8.dp.toPx() }
        val topClearancePx = with(density) { (PreviewTopBarHeight + 6.dp).toPx() }
        val bottomClearancePx = with(density) { (PreviewBottomBarHeight + PreviewBottomBarMargin + 6.dp).toPx() }
        val maxAbsX = ((previewSize.width - pillSize.width) * 0.5f - edgePaddingPx).coerceAtLeast(0f)
        val centerY = previewSize.height * 0.5f
        val halfPillH = pillSize.height * 0.5f
        val minY = (topClearancePx + halfPillH - centerY)
        val maxY = (previewSize.height - bottomClearancePx - halfPillH - centerY)
        val clampedY = if (minY <= maxY) y.coerceIn(minY, maxY) else (minY + maxY) * 0.5f
        return x.coerceIn(-maxAbsX, maxAbsX) to clampedY
    }

    LaunchedEffect(previewSize, pillSize, density) {
        val (clampedX, clampedY) = clampDragOffsets(dragOffsetX, dragOffsetY)
        dragOffsetX = clampedX
        dragOffsetY = clampedY
    }

    val pillHeadline = when (glassPrefs.material) {
        GlassMaterial.FROSTED -> "毛玻璃 · 拖动预览"
        GlassMaterial.MATTE -> "磨砂玻璃 · 拖动预览"
        GlassMaterial.LIQUID -> "液态玻璃 · 拖动预览"
        GlassMaterial.NONE -> if (isDark) "深色主题" else "浅色主题"
    }

    val stageShape = RoundedCornerShape(20.dp)
    val stageBorderColor = if (isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        colors.outlineVariant.copy(alpha = 0.55f)
    }

    CompositionLocalProvider(
        LocalGlassMaterial provides glassPrefs.material,
        LocalGlassLiveParams provides previewLiveParams,
        LocalGlassBackdropHost provides previewHost,
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(previewHeight)
                .clip(stageShape)
                .border(0.75.dp, stageBorderColor, stageShape)
                .onSizeChanged { previewSize = it }
                .testTag(if (isGlassActive) "glass-live-preview" else "unified-theme-preview"),
        ) {
            // [Z=0] 玻璃采样源：包含真实底层背景 + 微缩课表网格与课程卡片（仅玻璃开启时叠加卡片，
            // 确保拖动胶囊、弹窗和底栏能真实透出并折射下方课程卡片，同时保持关闭态壁纸采样纯净）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassStaticBackgroundSource(previewHost, glassPrefs.material),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("appearance-wallpaper-preview")
                        .clearAndSetSemantics {},
                ) {
                    if (visibleWallpaper != null) {
                        WallpaperLayer(visibleWallpaper, livePreview = true)
                    } else {
                        ThemeBackgroundBackdrop(isDark = isDark, isGlassActive = isGlassActive)
                    }
                }

                if (isGlassActive) {
                    MiniTimetableGridLayer(
                        glassPrefs = glassPrefs,
                        compactPreview = compactPreview,
                        isDark = isDark,
                        hasWallpaper = hasWallpaper,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = PreviewTopBarHeight),
                    )
                }
            }

            // [Z=1] 玻璃开启时：真实渲染「迷你顶栏 + 可拖动玻璃胶囊 + 迷你弹窗 + 悬浮胶囊底栏」
            if (isGlassActive) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 顶部真实 TOP_APP_BAR 玻璃条
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(PreviewTopBarHeight)
                            .glassChromeSurface(
                                role = GlassSurfaceRole.TOP_APP_BAR,
                                shape = RectangleShape,
                                host = previewHost,
                                isDark = isDark,
                                isWallpaperEnabled = hasWallpaper,
                                useDynamicContent = false,
                                symmetricLens = false,
                                drawRim = true,
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "第 8 周 · 实时预览",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PreviewMiniActionChip(
                                label = if (showMiniDialogPreview) "收起弹窗" else "预览弹窗",
                                icon = Icons.Outlined.Layers,
                                active = showMiniDialogPreview,
                                onClick = {
                                    haptic.tick()
                                    showMiniDialogPreview = !showMiniDialogPreview
                                },
                            )
                            PreviewMiniIconToggle(
                                expanded = !compactPreview,
                                onClick = {
                                    haptic.tick()
                                    compactPreview = !compactPreview
                                },
                            )
                        }
                    }

                    // 中央可拖动玻璃胶囊（悬停于微缩课表上方，拖动可观察课程卡片实时透色与折射）
                    if (!showMiniDialogPreview) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                                .onSizeChanged { pillSize = it }
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { haptic.tick() },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val (nextX, nextY) = clampDragOffsets(
                                                dragOffsetX + dragAmount.x,
                                                dragOffsetY + dragAmount.y,
                                            )
                                            dragOffsetX = nextX
                                            dragOffsetY = nextY
                                        },
                                    )
                                }
                                .glassChromeSurface(
                                    role = GlassSurfaceRole.FLOATING_PILL,
                                    shape = UnifiedPreviewCapsuleShape,
                                    host = previewHost,
                                    isDark = isDark,
                                    isWallpaperEnabled = hasWallpaper,
                                    useDynamicContent = false,
                                    symmetricLens = true,
                                )
                                .testTag("glass-preview-pill")
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.OpenWith,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = colors.onSurface,
                                )
                                Text(
                                    text = pillHeadline,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // 迷你弹窗预览（点击右上角「预览弹窗」即可实时预览 DIALOG_PANEL 效果）
                    AnimatedVisibility(
                        visible = showMiniDialogPreview,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(top = PreviewTopBarHeight - 8.dp, bottom = PreviewBottomBarHeight),
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 200.dp, max = 244.dp)
                                .glassChromeSurface(
                                    role = GlassSurfaceRole.DIALOG_PANEL,
                                    shape = RoundedCornerShape(16.dp),
                                    host = previewHost,
                                    isDark = isDark,
                                    isWallpaperEnabled = hasWallpaper,
                                    useDynamicContent = false,
                                    symmetricLens = true,
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = colors.primary,
                                    )
                                    Text(
                                        text = "弹窗与面板玻璃预览",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                    )
                                }
                                Text(
                                    text = if (glassPrefs.applyToDialogs) {
                                        "实时模糊与折射已应用至全局弹窗与面板"
                                    } else {
                                        "已在下方关闭「应用于弹窗与面板」"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 2,
                                )
                            }
                        }
                    }

                    // 底部真实 BOTTOM_NAV_BAR 悬浮胶囊预览条（按真机底栏比例呈现垂直图标+文字与选中胶囊）
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = PreviewBottomBarMargin)
                            .fillMaxWidth()
                            .height(PreviewBottomBarHeight)
                            .glassChromeSurface(
                                role = GlassSurfaceRole.BOTTOM_NAV_BAR,
                                shape = UnifiedPreviewCapsuleShape,
                                host = previewHost,
                                isDark = isDark,
                                isWallpaperEnabled = hasWallpaper,
                                useDynamicContent = false,
                                symmetricLens = true,
                            )
                            .padding(3.dp),
                    ) {
                        val activePillColor = when (glassPrefs.material) {
                            GlassMaterial.LIQUID -> if (isDark) {
                                colors.primary.copy(alpha = 0.28f)
                            } else {
                                Color.White.copy(alpha = 0.56f)
                            }
                            else -> if (isDark) {
                                colors.primaryContainer.copy(alpha = 0.44f)
                            } else {
                                colors.primaryContainer.copy(alpha = 0.74f)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiniNavTabPreview(
                                icon = Icons.Outlined.CalendarMonth,
                                label = "课表",
                                selected = true,
                                isLiquid = glassPrefs.material == GlassMaterial.LIQUID,
                                activePillColor = activePillColor,
                                modifier = Modifier.weight(1f),
                            )
                            MiniNavTabPreview(
                                icon = Icons.Outlined.Construction,
                                label = "工具",
                                selected = false,
                                isLiquid = glassPrefs.material == GlassMaterial.LIQUID,
                                activePillColor = Color.Transparent,
                                modifier = Modifier.weight(1f),
                            )
                            MiniNavTabPreview(
                                icon = Icons.Outlined.Person,
                                label = "我的",
                                selected = false,
                                isLiquid = glassPrefs.material == GlassMaterial.LIQUID,
                                activePillColor = Color.Transparent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                // 玻璃关闭时：保持预览干净（兼容壁纸模糊度像素梯度采样），仅在右上角提供极小的折叠按钮和状态徽章
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surface.copy(alpha = 0.72f),
                        border = BorderStroke(0.5.dp, stageBorderColor),
                    ) {
                        Text(
                            text = if (hasWallpaper) {
                                "${if (isDark) "深色" else "浅色"} · 壁纸实时预览"
                            } else {
                                "${if (isDark) "深色" else "浅色"} · 纯色主题"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                    PreviewMiniIconToggle(
                        expanded = !compactPreview,
                        onClick = {
                            haptic.tick()
                            compactPreview = !compactPreview
                        },
                    )
                }
            }
        }
    }
}

/**
 * 按真实周课表比例排布的微缩课程网格层：
 * - 5 列竖向课程卡片 + 左侧节次刻度列，卡片纵向跨节并自然延伸至悬浮底栏后方；
 * - 无论「应用于课表卡片」开关开或关均展示课程卡片（开：轻量玻璃质感；关：实色圆角卡片），
 *   既便于实时对比开关效果，也让可拖动胶囊随时能透出下方课程卡片。
 */
@Composable
private fun MiniTimetableGridLayer(
    glassPrefs: GlassPreferences,
    compactPreview: Boolean,
    isDark: Boolean,
    hasWallpaper: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val gridLineColor = if (hasWallpaper) {
        Color.Transparent
    } else if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        colors.outlineVariant.copy(alpha = 0.34f)
    }
    val axisColor = if (isDark) Color.White.copy(alpha = 0.48f) else colors.onSurfaceVariant.copy(alpha = 0.65f)
    val cardPalette = remember(colors, isDark) {
        listOf(
            lerp(colors.primary, Color(0xFF4A90E2), 0.25f),
            lerp(colors.tertiary, Color(0xFFE87354), 0.35f),
            lerp(colors.secondary, Color(0xFF3FA87B), 0.45f),
            Color(0xFF6C63D6),
            Color(0xFFD98A36),
            Color(0xFFC85A8A),
        )
    }
    val cardAlpha = if (hasWallpaper) 0.88f else 0.94f

    Column(
        modifier = modifier
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        // 星期表头行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(modifier = Modifier.width(14.dp))
            listOf("一", "二", "三", "四", "五").forEachIndexed { idx, day ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = day,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = if (idx == 2) FontWeight.Bold else FontWeight.Medium,
                        color = if (idx == 2) colors.primary else axisColor,
                    )
                }
            }
        }

        // 微缩课表主体：左侧节次栏 + 5 列真实竖向课程卡片
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // 左侧节次数字列
            Column(
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val sectionCount = if (compactPreview) 3 else 6
                for (sec in 1..sectionCount) {
                    Text(
                        text = sec.toString(),
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        color = axisColor,
                    )
                }
            }

            // 周一至周五 5 列错落竖向课程块
            val colModifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .drawBehind {
                    if (gridLineColor.alpha > 0f) {
                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = 0.5.dp.toPx(),
                        )
                    }
                }

            // 周一
            Column(
                modifier = colModifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MiniCourseCardSample(
                    title = "高等数学",
                    subtitle = "教A-203",
                    color = cardPalette[0].copy(alpha = cardAlpha),
                    applyGlass = glassPrefs.applyToCourseCards,
                    material = glassPrefs.material,
                    intensity = glassPrefs.intensity,
                    isDark = isDark,
                    isWallpaperEnabled = hasWallpaper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (compactPreview) 1f else 1.25f)
                        .testTag("glass-preview-course-card"),
                )
                if (!compactPreview) {
                    Spacer(modifier = Modifier.weight(0.35f))
                    MiniCourseCardSample(
                        title = "大学英语",
                        subtitle = "语音302",
                        color = cardPalette[5].copy(alpha = cardAlpha),
                        applyGlass = glassPrefs.applyToCourseCards,
                        material = glassPrefs.material,
                        intensity = glassPrefs.intensity,
                        isDark = isDark,
                        isWallpaperEnabled = hasWallpaper,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.1f),
                    )
                }
            }

            // 周二
            Column(
                modifier = colModifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!compactPreview) {
                    Spacer(modifier = Modifier.weight(0.55f))
                }
                MiniCourseCardSample(
                    title = "数据结构",
                    subtitle = "信科204",
                    color = cardPalette[1].copy(alpha = cardAlpha),
                    applyGlass = glassPrefs.applyToCourseCards,
                    material = glassPrefs.material,
                    intensity = glassPrefs.intensity,
                    isDark = isDark,
                    isWallpaperEnabled = hasWallpaper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (compactPreview) 1f else 1.35f),
                )
                if (!compactPreview) {
                    Spacer(modifier = Modifier.weight(0.8f))
                }
            }

            // 周三（正中央，拖动胶囊默认悬停上方直接透出）
            Column(
                modifier = colModifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MiniCourseCardSample(
                    title = "计算机图形",
                    subtitle = "实验502",
                    color = cardPalette[3].copy(alpha = cardAlpha),
                    applyGlass = glassPrefs.applyToCourseCards,
                    material = glassPrefs.material,
                    intensity = glassPrefs.intensity,
                    isDark = isDark,
                    isWallpaperEnabled = hasWallpaper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (compactPreview) 1f else 1.55f),
                )
                if (!compactPreview) {
                    MiniCourseCardSample(
                        title = "交互设计",
                        subtitle = "艺术202",
                        color = cardPalette[2].copy(alpha = cardAlpha),
                        applyGlass = glassPrefs.applyToCourseCards,
                        material = glassPrefs.material,
                        intensity = glassPrefs.intensity,
                        isDark = isDark,
                        isWallpaperEnabled = hasWallpaper,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.15f),
                    )
                }
            }

            // 周四
            Column(
                modifier = colModifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!compactPreview) {
                    Spacer(modifier = Modifier.weight(0.35f))
                }
                MiniCourseCardSample(
                    title = "操作系统",
                    subtitle = "教B-108",
                    color = cardPalette[2].copy(alpha = cardAlpha),
                    applyGlass = glassPrefs.applyToCourseCards,
                    material = glassPrefs.material,
                    intensity = glassPrefs.intensity,
                    isDark = isDark,
                    isWallpaperEnabled = hasWallpaper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (compactPreview) 1f else 1.25f),
                )
                if (!compactPreview) {
                    Spacer(modifier = Modifier.weight(1.1f))
                }
            }

            // 周五
            Column(
                modifier = colModifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MiniCourseCardSample(
                    title = "程序设计",
                    subtitle = "机房C305",
                    color = cardPalette[4].copy(alpha = cardAlpha),
                    applyGlass = glassPrefs.applyToCourseCards,
                    material = glassPrefs.material,
                    intensity = glassPrefs.intensity,
                    isDark = isDark,
                    isWallpaperEnabled = hasWallpaper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (compactPreview) 1f else 1.2f),
                )
                if (!compactPreview) {
                    Spacer(modifier = Modifier.weight(0.35f))
                    MiniCourseCardSample(
                        title = "物理实验",
                        subtitle = "理学401",
                        color = cardPalette[1].copy(alpha = cardAlpha),
                        applyGlass = glassPrefs.applyToCourseCards,
                        material = glassPrefs.material,
                        intensity = glassPrefs.intensity,
                        isDark = isDark,
                        isWallpaperEnabled = hasWallpaper,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.15f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeBackgroundBackdrop(
    isDark: Boolean,
    isGlassActive: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val orbAlpha1 = if (isGlassActive) {
        if (isDark) 0.30f else 0.28f
    } else {
        0.16f
    }
    val orbAlpha2 = if (isGlassActive) {
        if (isDark) 0.24f else 0.22f
    } else {
        0.12f
    }
    val primaryOrb = colors.primary.copy(alpha = orbAlpha1)
    val tertiaryOrb = colors.tertiary.copy(alpha = orbAlpha2)
    val baseBg = colors.surface

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        baseBg,
                        colors.surfaceContainerLow,
                        colors.surfaceContainer,
                    ),
                ),
            )
            .drawBehind {
                val maxDim = size.maxDimension
                if (maxDim <= 0f) return@drawBehind
                val r1 = (maxDim * 0.48f).coerceAtLeast(1f)
                val r2 = (maxDim * 0.42f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryOrb, Color.Transparent),
                        center = Offset(size.width * 0.20f, size.height * 0.26f),
                        radius = r1,
                    ),
                    center = Offset(size.width * 0.20f, size.height * 0.26f),
                    radius = r1,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tertiaryOrb, Color.Transparent),
                        center = Offset(size.width * 0.82f, size.height * 0.72f),
                        radius = r2,
                    ),
                    center = Offset(size.width * 0.82f, size.height * 0.72f),
                    radius = r2,
                )
            },
    )
}

@Composable
private fun MiniCourseCardSample(
    title: String,
    subtitle: String,
    color: Color,
    applyGlass: Boolean,
    material: GlassMaterial,
    intensity: Float,
    isDark: Boolean,
    isWallpaperEnabled: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
) {
    val contentColor = remember(color) { contentColorForBackground(color.copy(alpha = 1f)) }
    val cardModifier = if (applyGlass) {
        modifier.lightweightGlassCard(
            GlassCardSpec(
                material = material,
                intensity = intensity,
                baseColor = color,
                cornerRadius = cornerRadius,
                isDark = isDark,
                isWallpaperEnabled = isWallpaperEnabled,
            ),
        )
    } else {
        modifier.background(color, RoundedCornerShape(cornerRadius))
    }

    Box(
        modifier = cardModifier.padding(horizontal = 5.dp, vertical = 4.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 7.5.sp,
                lineHeight = 9.sp,
                color = contentColor.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniNavTabPreview(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    isLiquid: Boolean,
    activePillColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = LocalAppDarkTheme.current
    val tint = if (selected) {
        if (isLiquid) colors.primary else colors.onPrimaryContainer
    } else {
        if (isDark) colors.onSurface.copy(alpha = 0.72f) else colors.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .then(
                if (selected) {
                    Modifier.background(activePillColor, UnifiedPreviewCapsuleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PreviewMiniActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (active) colors.primary.copy(alpha = 0.24f) else colors.surface.copy(alpha = 0.36f),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                tint = if (active) colors.primary else colors.onSurface,
            )
            Text(
                text = label,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = if (active) colors.primary else colors.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PreviewMiniIconToggle(
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colors.surface.copy(alpha = 0.45f),
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起预览" else "展开预览",
                modifier = Modifier.size(14.dp),
                tint = colors.onSurface,
            )
        }
    }
}
