package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.ui.components.AppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.CourseColors
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.adjustColorForTheme
import com.wind.ggbond.classtime.util.CourseDisplayFormatter
import com.wind.ggbond.classtime.util.DateUtils
import com.wind.ggbond.classtime.util.WeekParser
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 与全应用暖纸墨色/壁纸动态主题对齐的表单输入框配色，避免暖浅色 primary 作为描边对比度偏低。
 */
@Composable
internal fun batchFieldColors(): TextFieldColors {
    val colors = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.onSurfaceVariant,
        unfocusedBorderColor = colors.outline,
        focusedLabelColor = colors.onSurfaceVariant,
        cursorColor = colors.onSurfaceVariant,
        errorLabelColor = colors.error,
        errorSupportingTextColor = colors.error
    )
}

@Composable
internal fun batchCardContainerColor(): Color {
    val colors = MaterialTheme.colorScheme
    return if (LocalWallpaperEnabled.current) {
        colors.surfaceContainerLow.copy(alpha = 0.86f)
    } else {
        colors.surfaceContainerLow
    }
}

@Composable
internal fun batchCardBorder(hasHardConflict: Boolean): BorderStroke {
    val colors = MaterialTheme.colorScheme
    val immersive = LocalWallpaperEnabled.current
    return if (hasHardConflict) {
        BorderStroke(1.dp, colors.error.copy(alpha = 0.6f))
    } else {
        BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = if (immersive) 0.5f else 0.38f))
    }
}

/**
 * 批量添加课程页的单门课程可展开卡片。
 * 视觉严格遵循应用现代扁平无阴影暖色表面层级与壁纸透明体系，
 * 保留完整的单次入场滑入、弹簧按压、三段联动展开/收缩与时间段入场动效。
 */
