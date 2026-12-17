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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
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
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class AppearanceChoice(
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    SYSTEM("跟随系统", "自动同步系统", Icons.Outlined.BrightnessAuto),
    LIGHT("浅色", "始终明亮清晰", Icons.Outlined.LightMode),
    DARK("深色", "低光舒适护眼", Icons.Outlined.DarkMode),
    SCHEDULED("定时", "按时段自动切换", Icons.Outlined.Schedule),
}

@Composable
internal fun AppearanceSettings(
    preferences: ThemePreferences,
    seedColor: Int,
    enabled: Boolean,
    onModeChange: (ThemeMode) -> Unit,
    onManualThemeChange: (Boolean) -> Unit,
    onPeriodChange: (LocalTime, LocalTime) -> Unit,
) {
    var editingPeriod by rememberSaveable { mutableStateOf(false) }
    val haptic = rememberAppHapticFeedback()
    val choice = when (preferences.mode) {
        ThemeMode.SYSTEM -> AppearanceChoice.SYSTEM
        ThemeMode.MANUAL -> if (preferences.manualDark) AppearanceChoice.DARK else AppearanceChoice.LIGHT
        ThemeMode.SCHEDULED -> AppearanceChoice.SCHEDULED
    }
    val cardContainer = settingsSectionContainerColor()
    val cardBorder = settingsSectionBorderColor()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardContainer,
        border = BorderStroke(0.5.dp, cardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Contrast,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "外观",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = choice.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(seedColor))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppearanceChoice.entries.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { item ->
                            val selected = item == choice
                            AppearanceModeTile(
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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dark-period")
                                .clickable(enabled = enabled) {
                                    haptic.click()
                                    editingPeriod = true
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "深色时段",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = periodText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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
private fun AppearanceModeTile(
    item: AppearanceChoice,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f)
        },
        label = "modeTileContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        },
        label = "modeTileBorder",
    )
    val iconBg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
        },
        label = "modeTileIconBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "modeTileIconTint",
    )

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconTint,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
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

    AlertDialog(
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
