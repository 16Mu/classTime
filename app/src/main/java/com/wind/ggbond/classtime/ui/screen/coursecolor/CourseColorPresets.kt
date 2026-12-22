package com.wind.ggbond.classtime.ui.screen.coursecolor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground

internal val manualCoursePresets = listOf(
    "#A2C3ED", "#99CDCE", "#AECE8D", "#F2C473", "#F3AAAA", "#DDB5EA",
    "#72A0D5", "#68AAA5", "#80A963", "#D6A145", "#D98087", "#A487CD"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseColorPresets(selected: String, onSelect: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), maxItemsInEachRow = 6) {
        manualCoursePresets.forEachIndexed { index, hex ->
            val color = Color(android.graphics.Color.parseColor(hex))
            val checked = selected.equals(hex, true)
            Box(Modifier.size(48.dp).selectable(checked, role = Role.RadioButton) { onSelect(hex) }
                .semantics { contentDescription = "预设颜色 ${index + 1} $hex" }.padding(6.dp)
                .background(color, CircleShape)
                .border(if (checked) 2.dp else 0.dp, if (checked) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center) {
                if (checked) Icon(Icons.Default.Check, null, tint = contentColorForBackground(color), modifier = Modifier.size(20.dp))
            }
        }
    }
}
