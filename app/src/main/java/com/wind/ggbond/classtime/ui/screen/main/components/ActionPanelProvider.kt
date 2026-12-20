package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.settings.SettingsViewModel
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassChromeSurface
import com.wind.ggbond.classtime.ui.theme.glass.glassDialogContainerColor

/**
 * 操作面板组件
 * 
 * 职责：
 * - 顶部应用栏（TopAppBar）：课表名称、周次选择器、视图模式切换、课程聚焦切换
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionPanelProvider(
    currentSchedule: Schedule?,
    currentWeekNumber: Int,
    pagerState: androidx.compose.foundation.pager.PagerState,
    viewMode: Int,
    compactModeEnabled: Boolean,
    settingsViewModel: SettingsViewModel,
    navController: NavController,
    onScheduleQuickEditRequest: () -> Unit,
    onWeekPickerRequest: () -> Unit,
    onViewModeToggle: () -> Unit = {},
    onViewModeSelected: (Int) -> Unit = { onViewModeToggle() },
    todayWeek: Int = currentWeekNumber,
    todayDay: Int = java.time.LocalDate.now().dayOfWeek.value,
    modifier: Modifier = Modifier,
    isWallpaperEnabled: Boolean = false,
    showWeekendEnabled: Boolean = true,
    content: @Composable (PaddingValues) -> Unit
) {
    val haptic = rememberAppHapticFeedback()
    val glassMaterial = LocalGlassMaterial.current
    val isGlassEnabled = glassMaterial != GlassMaterial.NONE
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (isGlassEnabled) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            val colors = MaterialTheme.colorScheme
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassChromeSurface(
                        role = GlassSurfaceRole.TOP_APP_BAR,
                        shape = RectangleShape,
                        useDynamicContent = false,
                        symmetricLens = false,
                    )
            ) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = if (isGlassEnabled) {
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent,
                            navigationIconContentColor = colors.onSurface,
                            titleContentColor = colors.onSurface,
                            actionIconContentColor = colors.onSurface,
                        )
                    } else {
                        com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors()
                    },
                    title = {
                        Column(
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable {
                                        haptic.click()
                                        onScheduleQuickEditRequest()
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (viewMode == 2) "今日课表" else currentSchedule?.name ?: "未设置课表",
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "编辑课表",
                                    modifier = Modifier
                                        .size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (viewMode != 2) AssistChip(
                                onClick = {
                                    haptic.click()
                                    onWeekPickerRequest()
                                },
                                label = {
                                    WeekChipLabel(pagerState)
                                },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.UnfoldMore,
                                        contentDescription = "选择周次",
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(containerColor = if (LocalWallpaperEnabled.current || isGlassEnabled) Color.Transparent else MaterialTheme.colorScheme.surface),
                                modifier = Modifier.heightIn(min = 32.dp).widthIn(min = 84.dp)
                            )
                        }
                    },
                    actions = {
                        TimetableViewMenu(
                            mode = viewMode,
                            focus = compactModeEnabled,
                            showWeekend = showWeekendEnabled,
                            onMode = onViewModeSelected,
                            onFocus = { settingsViewModel.updateCompactModeEnabled(it) },
                            onShowWeekend = { settingsViewModel.updateShowWeekendEnabled(it) },
                        )
                    }
                )
                if (!isGlassEnabled) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 1.dp
                    )
                }
            }
        }
    ) { paddingValues ->
        content(paddingValues)
    }
}

@Composable
private fun WeekChipLabel(pagerState: androidx.compose.foundation.pager.PagerState) {
    Text(
        text = "第 ${pagerState.currentPage + 1} 周",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
    )
}

@Composable
internal fun TimetableViewMenu(
    mode: Int,
    focus: Boolean,
    onMode: (Int) -> Unit,
    onFocus: (Boolean) -> Unit,
    showWeekend: Boolean = true,
    onShowWeekend: (Boolean) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = rememberAppHapticFeedback()
    val glassMaterial = LocalGlassMaterial.current
    val liveParamsState = LocalGlassLiveParams.current
    val applyToDialogs by remember(liveParamsState) {
        derivedStateOf { liveParamsState.value.applyToDialogs }
    }
    val isDark = LocalAppDarkTheme.current
    val menuContainerColor = if (glassMaterial != GlassMaterial.NONE && applyToDialogs) {
        glassDialogContainerColor(
            defaultColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            applyToDialogs = true,
            material = glassMaterial,
            isDark = isDark,
            crossWindowBlurSupported = false,
        )
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Box(Modifier.padding(end = 8.dp)) {
        FilledTonalIconButton(onClick = {
            haptic.click()
            expanded = !expanded
        }, shape = RoundedCornerShape(14.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = com.wind.ggbond.classtime.ui.theme.wallpaperActionColor(),
                contentColor = com.wind.ggbond.classtime.ui.theme.wallpaperActionContentColor()),
            modifier = Modifier.size(48.dp).semantics { stateDescription = if (expanded) "已展开" else "已收起" }) {
            Icon(Icons.Default.Tune, "课表视图")
        }
        DropdownMenu(expanded, { expanded = false }, shape = RoundedCornerShape(18.dp),
            modifier = Modifier.width(224.dp), containerColor = menuContainerColor,
            tonalElevation = 0.dp, shadowElevation = 6.dp) {
            listOf("周课表", "列表", "今日课表").forEachIndexed { index, title ->
                DropdownMenuItem(text = { Text(title) }, onClick = {
                    if (mode != index) haptic.tick() else haptic.click()
                    onMode(index)
                    expanded = false
                },
                    modifier = Modifier.semantics { selected = mode == index },
                    leadingIcon = { Icon(when (index) { 0 -> Icons.Default.CalendarViewWeek; 1 -> Icons.AutoMirrored.Filled.ViewList; else -> Icons.Default.Today }, null) },
                    trailingIcon = { if (mode == index) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) })
            }
            if (mode != 2) {
                HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                if (mode == 0) {
                    Row(Modifier.fillMaxWidth().toggleable(focus, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = {
                        haptic.tick()
                        onFocus(it)
                    })
                        .padding(horizontal = 16.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("课程聚焦", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(focus, onCheckedChange = null)
                    }
                }
                Row(Modifier.fillMaxWidth().toggleable(showWeekend, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = {
                    haptic.tick()
                    onShowWeekend(it)
                })
                    .padding(horizontal = 16.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("显示周末", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(showWeekend, onCheckedChange = null)
                }
            }
        }
    }
}
