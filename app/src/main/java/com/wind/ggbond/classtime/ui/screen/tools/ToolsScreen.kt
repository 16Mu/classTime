package com.wind.ggbond.classtime.ui.screen.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.service.contract.IDataExporter
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.components.PreferenceIcon
import com.wind.ggbond.classtime.ui.components.PreferenceItemText
import com.wind.ggbond.classtime.ui.components.PreferenceNavigationItem
import com.wind.ggbond.classtime.ui.components.PreferenceSectionTitle
import com.wind.ggbond.classtime.ui.screen.settings.ExportResultDialog
import com.wind.ggbond.classtime.ui.screen.settings.SettingsViewModel
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalBottomBarClearance
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassBackdropHost
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassScrollableContentSource
import com.wind.ggbond.classtime.widget.WidgetPinHelper
import com.wind.ggbond.classtime.widget.WidgetPinHelper.WidgetType

@Composable
fun ToolsScreen(
    navController: NavController,
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val widgetScope = rememberCoroutineScope()
    var pinning by remember { mutableStateOf(false) }
    var fallbackGuide by remember { mutableStateOf<WidgetType?>(null) }

    fun handleWidgetPin(widgetType: WidgetType) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (pinning) return
        pinning = true
        widgetScope.launch {
            try { if (!WidgetPinHelper.requestPinWidget(context, widgetType)) fallbackGuide = widgetType }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { snackbarHostState.showSnackbar(e.message ?: "无法生成小组件预览") }
            finally { pinning = false }
        }
    }

    LaunchedEffect(Unit) {
        settingsViewModel.messageEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun open(screen: Screen) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        navController.navigate(screen.route)
    }

    val bottomClearance = LocalBottomBarClearance.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomClearance),
            )
        },
        topBar = {
            GlassTopAppBar(
                title = { Text("工具") },
            )
        }
    ) { padding ->
        ToolsContent(
            modifier = Modifier.padding(padding),
            onOpen = ::open,
            onExport = { format ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                settingsViewModel.exportSchedule(format)
            },
            onShare = { settingsViewModel.shareExportedFile(IDataExporter.ExportFormat.JSON) },
            onPinWidget = ::handleWidgetPin,
        )
    }

    val exportResult by settingsViewModel.exportResult.collectAsState()
    exportResult?.let { result ->
        ExportResultDialog(
            result = result,
            onDismiss = { settingsViewModel.clearExportResult() },
            onShare = result.fileUri?.let { uri ->
                { settingsViewModel.shareFile(uri) }
            }
        )
    }

    fallbackGuide?.let { widget ->
        AppGlassAlertDialog(
            onDismissRequest = { fallbackGuide = null },
            title = { Text("添加${widget.displayName}") },
            text = { Text("长按桌面空白处，打开小组件列表，在「时课」下选择${widget.displayName}。") },
            confirmButton = { TextButton(onClick = { fallbackGuide = null }) { Text("知道了") } }
        )
    }
}

@Composable
internal fun ToolsContent(
    onOpen: (Screen) -> Unit,
    onExport: (IDataExporter.ExportFormat) -> Unit,
    onShare: () -> Unit,
    onPinWidget: (WidgetType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glassMaterial = LocalGlassMaterial.current
    val backdropHost = LocalGlassBackdropHost.current
    val bottomClearance = LocalBottomBarClearance.current
    val isGlassEnabled = glassMaterial != GlassMaterial.NONE
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .glassScrollableContentSource(
                host = backdropHost,
                material = glassMaterial,
                enabled = true,
            )
            .testTag("tools-list"),
        contentPadding = PaddingValues(
            top = if (isGlassEnabled) 8.dp else 0.dp,
            bottom = 32.dp + bottomClearance,
        ),
    ) {
        if (isGlassEnabled) {
            item { ToolsTransferSection(onOpen, onExport, onShare, useGlassPanels = true) }
            item {
                ToolsGlassSection(title = "课程管理") {
                    PreferenceNavigationItem(Icons.AutoMirrored.Filled.List, "所有课程", onClick = { onOpen(Screen.CourseInfoList) })
                    PreferenceNavigationItem(Icons.Default.SwapHoriz, "调课记录", onClick = { onOpen(Screen.AdjustmentManagement) })
                }
            }
            item {
                ToolsGlassSection(title = "桌面小组件") {
                    PreferenceNavigationItem(Icons.Default.CalendarMonth, "日课表", onClick = { onPinWidget(WidgetType.TODAY_COURSE) })
                    PreferenceNavigationItem(Icons.Default.Schedule, "下节课", onClick = { onPinWidget(WidgetType.NEXT_CLASS) })
                    PreferenceNavigationItem(Icons.Default.CalendarViewWeek, "周课表", onClick = { onPinWidget(WidgetType.WEEK_GRID) })
                }
            }
        } else {
            item { ToolsTransferSection(onOpen, onExport, onShare, useGlassPanels = false) }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }

            item { PreferenceSectionTitle("课程管理") }
            item { PreferenceNavigationItem(Icons.AutoMirrored.Filled.List, "所有课程", onClick = { onOpen(Screen.CourseInfoList) }) }
            item { PreferenceNavigationItem(Icons.Default.SwapHoriz, "调课记录", onClick = { onOpen(Screen.AdjustmentManagement) }) }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }

            item { PreferenceSectionTitle("桌面小组件") }
            item { PreferenceNavigationItem(Icons.Default.CalendarMonth, "日课表", onClick = { onPinWidget(WidgetType.TODAY_COURSE) }) }
            item { PreferenceNavigationItem(Icons.Default.Schedule, "下节课", onClick = { onPinWidget(WidgetType.NEXT_CLASS) }) }
            item { PreferenceNavigationItem(Icons.Default.CalendarViewWeek, "周课表", onClick = { onPinWidget(WidgetType.WEEK_GRID) }) }
        }
    }
}

