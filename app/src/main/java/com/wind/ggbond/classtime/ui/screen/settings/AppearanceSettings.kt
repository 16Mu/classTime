package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.SeedTheme
import com.wind.ggbond.classtime.ui.theme.ThemeMode
import com.wind.ggbond.classtime.ui.theme.ThemePreferences
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class AppearanceChoice(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色"), SCHEDULED("定时")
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
    val choice = when (preferences.mode) {
        ThemeMode.SYSTEM -> AppearanceChoice.SYSTEM
        ThemeMode.MANUAL -> if (preferences.manualDark) AppearanceChoice.DARK else AppearanceChoice.LIGHT
        ThemeMode.SCHEDULED -> AppearanceChoice.SCHEDULED
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("外观", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppearanceChoice.entries.forEach { item ->
                val selected = item == choice
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .selectable(selected, enabled = enabled, role = Role.RadioButton) {
                            when (item) {
                                AppearanceChoice.SYSTEM -> onModeChange(ThemeMode.SYSTEM)
                                AppearanceChoice.LIGHT -> onManualThemeChange(false)
                                AppearanceChoice.DARK -> onManualThemeChange(true)
                                AppearanceChoice.SCHEDULED -> onModeChange(ThemeMode.SCHEDULED)
                            }
                        }.padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(.72f)
                        .border(if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(14.dp)).padding(5.dp).clip(RoundedCornerShape(9.dp))) {
                        AppearancePreview(item, seedColor)
                        if (selected) Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(20.dp)
                            .background(MaterialTheme.colorScheme.onSurface, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.surface)
                        }
                    }
                    Text(item.label, style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (preferences.mode == ThemeMode.SCHEDULED) {
            val formatter = DateTimeFormatter.ofPattern("HH:mm")
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().testTag("dark-period").clickable(enabled = enabled) { editingPeriod = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Schedule, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("深色时段", style = MaterialTheme.typography.bodyMedium)
                        Text(preferences.darkStart.format(formatter) + " – " +
                            (if (preferences.darkEnd < preferences.darkStart) "次日 " else "") + preferences.darkEnd.format(formatter),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp))
                }
            }
        }
    }
    if (editingPeriod) DarkPeriodDialog(preferences, enabled, onDismiss = { editingPeriod = false }) { start, end ->
        onPeriodChange(start, end)
        editingPeriod = false
    }
}

/** 用同一个主题色绘制微型课表，明暗两半只用于系统和定时选项预览。 */
@Composable
private fun AppearancePreview(choice: AppearanceChoice, seedColor: Int) {
    val palette = remember(seedColor) { SeedTheme(seedColor) }
    Canvas(Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        fun drawSchedule(colors: ColorScheme) {
            drawRect(colors.background)
            val inset = width * .13f
            drawRoundRect(colors.onSurface.copy(alpha = .75f), Offset(inset, height * .13f),
                Size(width * .36f, height * .035f), CornerRadius(3.dp.toPx()))
            val gap = width * .06f
            val cellWidth = (width - inset * 2 - gap * 2) / 3
            repeat(3) { column ->
                drawRoundRect(colors.surfaceContainerHighest, Offset(inset + column * (cellWidth + gap), height * .25f),
                    Size(cellWidth, height * .55f), CornerRadius(2.dp.toPx()))
            }
            listOf(Triple(0, .28f, .19f), Triple(1, .43f, .27f), Triple(2, .29f, .28f)).forEachIndexed { index, (column, top, span) ->
                val color = listOf(colors.primaryContainer, colors.tertiaryContainer, colors.secondaryContainer)[index]
                drawRoundRect(color, Offset(inset + column * (cellWidth + gap), height * top),
                    Size(cellWidth, height * span), CornerRadius(2.dp.toPx()))
            }
            drawRoundRect(colors.onSurface.copy(alpha = .3f), Offset(width * .35f, height * .9f),
                Size(width * .3f, height * .025f), CornerRadius(3.dp.toPx()))
        }
        if (choice == AppearanceChoice.LIGHT) drawSchedule(palette.light)
        else if (choice == AppearanceChoice.DARK) drawSchedule(palette.dark)
        else {
            clipRect(right = width / 2) { drawSchedule(palette.light) }
            clipRect(left = width / 2) { drawSchedule(palette.dark) }
            if (choice == AppearanceChoice.SCHEDULED) {
                val center = Offset(width / 2, height * .52f)
                val radius = width * .19f
                drawCircle(palette.light.surface, radius, center)
                drawCircle(palette.light.onSurface, radius, center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))
                drawLine(palette.light.onSurface, center, center + Offset(0f, -radius * .58f), 1.4.dp.toPx())
                drawLine(palette.light.onSurface, center, center + Offset(radius * .44f, radius * .2f), 1.4.dp.toPx())
            }
        }
    }
}

@Composable
private fun DarkPeriodDialog(preferences: ThemePreferences, enabled: Boolean, onDismiss: () -> Unit,
    onSave: (LocalTime, LocalTime) -> Unit) {
    val formatter = DateTimeFormatter.ofPattern("HHmm")
    var startText by rememberSaveable { mutableStateOf(preferences.darkStart.format(formatter)) }
    var endText by rememberSaveable { mutableStateOf(preferences.darkEnd.format(formatter)) }
    fun parse(text: String): LocalTime? = if (text.length == 4) {
        val hour = text.take(2).toIntOrNull()
        val minute = text.takeLast(2).toIntOrNull()
        if (hour != null && minute != null && hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
    } else null
    val start = parse(startText)
    val end = parse(endText)
    val error = when {
        (startText.length == 4 && start == null) || (endText.length == 4 && end == null) -> "请输入有效的 24 小时时间"
        start != null && start == end -> "开始和结束时间不能相同"
        else -> null
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("深色时段", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PeriodTimeField(startText, { startText = it }, "开始", Modifier.weight(1f).testTag("period-start-input"), start == null && startText.length == 4)
                    PeriodTimeField(endText, { endText = it }, if (start != null && end != null && end < start) "结束 · 次日" else "结束",
                        Modifier.weight(1f).testTag("period-end-input"), end == null && endText.length == 4)
                }
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(enabled = enabled && start != null && end != null && error == null,
            onClick = { onSave(requireNotNull(start), requireNotNull(end)) },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface)) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) { Text("取消") } })
}

@Composable
private fun PeriodTimeField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier, invalid: Boolean) {
    OutlinedTextField(value = value, onValueChange = { onValueChange(it.filter(Char::isDigit).take(4)) },
        modifier = modifier, label = { Text(label) }, singleLine = true, isError = invalid,
        textStyle = MaterialTheme.typography.titleLarge,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.onSurface,
            focusedLabelColor = MaterialTheme.colorScheme.onSurface, cursorColor = MaterialTheme.colorScheme.onSurface),
        visualTransformation = VisualTransformation { text ->
            val formatted = if (text.length > 2) text.text.take(2) + ":" + text.text.drop(2) else text.text
            TransformedText(AnnotatedString(formatted), object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = if (offset > 2) offset + 1 else offset
                override fun transformedToOriginal(offset: Int) = if (offset > 2) offset - 1 else offset
            })
        })
}
