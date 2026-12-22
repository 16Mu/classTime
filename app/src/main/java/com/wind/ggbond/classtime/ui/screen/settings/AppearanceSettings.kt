package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.ThemeMode
import com.wind.ggbond.classtime.ui.theme.ThemePreferences
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class AppearanceChoice(
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    SYSTEM("跟随系统", "自动同步系统明暗外观", Icons.Outlined.BrightnessAuto),
    LIGHT("浅色", "始终保持明亮清晰界面", Icons.Outlined.LightMode),
    DARK("深色", "低光环境烟熏护眼适配", Icons.Outlined.DarkMode),
    SCHEDULED("定时", "按自定义时段自动切换深浅色", Icons.Outlined.Schedule),
}

@Composable
internal fun AppearanceSettings(
    preferences: ThemePreferences,
    seedColor: Int,
    enabled: Boolean,
    onModeChange: (ThemeMode) -> Unit,
    onManualThemeChange: (Boolean) -> Unit,
    onPeriodChange: (LocalTime, LocalTime) -> Unit,
    onOpenCourseColors: (() -> Unit)? = null,
) {
    var editingPeriod by rememberSaveable { mutableStateOf(false) }
    val haptic = rememberAppHapticFeedback()
    val choice = when (preferences.mode) {
        ThemeMode.SYSTEM -> AppearanceChoice.SYSTEM
        ThemeMode.MANUAL -> if (preferences.manualDark) AppearanceChoice.DARK else AppearanceChoice.LIGHT
        ThemeMode.SCHEDULED -> AppearanceChoice.SCHEDULED
    }

    GlassPanelSurface(
        shape = RoundedCornerShape(20.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        borderWhenFlat = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Contrast,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "明暗外观",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = choice.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(seedColor)),
                )
            }

            // 紧凑单行 4 选 1 胶囊分段（高度 ~56dp，较原 2×2 双行大磁贴节省 ~80dp）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppearanceChoice.entries.forEach { item ->
                    val selected = item == choice
                    CompactAppearanceChip(
                        item = item,
                        selected = selected,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            when (item) {
                                AppearanceChoice.SYSTEM -> onModeChange(ThemeMode.SYSTEM)
                                AppearanceChoice.LIGHT -> onManualThemeChange(false)
                                AppearanceChoice.DARK -> onManualThemeChange(true)
                                AppearanceChoice.SCHEDULED -> onModeChange(ThemeMode.SCHEDULED)
                            }
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = preferences.mode == ThemeMode.SCHEDULED,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
                val periodText = preferences.darkStart.format(formatter) + " – " +
                    (if (preferences.darkEnd < preferences.darkStart) "次日 " else "") +
                    preferences.darkEnd.format(formatter)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dark-period")
                                .clickable(enabled = enabled) {
                                    haptic.click()
                                    editingPeriod = true
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "深色时段",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = periodText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (onOpenCourseColors != null) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = enabled) {
                            haptic.click()
                            onOpenCourseColors()
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "课程颜色方案",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "自定义预设色系、随机配色或单门课程调色",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (editingPeriod) {
        DarkPeriodDialog(
            preferences = preferences,
            enabled = enabled,
            onDismiss = { editingPeriod = false },
            onSave = { start, end ->
                onPeriodChange(start, end)
                editingPeriod = false
            },
        )
    }
}

@Composable
private fun CompactAppearanceChip(
    item: AppearanceChoice,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.38f)
        },
        label = "compactAppearanceContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        },
        label = "compactAppearanceBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "compactAppearanceContent",
    )

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun settingsSectionContainerColor(): Color {
    val immersive = LocalWallpaperEnabled.current
    return if (immersive) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
}

@Composable
internal fun settingsSectionBorderColor(): Color {
    val immersive = LocalWallpaperEnabled.current
    return MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (immersive) 0.5f else 0.35f)
}

private val darkPeriodPresets = listOf(
    "22:00–07:00" to ("2200" to "0700"),
    "21:00–06:30" to ("2100" to "0630"),
    "19:00–07:00" to ("1900" to "0700"),
)

@Composable
private fun DarkPeriodDialog(
    preferences: ThemePreferences,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (LocalTime, LocalTime) -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    val formatter = remember { DateTimeFormatter.ofPattern("HHmm") }
    var startText by rememberSaveable { mutableStateOf(preferences.darkStart.format(formatter)) }
    var endText by rememberSaveable { mutableStateOf(preferences.darkEnd.format(formatter)) }

    fun parse(text: String): LocalTime? = if (text.length == 4) {
        val hour = text.take(2).toIntOrNull()
        val minute = text.takeLast(2).toIntOrNull()
        if (hour != null && minute != null && hour in 0..23 && minute in 0..59) {
            LocalTime.of(hour, minute)
        } else null
    } else null

    val start = parse(startText)
    val end = parse(endText)
    val error = when {
        (startText.length == 4 && start == null) || (endText.length == 4 && end == null) -> "请输入有效的 24 小时时间"
        start != null && start == end -> "开始和结束时间不能相同"
        else -> null
    }
    val durationLabel = remember(start, end, error) {
        if (start != null && end != null && error == null) {
            val raw = Duration.between(start, end)
            val duration = if (raw.isNegative) raw.plusHours(24) else raw
            val hours = duration.toHours()
            val minutes = duration.toMinutes() % 60
            if (minutes == 0L) "深色模式将持续 $hours 小时" else "深色模式将持续 ${hours} 小时 ${minutes} 分钟"
        } else null
    }

    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
        title = { Text("深色时段", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PeriodTimeField(
                        value = startText,
                        onValueChange = { startText = it },
                        label = "开始",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("period-start-input"),
                        invalid = start == null && startText.length == 4,
                    )
                    PeriodTimeField(
                        value = endText,
                        onValueChange = { endText = it },
                        label = if (start != null && end != null && end < start) "结束 · 次日" else "结束",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("period-end-input"),
                        invalid = end == null && endText.length == 4,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    darkPeriodPresets.forEach { (label, pair) ->
                        val active = startText == pair.first && endText == pair.second
                        FilterChip(
                            selected = active,
                            onClick = {
                                haptic.tick()
                                startText = pair.first
                                endText = pair.second
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                when {
                    error != null -> Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    durationLabel != null -> Text(
                        text = durationLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = enabled && start != null && end != null && error == null,
                onClick = { onSave(requireNotNull(start), requireNotNull(end)) },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                haptic.click()
                onDismiss()
            }) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun PeriodTimeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    invalid: Boolean,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(4)) },
        modifier = modifier,
        label = { Text(label) },
        singleLine = true,
        isError = invalid,
        textStyle = MaterialTheme.typography.titleLarge,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        colors = glassOutlinedTextFieldColors(),
        visualTransformation = VisualTransformation { text ->
            val formatted = if (text.length > 2) text.text.take(2) + ":" + text.text.drop(2) else text.text
            TransformedText(
                AnnotatedString(formatted),
                object : OffsetMapping {
                    override fun originalToTransformed(offset: Int) = if (offset > 2) offset + 1 else offset
                    override fun transformedToOriginal(offset: Int) = if (offset > 2) offset - 1 else offset
                },
            )
        },
    )
}
