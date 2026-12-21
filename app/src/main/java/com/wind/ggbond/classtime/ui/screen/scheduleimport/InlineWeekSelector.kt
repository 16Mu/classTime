package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.screen.course.components.SelectionMode
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassOverlayPopup
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassChromeSurface
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import com.wind.ggbond.classtime.util.WeekParser

@Composable
fun InlineWeekSelector(
    selectedWeeks: List<Int>,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit,
    maxWeeks: Int = 20
) {
    var tempSelectedWeeks by remember { mutableStateOf(selectedWeeks.toSet()) }
    var selectionMode by remember { mutableStateOf(SelectionMode.MANUAL) }
    var pasteInputText by remember { mutableStateOf("") }
    var parseResultText by remember { mutableStateOf("") }
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val density = LocalDensity.current
    val marginPx = with(density) { 16.dp.roundToPx() }
    val topOffsetPx = with(density) { 72.dp.roundToPx() }
    val panelShape = RoundedCornerShape(16.dp)

    val panelContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "选择周次",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "已选 ${tempSelectedWeeks.size} 周",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectionMode == SelectionMode.ALL,
                    onClick = {
                        selectionMode = SelectionMode.ALL
                        tempSelectedWeeks = (1..maxWeeks).toSet()
                    },
                    label = { Text("全选", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = selectionMode == SelectionMode.ODD,
                    onClick = {
                        selectionMode = SelectionMode.ODD
                        tempSelectedWeeks = (1..maxWeeks).filter { it % 2 == 1 }.toSet()
                    },
                    label = { Text("单周", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = selectionMode == SelectionMode.EVEN,
                    onClick = {
                        selectionMode = SelectionMode.EVEN
                        tempSelectedWeeks = (1..maxWeeks).filter { it % 2 == 0 }.toSet()
                    },
                    label = { Text("双周", style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = tempSelectedWeeks.isEmpty(),
                    onClick = {
                        selectionMode = SelectionMode.MANUAL
                        tempSelectedWeeks = emptySet()
                    },
                    label = { Text("清空", style = MaterialTheme.typography.labelSmall) }
                )
            }

            val columns = 5
            val rows = (maxWeeks + columns - 1) / columns

            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(scrollState)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (row in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (col in 0 until columns) {
                                val week = row * columns + col + 1
                                if (week <= maxWeeks) {
                                    val isSelected = tempSelectedWeeks.contains(week)
                                    Surface(
                                        onClick = {
                                            tempSelectedWeeks = if (isSelected) {
                                                tempSelectedWeeks - week
                                            } else {
                                                tempSelectedWeeks + week
                                            }
                                            selectionMode = SelectionMode.MANUAL
                                        },
                                        modifier = Modifier.weight(1f).aspectRatio(1f),
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected)
                                            MaterialTheme.colorScheme.primary
                                        else
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isGlass) 0.55f else 1f)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = week.toString(),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected)
                                                    MaterialTheme.colorScheme.onPrimary
                                                else
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = pasteInputText,
                onValueChange = { newText ->
                    pasteInputText = newText
                    if (newText.isNotBlank()) {
                        val parsedWeeks = WeekParser.parseWeekExpression(newText)
                        val validWeeks = parsedWeeks.filter { it in 1..maxWeeks }
                        parseResultText = if (validWeeks.isNotEmpty())
                            "识别: ${validWeeks.size}周"
                        else
                            "未识别到有效周次"
                    } else {
                        parseResultText = ""
                    }
                },
                label = { Text("粘贴表达式", style = MaterialTheme.typography.labelSmall) },
                placeholder = { Text("例如: 1-8周", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                shape = RoundedCornerShape(10.dp),
                colors = glassOutlinedTextFieldColors(),
                trailingIcon = {
                    if (pasteInputText.isNotBlank()) {
                        IconButton(onClick = {
                            val parsedWeeks = WeekParser.parseWeekExpression(pasteInputText)
                            val validWeeks = parsedWeeks.filter { it in 1..maxWeeks }
                            if (validWeeks.isNotEmpty()) {
                                tempSelectedWeeks = validWeeks.toSet()
                                selectionMode = SelectionMode.MANUAL
                            }
                        }, modifier = Modifier.size(18.dp)) {
                            Icon(Icons.Default.Check, "应用", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                supportingText = if (parseResultText.isNotEmpty()) {
                    { Text(parseResultText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                } else null
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("取消", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onConfirm(tempSelectedWeeks.toList().sorted()) },
                    enabled = tempSelectedWeeks.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text("确定", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    AppGlassOverlayPopup(
        onDismissRequest = onDismiss,
        positionProvider = { hostSize, contentSize ->
            val x = ((hostSize.width - contentSize.width) / 2)
                .coerceIn(marginPx, (hostSize.width - contentSize.width - marginPx).coerceAtLeast(marginPx))
            val y = ((hostSize.height - contentSize.height) / 2)
                .coerceIn(topOffsetPx, (hostSize.height - contentSize.height - marginPx).coerceAtLeast(topOffsetPx))
            IntOffset(x, y)
        },
    ) {
        if (isGlass) {
            Box(
                modifier = Modifier
                    .width(320.dp)
                    .wrapContentHeight()
                    .glassChromeSurface(
                        role = GlassSurfaceRole.DIALOG_PANEL,
                        shape = panelShape,
                        useOverlayBackdrop = true,
                        symmetricLens = true,
                        drawRim = true,
                    ),
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    panelContent()
                }
            }
        } else {
            GlassPanelSurface(
                modifier = Modifier
                    .width(320.dp)
                    .wrapContentHeight(),
                shape = panelShape,
                tier = GlassPanelTier.REAL_GLASS,
                role = GlassSurfaceRole.DIALOG_PANEL,
                tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                borderWhenFlat = true,
                shadowElevation = 8.dp,
            ) {
                panelContent()
            }
        }
    }
}
