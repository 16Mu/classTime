package com.wind.ggbond.classtime.ui.screen.course.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDialog
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDropdownMenu
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import com.wind.ggbond.classtime.util.DateUtils

/**
 * 临时调课对话框 - 紧凑布局版本
 * 重构目标：避免页面滚动，所有内容在一屏内显示
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseAdjustmentDialog(
    course: Course,
    currentWeekNumber: Int,
    totalWeeks: Int,
    newWeekNumber: Int,
    newDayOfWeek: Int,
    newStartSection: Int,
    newSectionCount: Int,
    newClassroom: String,
    reason: String,
    hasConflict: Boolean,
    conflictMessage: String,
    isSaving: Boolean,
    onNewWeekNumberChange: (Int) -> Unit,
    onNewDayOfWeekChange: (Int) -> Unit,
    onNewStartSectionChange: (Int) -> Unit,
    onNewSectionCountChange: (Int) -> Unit,
    onNewClassroomChange: (String) -> Unit,
    onReasonChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    // 周次选择器状态
    var showWeekPicker by remember { mutableStateOf(false) }
    val isDark = LocalAppDarkTheme.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val selectorCardColors = CardDefaults.outlinedCardColors(
        containerColor = if (isGlass) {
            if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.48f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    )
    val selectorCardBorder = BorderStroke(
        width = 1.dp,
        color = if (isGlass && isDark) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.outlineVariant
    )

    AppGlassDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
                // 标题区 - 紧凑设计
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "临时调课",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 课程信息 - 单行紧凑显示
                val bannerContainerColor = if (isGlass) {
                    if (isDark) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
                val bannerContentColor = if (isGlass) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = bannerContainerColor,
                    border = if (isGlass) BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)) else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Book,
                            contentDescription = null,
                            tint = if (isGlass) MaterialTheme.colorScheme.primary else bannerContentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = course.courseName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = bannerContentColor,
                            modifier = Modifier.weight(1f)
                        )
                        // 原始时间信息
                        Text(
                            text = "第${currentWeekNumber}周 ${DateUtils.getDayOfWeekName(course.dayOfWeek)} ${com.wind.ggbond.classtime.util.CourseDisplayFormatter.formatSectionRange(course.startSection, course.sectionCount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = bannerContentColor.copy(alpha = 0.8f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 调整后安排 - 紧凑布局
                Text(
                    text = "调整后安排",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 第一行：周次 + 节次选择（横向排列）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 周次选择 - 紧凑按钮
                    OutlinedCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showWeekPicker = true },
                        colors = selectorCardColors,
                        border = selectorCardBorder
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "周次",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "第${newWeekNumber}周",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // 开始节次 - 下拉选择
                    var expandedStart by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = expandedStart,
                        onExpandedChange = { expandedStart = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            colors = selectorCardColors,
                            border = selectorCardBorder
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "节次",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = com.wind.ggbond.classtime.util.CourseDisplayFormatter.formatSectionRange(newStartSection, newSectionCount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        AppGlassDropdownMenu(
                            expanded = expandedStart,
                            onDismissRequest = { expandedStart = false },
                            matchAnchorWidth = true
                        ) {
                            (1..12).forEach { section ->
                                DropdownMenuItem(
                                    text = { Text("第$section 节开始") },
                                    onClick = {
                                        onNewStartSectionChange(section)
                                        expandedStart = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 星期选择 - 单行7列
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { index, day ->
                        val dayOfWeek = index + 1
                        val isSelected = newDayOfWeek == dayOfWeek
                        val unselectedDayBg = if (isGlass) {
                            if (isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        unselectedDayBg
                                )
                                .clickable { onNewDayOfWeekChange(dayOfWeek) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = day,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected)
                                    MaterialTheme.colorScheme.onPrimary
                                else
                                    MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 教室输入 - 单行紧凑
                OutlinedTextField(
                    value = newClassroom,
                    onValueChange = onNewClassroomChange,
                    label = { Text("教室（可选）") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Place,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = glassOutlinedTextFieldColors(),
                    textStyle = MaterialTheme.typography.bodyMedium
                )

                // 冲突提示 - 仅在有冲突时显示
                if (hasConflict) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = conflictMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 按钮 - 紧凑设计
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        enabled = !isSaving,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onConfirm()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        enabled = !hasConflict && !isSaving,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            if (isSaving) "保存中..." else "确认",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
        }
    }

    // 周次选择对话框
    if (showWeekPicker) {
        WeekPickerDialog(
            currentWeek = newWeekNumber,
            totalWeeks = totalWeeks,
            onWeekSelected = {
                onNewWeekNumberChange(it)
                showWeekPicker = false
            },
            onDismiss = { showWeekPicker = false }
        )
    }
}

/**
 * 周次选择对话框
 */
@Composable
fun WeekPickerDialog(
    currentWeek: Int,
    totalWeeks: Int,
    onWeekSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择周次") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                (1..totalWeeks).forEach { week ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onWeekSelected(week) }
                            .background(
                                if (week == currentWeek)
                                    MaterialTheme.colorScheme.primaryContainer
                                else
                                    Color.Transparent
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "第$week 周",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (week == currentWeek)
                                MaterialTheme.colorScheme.onPrimaryContainer
                            else
                                MaterialTheme.colorScheme.onSurface
                        )
                        if (week == currentWeek) {
                            Spacer(modifier = Modifier.weight(1f))
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (week < totalWeeks) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDismiss()
            }) {
                Text("取消")
            }
        }
    )
}

/**
 * 信息行组件
 */
@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
