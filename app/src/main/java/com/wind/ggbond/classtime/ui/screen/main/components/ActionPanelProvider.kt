package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.screen.settings.SettingsViewModel
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDropdownMenu
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial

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
    val isDark = LocalAppDarkTheme.current
    val wallpaperEnabled = LocalWallpaperEnabled.current
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                showDividerWhenFlat = true,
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
                            shape = if (isGlassEnabled) CircleShape else AssistChipDefaults.shape,
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = when {
                                    isGlassEnabled -> if (isDark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.45f)
                                    wallpaperEnabled -> Color.Transparent
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                trailingIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            border = if (isGlassEnabled) {
                                BorderStroke(
                                    width = 0.75.dp,
                                    color = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.10f),
                                )
                            } else {
                                AssistChipDefaults.assistChipBorder(enabled = true)
                            },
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
    val isGlassEnabled = LocalGlassMaterial.current != GlassMaterial.NONE
    val isDark = LocalAppDarkTheme.current
    val buttonShape = RoundedCornerShape(14.dp)
    Box(Modifier.padding(end = 8.dp)) {
        FilledTonalIconButton(
            onClick = {
                haptic.click()
                expanded = !expanded
            },
            shape = buttonShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (isGlassEnabled) {
                    if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.50f)
                } else {
                    com.wind.ggbond.classtime.ui.theme.wallpaperActionColor()
                },
                contentColor = if (isGlassEnabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    com.wind.ggbond.classtime.ui.theme.wallpaperActionContentColor()
                },
            ),
            modifier = Modifier
                .size(48.dp)
                .then(
                    if (isGlassEnabled) {
                        Modifier.border(
                            width = 0.75.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.08f),
                            shape = buttonShape,
                        )
                    } else {
                        Modifier
                    }
                )
                .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
        ) {
            Icon(Icons.Default.Tune, "课表视图")
        }
        AppGlassDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.width(224.dp),
        ) {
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
