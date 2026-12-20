package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionCountConfigScreen(
    navController: NavController,
    viewModel: ClassTimeConfigViewModel = hiltViewModel(),
    settings: SettingsViewModel = hiltViewModel(),
) {
    val morningSectionCount by viewModel.morningSections.collectAsState()
    val afternoonSectionCount by viewModel.afternoonSections.collectAsState()
    val showMorningSectionsDialog by viewModel.showMorningSectionsDialog.collectAsState()
    val showAfternoonSectionsDialog by viewModel.showAfternoonSectionsDialog.collectAsState()
    val displayMode by viewModel.displayMode.collectAsState()
    val focus by settings.compactModeEnabled.collectAsState()
    val currentSchedule by viewModel.currentSchedule.collectAsState()
    val maxCourseSection by viewModel.maxCourseSection.collectAsState()
    val sectionWarning by viewModel.sectionWarning.collectAsState()
    val haptic = rememberAppHapticFeedback()
    
    val totalSections = morningSectionCount + afternoonSectionCount
    
    Scaffold(
        topBar = {
            TopAppBar(
                colors = com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors(),
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("课表设置") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (sectionWarning != null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(sectionWarning!!, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item {
                Text(
                    currentSchedule?.name?.let { "$it · 每天节次" } ?: "每天节次",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp).semantics { heading() },
                )
                val cardBg = if (LocalWallpaperEnabled.current) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.84f)
                    else MaterialTheme.colorScheme.surfaceContainerLow
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    Column {
                        SectionSettingRow("上午节次", morningSectionCount) {
                            haptic.click()
                            viewModel.showMorningSectionsDialog()
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        SectionSettingRow("下午节次", afternoonSectionCount) {
                            haptic.click()
                            viewModel.showAfternoonSectionsDialog()
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("每天总节次", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                                Text(
                                    "$totalSections 节",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "课程表显示模式",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 8.dp).semantics { heading() },
                )
                val cardBg = if (LocalWallpaperEnabled.current) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.84f)
                    else MaterialTheme.colorScheme.surfaceContainerLow
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("课程聚焦", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Switch(checked = focus, onCheckedChange = {
                                haptic.tick()
                                settings.updateCompactModeEnabled(it)
                            })
                        }
                        TimetableDisplayModeSelector(adaptive = displayMode, focus = focus,
                            onModeSelected = {
                                haptic.tick()
                                viewModel.updateDisplayMode(it)
                            })
                    }
                }
            }
        }
    }
    
    // 上午节次数编辑对话框
    if (showMorningSectionsDialog) {
        SectionCountDialog(
            title = "设置上午节次数",
            currentSections = morningSectionCount,
            minSections = maxOf(0, maxCourseSection - afternoonSectionCount),
            maxCourseSection = maxCourseSection,
            otherSections = afternoonSectionCount,
            onDismiss = { viewModel.hideMorningSectionsDialog() },
            onConfirm = { sections ->
                haptic.confirm()
                viewModel.updateMorningSections(sections)
                viewModel.hideMorningSectionsDialog()
            }
        )
    }
    
    // 下午节次数编辑对话框
    if (showAfternoonSectionsDialog) {
        SectionCountDialog(
            title = "设置下午节次数",
            currentSections = afternoonSectionCount,
            minSections = maxOf(0, maxCourseSection - morningSectionCount),
            maxCourseSection = maxCourseSection,
            otherSections = morningSectionCount,
            onDismiss = { viewModel.hideAfternoonSectionsDialog() },
            onConfirm = { sections ->
                haptic.confirm()
                viewModel.updateAfternoonSections(sections)
                viewModel.hideAfternoonSectionsDialog()
            }
        )
    }
}

@Composable
private fun SectionSettingRow(label: String, value: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Text(
                "$value 节",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}
