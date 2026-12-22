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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.BackgroundScheme
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperLayer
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

/**
 * 顶部固定的合一实时预览台：
 * - 将原「玻璃材质预览台」与「壁纸效果预览框」合二为一，消除相距 >900dp 反复回滚对照的割裂体验；
 * - **所见即所得**：当壁纸开启时底层直接渲染真实 `WallpaperLayer(livePreview = true)`（受实时模糊与深/浅可见度驱动），
 *   彻底移除旧版覆盖 75% 面积的未压暗假彩块，真实呈现深/浅色模式下顶栏、课程卡片、可拖动浮层与底部导航栏的联动观感；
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
        targetValue = if (compactPreview) 144.dp else 224.dp,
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

    val initialPillOffsetYPx = remember(density) { with(density) { 16.dp.toPx() } }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(initialPillOffsetYPx) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var pillSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(previewSize, pillSize, density) {
        if (previewSize.width > 0 && previewSize.height > 0 && pillSize.width > 0 && pillSize.height > 0) {
            val edgePaddingPx = with(density) { 10.dp.toPx() }
            val maxAbsX = ((previewSize.width - pillSize.width) * 0.5f - edgePaddingPx).coerceAtLeast(0f)
            val maxAbsY = ((previewSize.height - pillSize.height) * 0.5f - edgePaddingPx).coerceAtLeast(0f)
            dragOffsetX = dragOffsetX.coerceIn(-maxAbsX, maxAbsX)
            dragOffsetY = dragOffsetY.coerceIn(-maxAbsY, maxAbsY)
        }
    }

    val pillHeadline = when (glassPrefs.material) {
        GlassMaterial.FROSTED -> "毛玻璃 · 柔焦通透"
        GlassMaterial.MATTE -> "磨砂玻璃 · 微粒哑光"
        GlassMaterial.LIQUID -> "液态玻璃 · 光学折射"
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
            // [Z=0] 真实底层背景采集源：有壁纸时直接渲染实时 WallpaperLayer；无壁纸时渲染真实主题背景
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("appearance-wallpaper-preview")
                    .clearAndSetSemantics {}
                    .glassStaticBackgroundSource(previewHost, glassPrefs.material),
            ) {
                if (visibleWallpaper != null) {
                    WallpaperLayer(visibleWallpaper, livePreview = true)
                } else {
                    ThemeBackgroundBackdrop(isDark = isDark, isGlassActive = isGlassActive)
                }
            }

            // [Z=1] 玻璃开启时：真实渲染「迷你顶栏 + 微缩课程卡片 + 可拖动玻璃胶囊 + 迷你底部导航栏」
            if (isGlassActive) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 顶部真实 TOP_APP_BAR 玻璃条
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(30.dp)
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
                            text = "第 8 周 · 实时效果",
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

                    // 轻量课程卡片样本（分列在顶栏下方左右两侧，与居中下方可拖动胶囊清爽错位，零文字遮挡）
                    AnimatedVisibility(
                        visible = glassPrefs.applyToCourseCards && !compactPreview && !showMiniDialogPreview,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = 38.dp, start = 12.dp, end = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MiniCourseCardSample(
                                title = "高等数学",
                                subtitle = "教A-203",
                                color = colors.primary,
                                contentColor = colors.onPrimary,
                                material = glassPrefs.material,
                                intensity = glassPrefs.intensity,
                                isDark = isDark,
                                isWallpaperEnabled = hasWallpaper,
                                modifier = Modifier.testTag("glass-preview-course-card"),
                            )
                            MiniCourseCardSample(
                                title = "程序设计",
                                subtitle = "机房C305",
                                color = colors.tertiary,
                                contentColor = colors.onTertiary,
                                material = glassPrefs.material,
                                intensity = glassPrefs.intensity,
                                isDark = isDark,
                                isWallpaperEnabled = hasWallpaper,
                            )
                        }
                    }

                    // 中央可拖动玻璃胶囊（保留 testTag("glass-preview-pill")）
                    if (!showMiniDialogPreview) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                                .onSizeChanged { pillSize = it }
                                .pointerInput(Unit) {
                                    val edgePaddingPx = 10.dp.toPx()
                                    detectDragGestures(
                                        onDragStart = { haptic.tick() },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val maxAbsX = ((previewSize.width - pillSize.width) * 0.5f - edgePaddingPx)
                                                .coerceAtLeast(0f)
                                            val maxAbsY = ((previewSize.height - pillSize.height) * 0.5f - edgePaddingPx)
                                                .coerceAtLeast(0f)
                                            dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-maxAbsX, maxAbsX)
                                            dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-maxAbsY, maxAbsY)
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
                                    modifier = Modifier.size(14.dp),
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
                            .padding(top = 18.dp, bottom = 36.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 196.dp, max = 236.dp)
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

                    // 底部真实 BOTTOM_NAV_BAR 悬浮胶囊预览条
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .fillMaxWidth()
                            .height(34.dp)
                            .glassChromeSurface(
                                role = GlassSurfaceRole.BOTTOM_NAV_BAR,
                                shape = UnifiedPreviewCapsuleShape,
                                host = previewHost,
                                isDark = isDark,
                                isWallpaperEnabled = hasWallpaper,
                                useDynamicContent = false,
                                symmetricLens = true,
                            )
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiniNavTabPreview(Icons.Outlined.CalendarMonth, "课表", selected = true)
                        MiniNavTabPreview(Icons.Outlined.Construction, "工具", selected = false)
                        MiniNavTabPreview(Icons.Outlined.Person, "我的", selected = false)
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
    contentColor: Color,
    material: GlassMaterial,
    intensity: Float,
    isDark: Boolean,
    isWallpaperEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .widthIn(min = 78.dp, max = 104.dp)
            .lightweightGlassCard(
                GlassCardSpec(
                    material = material,
                    intensity = intensity,
                    baseColor = color,
                    cornerRadius = 9.dp,
                    isDark = isDark,
                    isWallpaperEnabled = isWallpaperEnabled,
                ),
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                color = contentColor.copy(alpha = 0.84f),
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
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onSurface.copy(alpha = 0.68f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
        )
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