@Composable
private fun ToolsGlassSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 6.dp)
                .semantics { heading() },
        )
        GlassPanelSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(18.dp),
            tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                content = content,
            )
        }
    }
}

private data class ToolTransferAction(val icon: ImageVector, val title: String, val onClick: () -> Unit)

@Composable
private fun ToolsTransferSection(
    onOpen: (Screen) -> Unit,
    onExport: (IDataExporter.ExportFormat) -> Unit,
    onShare: () -> Unit,
    useGlassPanels: Boolean = false,
) {
    val imports = listOf(
        ToolTransferAction(Icons.Default.School, "教务导入") { onOpen(Screen.SchoolSelection) },
        ToolTransferAction(Icons.Default.EditNote, "批量添加") { onOpen(Screen.BatchCourseCreate) },
        ToolTransferAction(Icons.Default.Upload, "JSON / AI 导入") { onOpen(Screen.JsonImport) },
        ToolTransferAction(Icons.Default.QrCodeScanner, "面对面扫一扫") { onOpen(Screen.ScheduleQrScan) },
    )
    val exports = listOf(
        ToolTransferAction(Icons.Default.Share, "分享课表", onShare),
        ToolTransferAction(Icons.Default.QrCode, "面对面互传") { onOpen(Screen.ScheduleQr) },
        ToolTransferAction(Icons.Default.Event, "ICS 导出") { onExport(IDataExporter.ExportFormat.ICS) },
        ToolTransferAction(Icons.Default.DataObject, "JSON 导出") { onExport(IDataExporter.ExportFormat.JSON) },
    )
    val textMeasurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
    val labelWidth = (imports + exports).maxOf {
        textMeasurer.measure(it.title, style = textStyle, softWrap = false, maxLines = 1).size.width
    }
    val rowStartPadding = if (useGlassPanels) 12.dp else 20.dp
    // 使用当前字体的实际宽度，给图标、间距与留白保留完整空间。
    val minimumColumnWidth = with(LocalDensity.current) { labelWidth.toDp() } + rowStartPadding + 36.dp + 12.dp + 8.dp
    val containerModifier = if (useGlassPanels) {
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    } else {
        Modifier.fillMaxWidth()
    }
    val columnGap = if (useGlassPanels) 10.dp else 8.dp
    BoxWithConstraints(containerModifier) {
        if (maxWidth >= minimumColumnWidth * 2 + columnGap) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(columnGap)) {
                if (useGlassPanels) {
                    GlassPanelSurface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    ) {
                        ToolTransferGroup("导入", imports, useGlassPanels = true)
                    }
                    GlassPanelSurface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    ) {
                        ToolTransferGroup("导出", exports, useGlassPanels = true)
                    }
                } else {
                    ToolTransferGroup("导入", imports, Modifier.weight(1f))
                    ToolTransferGroup("导出", exports, Modifier.weight(1f))
                }
            }
        } else {
            if (useGlassPanels) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassPanelSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    ) {
                        ToolTransferGroup("导入", imports, useGlassPanels = true)
                    }
                    GlassPanelSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    ) {
                        ToolTransferGroup("导出", exports, useGlassPanels = true)
                    }
                }
            } else {
                Column {
                    ToolTransferGroup("导入", imports)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    ToolTransferGroup("导出", exports, isFirst = false)
                }
            }
        }
    }
}

@Composable
private fun ToolTransferGroup(
    title: String,
    actions: List<ToolTransferAction>,
    modifier: Modifier = Modifier,
    isFirst: Boolean = true,
    useGlassPanels: Boolean = false,
) {
    val iconContainer = if (useGlassPanels) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Column(modifier.semantics { isTraversalGroup = true }) {
        if (useGlassPanels) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)
                    .semantics { heading() },
            )
        } else {
            PreferenceSectionTitle(title, isFirst = isFirst)
        }
        actions.forEach { action ->
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = action.onClick),
                color = Color.Transparent,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(
                        start = if (useGlassPanels) 12.dp else 20.dp,
                        end = 8.dp,
                        top = if (useGlassPanels) 10.dp else 12.dp,
                        bottom = if (useGlassPanels) 10.dp else 12.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PreferenceIcon(action.icon, iconContainer, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    PreferenceItemText(action.title, subtitle = "")
                }
            }
        }
        if (useGlassPanels) {
            Spacer(Modifier.height(6.dp))
        }
    }
}
