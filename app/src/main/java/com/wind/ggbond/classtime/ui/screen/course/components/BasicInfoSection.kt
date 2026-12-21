package com.wind.ggbond.classtime.ui.screen.course.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDropdownMenu
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import com.wind.ggbond.classtime.util.DateUtils
import com.wind.ggbond.classtime.util.WeekParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasicInfoSection(
    courseName: String, onCourseNameChange: (String) -> Unit,
    teacher: String, onTeacherChange: (String) -> Unit,
    classroom: String, onClassroomChange: (String) -> Unit,
    dayOfWeek: Int, onDayOfWeekChange: (Int) -> Unit,
    startSection: Int, onStartSectionChange: (Int) -> Unit,
    sectionCount: Int, onSectionCountChange: (Int) -> Unit,
    selectedWeeks: Set<Int>, onShowWeekSelector: () -> Unit
) {
    val fieldColors = glassOutlinedTextFieldColors()
    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                courseName, onCourseNameChange,
                label = { Text("课程名称") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = fieldColors
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val narrow = maxWidth < 300.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f
                if (narrow) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        teacher, onTeacherChange,
                        label = { Text("教师") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        classroom, onClassroomChange,
                        label = { Text("教室") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = fieldColors
                    )
                } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        teacher, onTeacherChange,
                        label = { Text("教师") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        classroom, onClassroomChange,
                        label = { Text("教室") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = fieldColors
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
            ChoiceField(
                "星期", DateUtils.getDayOfWeekName(dayOfWeek), (1..7).toList(), DateUtils::getDayOfWeekName,
                onDayOfWeekChange, Modifier.fillMaxWidth()
            )
            val end = startSection + sectionCount - 1
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChoiceField(
                    "开始节次", "第 $startSection 节", (1..24).toList(), { "第 $it 节" }, { value ->
                        onSectionCountChange((end - value + 1).coerceIn(1, 12))
                        onStartSectionChange(value)
                    }, Modifier.weight(1f)
                )
                ChoiceField(
                    "结束节次", "第 $end 节", (startSection..minOf(24, startSection + 11)).toList(), { "第 $it 节" },
                    { onSectionCountChange(it - startSection + 1) }, Modifier.weight(1f)
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onShowWeekSelector)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("上课周次", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (selectedWeeks.isEmpty()) "选择周次" else WeekParser.formatWeekList(selectedWeeks.sorted()),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(Icons.Default.ChevronRight, null)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceField(
    label: String, value: String, options: List<Int>, display: (Int) -> String,
    onSelect: (Int) -> Unit, modifier: Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, { expanded = it }, modifier) {
        OutlinedTextField(
            value, {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            colors = glassOutlinedTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        AppGlassDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            matchAnchorWidth = true
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(display(option)) },
                    onClick = { onSelect(option); expanded = false }
                )
            }
        }
    }
}
