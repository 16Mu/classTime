package com.wind.ggbond.classtime.ui.screen.course.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.screen.coursecolor.CourseColorPresets
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors

@Composable
fun AdvancedSettingsSection(
    selectedColor: String, onColorChange: (String) -> Unit, onShowColorPicker: () -> Unit,
    reminderEnabled: Boolean, onReminderEnabledChange: (Boolean) -> Unit,
    reminderMinutes: Int, onReminderMinutesChange: (Int) -> Unit,
    credit: Float, onCreditChange: (Float) -> Unit, note: String, onNoteChange: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val fieldColors = glassOutlinedTextFieldColors()
    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("高级选项", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "收起" else "展开")
            }
            if (expanded) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("课程颜色", Modifier.weight(1f))
                    TextButton(onClick = { onColorChange("") }) { Text("自动") }
                    TextButton(onClick = onShowColorPicker) { Text("自定义") }
                }
                CourseColorPresets(selectedColor, onColorChange)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("课程提醒", Modifier.weight(1f))
                    Switch(reminderEnabled, onReminderEnabledChange)
                }
                if (reminderEnabled) {
                    var minutes by remember(reminderMinutes) { mutableStateOf(reminderMinutes.toString()) }
                    OutlinedTextField(
                        minutes, { value ->
                            minutes = value
                            value.toIntOrNull()?.takeIf { it in 0..1440 }?.let(onReminderMinutesChange)
                        },
                        label = { Text("提前提醒") },
                        suffix = { Text("分钟") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                var creditText by remember(credit) { mutableStateOf(if (credit > 0) credit.toString() else "") }
                OutlinedTextField(
                    creditText, { value ->
                        creditText = value
                        if (value.isBlank()) onCreditChange(0f) else value.toFloatOrNull()?.takeIf { it.isFinite() && it >= 0 }?.let(onCreditChange)
                    },
                    label = { Text("学分") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    note, onNoteChange,
                    label = { Text("备注") },
                    minLines = 2,
                    maxLines = 5,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

fun toHexString(color: Color): String = "#%02X%02X%02X".format((color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