@Composable
internal fun BatchCourseCard(
    course: BatchCourseItem,
    courseColorHex: String?,
    classTimeMap: Map<Int, ClassTime>,
    slotConflicts: Map<Long, ConflictInfo>,
    isJustInserted: Boolean,
    animatingSlotId: Long?,
    haptic: AppHapticFeedback,
    onToggleExpanded: () -> Unit,
    onEditCourse: () -> Unit,
    onDeleteCourse: () -> Unit,
    onAddTimeSlot: () -> Unit,
    onEditTimeSlot: (TimeSlot) -> Unit,
    onDeleteTimeSlot: (TimeSlot) -> Unit,
    onCourseEntranceFinished: () -> Unit,
    onSlotEntranceFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val isDark = colors.background.luminance() < 0.5f

    val accentColor = remember(course.courseName, courseColorHex, isDark) {
        val raw = if (!courseColorHex.isNullOrBlank()) {
            runCatching { Color(android.graphics.Color.parseColor(courseColorHex)) }.getOrElse {
                CourseColors[abs(course.courseName.hashCode()) % CourseColors.size]
            }
        } else {
            CourseColors[abs(course.courseName.hashCode()) % CourseColors.size]
        }
        adjustColorForTheme(raw, isDark)
    }

    // 仅针对新插入卡片执行一次顶部滑入+淡入，避免 LazyColumn 滚动回收时重复播放
    val entranceProgress = remember(course.id) {
        Animatable(if (isJustInserted) 0f else 1f)
    }
    LaunchedEffect(course.id, isJustInserted) {
        if (isJustInserted && entranceProgress.value < 1f) {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = 220f
                )
            )
            onCourseEntranceFinished()
        } else if (!isJustInserted && entranceProgress.value < 1f) {
            entranceProgress.snapTo(1f)
        }
    }

    var isPressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "batchCardPressScale"
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (course.isExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = 0.7f,
            stiffness = 150f
        ),
        label = "batchCardArrowRotation"
    )

    val hardConflictCount = remember(course.timeSlots, slotConflicts) {
        course.timeSlots.count { slotConflicts[it.id]?.conflictType?.isBatchInternal == true }
    }
    val scheduleOverlapCount = remember(course.timeSlots, slotConflicts) {
        course.timeSlots.count { slotConflicts[it.id]?.conflictType == ConflictType.SCHEDULE_CONFLICT }
    }
    val needsTimeSlots = course.timeSlots.isEmpty()
    val slideOffsetPx = with(density) { (-22).dp.toPx() }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = entranceProgress.value
                alpha = p.coerceIn(0f, 1f)
                translationY = slideOffsetPx * (1f - p)
                val combinedScale = pressScale * (0.97f + 0.03f * p)
                scaleX = combinedScale
                scaleY = combinedScale
            },
        shape = RoundedCornerShape(16.dp),
        color = batchCardContainerColor(),
        border = batchCardBorder(hasHardConflict = hardConflictCount > 0),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 卡片头部：克制色条 + 标题/元信息 + 状态提示 + 展开箭头（无拥挤图标堆砌）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .pointerInput(course.id) {
                        detectTapGestures(
                            onPress = {
                                isPressed = true
                                tryAwaitRelease()
                                isPressed = false
                            },
                            onTap = {
                                haptic.tick()
                                onToggleExpanded()
                            }
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (hardConflictCount > 0) colors.error else accentColor)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = course.courseName.ifBlank { "未命名课程" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val metaParts = buildList {
                        if (course.teacher.isNotBlank()) add(course.teacher)
                        if (course.defaultClassroom.isNotBlank()) add(course.defaultClassroom)
                        course.credit?.let {
                            CourseDisplayFormatter.formatCredit(it).takeIf(String::isNotEmpty)?.let(::add)
                        }
                        course.courseType?.takeIf(String::isNotBlank)?.let(::add)
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 状态展示：硬冲突用 errorContainer，待设时段/旧课表重叠用柔和 tertiaryContainer，正常态用简洁文本
                    when {
                        hardConflictCount > 0 -> {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.errorContainer
                            ) {
                                Text(
                                    text = "${course.timeSlots.size} 个时段 · $hardConflictCount 处冲突",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        needsTimeSlots -> {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.tertiaryContainer
                            ) {
                                Text(
                                    text = "待添加时间段",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        scheduleOverlapCount > 0 -> {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.tertiaryContainer
                            ) {
                                Text(
                                    text = "${course.timeSlots.size} 个时段 · 与当前课表重叠",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = "${course.timeSlots.size} 个时间段",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = if (course.isExpanded) "收起" else "展开",
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = arrowRotation },
                    tint = colors.onSurfaceVariant
                )
            }

            // 可展开内容区（弹簧展开/收缩动画）
            AnimatedVisibility(
                visible = course.isExpanded,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = 160f
                    ),
                    expandFrom = Alignment.Top
                ) + fadeIn(
                    animationSpec = spring(
                        dampingRatio = 1f,
                        stiffness = 200f
                    )
                ),
                exit = shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = 0.94f,
                        stiffness = 210f
                    ),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(
                    animationSpec = tween(durationMillis = 150)
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.outlineVariant.copy(alpha = 0.45f)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 展开区操作行：将编辑/移除收口到展开态，保证折叠行清爽且触控目标充足
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "上课时间",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    haptic.click()
                                    onEditCourse()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("编辑", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = {
                                    haptic.tick()
                                    onDeleteCourse()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("移除", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (course.note.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Notes,
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = course.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (needsTimeSlots) {
                            Text(
                                text = "还没有设置上课时间，点击下方按钮设置星期、节次与周次",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )

                            FilledTonalButton(
                                onClick = {
                                    haptic.click()
                                    onAddTimeSlot()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.secondaryContainer,
                                    contentColor = colors.onSecondaryContainer
                                )
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("添加时间段", fontWeight = FontWeight.Medium)
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                course.timeSlots.forEachIndexed { index, slot ->
                                    key(slot.id) {
                                        if (index > 0) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = colors.outlineVariant.copy(alpha = 0.38f)
                                            )
                                        }
                                        BatchTimeSlotRow(
                                            slot = slot,
                                            defaultClassroom = course.defaultClassroom,
                                            classTimeMap = classTimeMap,
                                            conflict = slotConflicts[slot.id],
                                            isJustInserted = slot.id == animatingSlotId,
                                            haptic = haptic,
                                            onClick = { onEditTimeSlot(slot) },
                                            onDelete = { onDeleteTimeSlot(slot) },
                                            onEntranceFinished = { onSlotEntranceFinished(slot.id) }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            FilledTonalButton(
                                onClick = {
                                    haptic.click()
                                    onAddTimeSlot()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.secondaryContainer.copy(alpha = 0.72f),
                                    contentColor = colors.onSecondaryContainer
                                )
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("添加时间段", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchTimeSlotRow(
    slot: TimeSlot,
    defaultClassroom: String,
    classTimeMap: Map<Int, ClassTime>,
    conflict: ConflictInfo?,
    isJustInserted: Boolean,
    haptic: AppHapticFeedback,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onEntranceFinished: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { (-14).dp.toPx() }

    val progress = remember(slot.id) {
        Animatable(if (isJustInserted) 0f else 1f)
    }
    LaunchedEffect(slot.id, isJustInserted) {
        if (isJustInserted && progress.value < 1f) {
            launch {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = 240f
                    )
                )
                onEntranceFinished()
            }
        } else if (!isJustInserted && progress.value < 1f) {
            progress.snapTo(1f)
        }
    }

    val room = slot.classroom.ifBlank { defaultClassroom }
    val weeksText = if (slot.customWeeks.isEmpty()) "未设置周次" else WeekParser.formatWeekList(slot.customWeeks)
    val sectionLabel = CourseDisplayFormatter.formatSectionRange(slot.startSection, slot.sectionCount)
    val customClockText = CourseDisplayFormatter.formatClockRange(slot.customStartTime, slot.customEndTime)
    val mappedClockText = if (customClockText == null) {
        CourseDisplayFormatter.formatClockRange(
            classTimeMap[slot.startSection]?.startTime,
            classTimeMap[slot.endSection]?.endTime
        )
    } else null

    val isHardConflict = conflict?.conflictType?.isBatchInternal == true
    val isScheduleOverlap = conflict?.conflictType == ConflictType.SCHEDULE_CONFLICT

    val rowBackground = when {
        isHardConflict -> colors.errorContainer.copy(alpha = 0.42f)
        isScheduleOverlap -> colors.tertiaryContainer.copy(alpha = 0.42f)
        else -> Color.Transparent
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = progress.value
                alpha = p.coerceIn(0f, 1f)
                translationY = slideOffsetPx * (1f - p)
                scaleY = 0.94f + 0.06f * p
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                haptic.click()
                onClick()
            },
        shape = RoundedCornerShape(10.dp),
        color = rowBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (conflict != null) 10.dp else 2.dp,
                    end = 2.dp,
                    top = 10.dp,
                    bottom = 10.dp
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val dayBg = when {
                            isHardConflict -> colors.errorContainer
                            isScheduleOverlap -> colors.tertiaryContainer
                            else -> colors.secondaryContainer
                        }
                        val dayFg = when {
                            isHardConflict -> colors.onErrorContainer
                            isScheduleOverlap -> colors.onTertiaryContainer
                            else -> colors.onSecondaryContainer
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = dayBg
                        ) {
                            Text(
                                text = DateUtils.getDayOfWeekName(slot.dayOfWeek).ifEmpty { "周${slot.dayOfWeek}" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = dayFg,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }

                        Text(
                            text = sectionLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )

                        if (customClockText != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.tertiaryContainer
                            ) {
                                Text(
                                    text = "自定义 $customClockText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else if (mappedClockText != null) {
                            Text(
                                text = mappedClockText,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                    }

                    val secondaryInfo = listOf(weeksText, room)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    Text(
                        text = secondaryInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (slot.customWeeks.isEmpty()) colors.error else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = {
                        haptic.tick()
                        onDelete()
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "移除时间段",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (conflict != null) {
                val warnColor = if (isHardConflict) colors.error else colors.onTertiaryContainer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = warnColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = conflict.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = warnColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
