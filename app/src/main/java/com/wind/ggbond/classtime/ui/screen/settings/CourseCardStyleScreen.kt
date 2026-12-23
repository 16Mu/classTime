package com.wind.ggbond.classtime.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDropdownMenu
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.navigation.Screen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ViewCompact
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardFieldStyle
import com.wind.ggbond.classtime.data.model.CourseCardFontFamily
import com.wind.ggbond.classtime.data.model.CourseCardHorizontalAlignment
import com.wind.ggbond.classtime.data.model.CourseCardHeightMode
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.ui.screen.main.components.grid.toComposeFontFamilyShared
import kotlinx.coroutines.launch
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.key
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseCardStyleScreen(
    navController: NavController,
    viewModel: CourseCardStyleViewModel = hiltViewModel(),
) {
    val styles by viewModel.styles.collectAsState()
    val isLoaded by viewModel.isLoaded.collectAsState()
    val target by viewModel.target.collectAsState(initial = null)
    val current = target
    val mode = current?.mode
    var showMoreActions by remember { mutableStateOf(false) }
    var showRestoreAllConfirmation by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = rememberAppHapticFeedback()

    val leave: () -> Unit = {
        haptic.click()
        scope.launch {
            viewModel.flushAll()
            navController.navigateUp()
        }
    }
    BackHandler(onBack = leave)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("课表外观") },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        haptic.confirm()
                        mode?.let(viewModel::restoreDefaults)
                    }, enabled = isLoaded && mode != null) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "恢复当前模式默认设置")
                    }
                    Box {
                        IconButton(onClick = { haptic.click(); showMoreActions = true }, enabled = isLoaded && mode != null) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多样式操作")
                        }
                        AppGlassDropdownMenu(expanded = showMoreActions, onDismissRequest = { showMoreActions = false }) {
                            DropdownMenuItem(
                                text = { Text("恢复全部样式") },
                                onClick = {
                                    showMoreActions = false
                                    showRestoreAllConfirmation = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (!isLoaded || current == null || mode == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else {
            key(current) {
                CourseCardStyleEditor(
                    mode = mode,
                    style = styles.forMode(mode),
                    modifier = Modifier.fillMaxSize().padding(padding),
                    onStyleChange = { style, persist ->
                        if (persist) haptic.tick()
                        viewModel.setStyle(mode, style, persist)
                    },
                    onCommit = {
                        haptic.tick()
                        viewModel.scheduleSave(mode)
                    },
                    previewContent = { m, s, modifier -> StyleSample(m, s, modifier, current.overview) },
                    chooseWallpaper = { navController.navigate(Screen.BackgroundSettings.route) },
                    overview = current.overview,
                    onDisableFocusMode = viewModel::disableFocusMode,
                    onSwitchToScrollMode = viewModel::switchToScrollMode,
                    onDisableFocusAndSwitchToScroll = viewModel::disableFocusAndSwitchToScroll,
                    onOpenTimetableSettings = { navController.navigate(Screen.SectionCountConfig.route) },
                )
            }
        }
    }

    if (showRestoreAllConfirmation) {
        AppGlassAlertDialog(
            onDismissRequest = { showRestoreAllConfirmation = false },
            title = { Text("恢复全部样式？") },
            text = { Text("总览、滚动、课程聚焦和列表／今日的自定义样式都将恢复默认。") },
            confirmButton = {
                TextButton(onClick = {
                    haptic.reject()
                    showRestoreAllConfirmation = false
                    viewModel.restoreAllDefaults()
                }) { Text("恢复全部") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreAllConfirmation = false }) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseCardStyleEditor(
    mode: CourseCardMode,
    style: CourseCardStyle,
    modifier: Modifier = Modifier,
    onStyleChange: (CourseCardStyle, persist: Boolean) -> Unit,
    onCommit: () -> Unit,
    previewContent: @Composable (CourseCardMode, CourseCardStyle, Modifier) -> Unit,
    overview: Boolean = mode != CourseCardMode.GRID_SCROLL,
    chooseWallpaper: () -> Unit = {},
    onDisableFocusMode: () -> Unit = {},
    onSwitchToScrollMode: () -> Unit = {},
    onDisableFocusAndSwitchToScroll: () -> Unit = {},
    onOpenTimetableSettings: () -> Unit = {},
) {
    var expandedField by remember(mode) { mutableStateOf<CourseCardField?>(null) }

    val haptic = rememberAppHapticFeedback()
    var fraction by rememberSaveable { mutableStateOf(.43f) }
    var draggingSheet by remember { mutableStateOf(false) }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "预览区高度",
    )
    val effectiveFraction = if (draggingSheet) fraction else animatedFraction
    val notices = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val explain: (String, SettingRequirement) -> Unit = { label, requirement ->
        notices.currentSnackbarData?.dismiss()
        val action = lockedSettingAction(mode, overview, requirement)
        scope.launch {
            val result = notices.showSnackbar(
                message = lockedSettingMessage(mode, overview, label, requirement),
                actionLabel = action?.label,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                when (action) {
                    LockedSettingAction.DISABLE_FOCUS -> onDisableFocusMode()
                    LockedSettingAction.DISABLE_FOCUS_AND_SWITCH_TO_SCROLL -> onDisableFocusAndSwitchToScroll()
                    LockedSettingAction.SWITCH_TO_SCROLL -> onSwitchToScrollMode()
                    null -> Unit
                }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
    val pixels = with(LocalDensity.current) { maxHeight.toPx().coerceAtLeast(1f) }
    Column(Modifier.fillMaxSize()) {
        val modeLabel = if (mode == CourseCardMode.FOCUS) "课程聚焦 · ${if (overview) "总览" else "滚动"}" else mode.label
        val modeIcon = when (mode) {
            CourseCardMode.FOCUS -> Icons.Default.ViewCompact
            CourseCardMode.GRID -> Icons.Default.GridView
            CourseCardMode.GRID_SCROLL -> Icons.Default.ViewDay
            CourseCardMode.SCROLL -> Icons.AutoMirrored.Filled.ViewList
        }
        val pillContainer = if (mode == CourseCardMode.FOCUS) MaterialTheme.colorScheme.tertiaryContainer
            else MaterialTheme.colorScheme.secondaryContainer
        val pillContent = if (mode == CourseCardMode.FOCUS) MaterialTheme.colorScheme.onTertiaryContainer
            else MaterialTheme.colorScheme.onSecondaryContainer
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.testTag("card-style-mode-${mode.name.lowercase()}"),
                color = pillContainer,
                contentColor = pillContent,
                shape = RoundedCornerShape(999.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(modeIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(modeLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(effectiveFraction)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("card-style-preview-${mode.name.lowercase()}"),
            shape = RoundedCornerShape(20.dp),
            color = if (LocalWallpaperEnabled.current) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            shadowElevation = if (LocalWallpaperEnabled.current) 0.dp else 2.dp,
        ) {
            previewContent(mode, style, Modifier.fillMaxSize())
        }
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        GlassPanelSurface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tier = GlassPanelTier.REAL_GLASS,
            role = GlassSurfaceRole.FLOATING_PILL,
            symmetricLens = false,
            tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainer,
            borderWhenFlat = true,
            tonalElevation = 2.dp,
            shadowElevation = 6.dp,
        ) {
        Column(Modifier.fillMaxSize()) {
        PreviewHandle(
            onDrag = { delta -> fraction = (fraction + delta / pixels).coerceIn(.22f, .65f) },
            onDragStateChange = { draggingSheet = it },
            onToggle = { fraction = if (fraction > .35f) .25f else .48f },
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("card-style-settings-list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 2.dp,
                bottom = 24.dp + navBarBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (mode == CourseCardMode.FOCUS) {
                item {
                    FocusModeBanner(
                        onDisableFocusMode = onDisableFocusMode,
                        onOpenTimetableSettings = onOpenTimetableSettings,
                    )
                }
                item { EditorSectionHeader("课程信息", isFirst = true) }
                listOf(CourseCardField.CLASSROOM, CourseCardField.TEACHER).forEach { field ->
                    item {
                        val value = style.fieldStyles.getValue(field)
                        GroupedRow(if (field == CourseCardField.CLASSROOM) GroupPos.TOP else GroupPos.MIDDLE) {
                            ToggleLine("显示${field.label}", value.visible) { visible ->
                                onStyleChange(style.copy(fieldStyles = style.fieldStyles + (field to value.copy(visible = visible))), true)
                            }
                        }
                    }
                }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("显示开始时间", style.showStart) { onStyleChange(style.copy(showStart = it), true) } } }
                item { GroupedRow(GroupPos.BOTTOM) { InkLine("课程文字颜色", style.cardInk) { onStyleChange(style.copy(cardInk = it), true) } } }

                item { EditorSectionHeader("界面显示") }
                item { GroupedRow(GroupPos.TOP) { ToggleLine("隐藏日期", style.hideDates) { onStyleChange(style.copy(hideDates = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("隐藏网格线", style.hideLines) { onStyleChange(style.copy(hideLines = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("隐藏节次具体时间", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.BOTTOM, muted = true) { LockedSetting("课表文字颜色", SettingRequirement.NON_FOCUS_GRID, explain) } }

                item { EditorSectionHeader("其他样式") }
                item { GroupedRow(GroupPos.SINGLE) { WallpaperSettingRow(chooseWallpaper) } }

                item { EditorSectionHeader("网格尺寸", muted = true) }
                item { GroupedRow(GroupPos.TOP, muted = true) { LockedSetting("24 小时时间轴", SettingRequirement.SCROLLING_GRID_ONLY, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("自动适配高度", SettingRequirement.SCROLLING_GRID_ONLY, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("格子高度", SettingRequirement.SCROLLING_GRID_ONLY, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("侧边栏宽度", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.BOTTOM, muted = true) { LockedSetting("顶部表头高度", SettingRequirement.NON_FOCUS_GRID, explain) } }

                item { EditorSectionHeader("课程块配置", muted = true) }
                item { GroupedRow(GroupPos.TOP, muted = true) { LockedSetting("移除地点前的 @", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("文字水平居中", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("文字垂直居中", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("边框", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("文字缩放", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("外部间距", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.BOTTOM, muted = true) { LockedSetting("不透明度", SettingRequirement.NON_FOCUS_GRID, explain) } }

                item { EditorSectionHeader("显示字段", muted = true) }
                item { GroupedRow(GroupPos.TOP, muted = true) { LockedSetting("字段排序与排版", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("课程名称", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("课程代码", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("学分", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("备注", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.BOTTOM, muted = true) { LockedSetting("周次说明", SettingRequirement.NON_FOCUS_GRID, explain) } }

                item { EditorSectionHeader("文字与卡片", muted = true) }
                item { GroupedRow(GroupPos.TOP, muted = true) { LockedSetting("字体", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("行高", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("字段间距", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("左右内边距", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("上下内边距", SettingRequirement.NON_FOCUS_GRID, explain) } }
                item { GroupedRow(GroupPos.BOTTOM, muted = true) { LockedSetting("圆角", SettingRequirement.NON_FOCUS_GRID, explain) } }
                return@LazyColumn
            }
            if (mode.isGrid) {
                item { EditorSectionHeader("网格尺寸", isFirst = true) }
                if (mode == CourseCardMode.GRID_SCROLL) {
                    item { GroupedRow(GroupPos.TOP) { ToggleLine("24 小时时间轴", style.timeline) {
                        onStyleChange(style.copy(timeline = it), true)
                    } } }
                    if (!style.timeline) {
                        item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("自动适配高度", style.cellDp == 0f) {
                            onStyleChange(style.copy(cellDp = if (it) 0f else 70f), true)
                        } } }
                    } else {
                        item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("自动适配高度", SettingRequirement.TIMELINE_OFF, explain) } }
                    }
                    if (style.timeline || style.cellDp > 0) item {
                        GroupedRow(GroupPos.MIDDLE) {
                            MeasureLine(if (style.timeline) "每小时高度" else "格子高度",
                                style.cellDp.takeIf { it > 0 } ?: 70f, 44f..144f, onCommit) {
                                onStyleChange(style.copy(cellDp = it), false)
                            }
                        }
                    } else {
                        item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("格子高度", SettingRequirement.AUTO_HEIGHT_OFF, explain) } }
                    }
                } else {
                    item { GroupedRow(GroupPos.TOP, muted = true) { LockedSetting("24 小时时间轴", SettingRequirement.SCROLLING_GRID_ONLY, explain) } }
                    item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("自动适配高度", SettingRequirement.SCROLLING_GRID_ONLY, explain) } }
                    item { GroupedRow(GroupPos.MIDDLE, muted = true) { LockedSetting("格子高度", SettingRequirement.SCROLLING_GRID_ONLY, explain) } }
                }
                item { GroupedRow(GroupPos.MIDDLE) { MeasureLine("侧边栏宽度", style.sidebarDp, 32f..68f, onCommit) { onStyleChange(style.copy(sidebarDp = it), false) } } }
                item { GroupedRow(GroupPos.BOTTOM) { MeasureLine("顶部表头高度", style.headerDp, 36f..80f, onCommit) { onStyleChange(style.copy(headerDp = it), false) } } }

                item { EditorSectionHeader("课程块配置") }
                item { GroupedRow(GroupPos.TOP) { InkLine("课程文字颜色", style.cardInk) { onStyleChange(style.copy(cardInk = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("显示开始时间", style.showStart) { onStyleChange(style.copy(showStart = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("移除地点前的 @", !style.prefixAt) { onStyleChange(style.copy(prefixAt = !it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("文字水平居中", style.centerX) { onStyleChange(style.copy(centerX = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("文字垂直居中", style.centerY) { onStyleChange(style.copy(centerY = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { OutlineSettingRow(style.outline) { onStyleChange(style.copy(outline = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { MeasureLine("文字缩放", style.textScale * 100, 70f..160f, onCommit, "%") { onStyleChange(style.copy(textScale = it / 100), false) } } }
                item { GroupedRow(GroupPos.MIDDLE) { MeasureLine("外部间距", style.marginDp, 0f..8f, onCommit) { onStyleChange(style.copy(marginDp = it), false) } } }
                item { GroupedRow(GroupPos.BOTTOM) { MeasureLine("不透明度", style.opacity * 100, 10f..100f, onCommit, "%") { onStyleChange(style.copy(opacity = it / 100), false) } } }

                item { EditorSectionHeader("界面显示") }
                item { GroupedRow(GroupPos.TOP) { ToggleLine("隐藏节次具体时间", style.hideTimes) { onStyleChange(style.copy(hideTimes = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("隐藏日期", style.hideDates) { onStyleChange(style.copy(hideDates = it), true) } } }
                item { GroupedRow(GroupPos.MIDDLE) { ToggleLine("隐藏网格线", style.hideLines) { onStyleChange(style.copy(hideLines = it), true) } } }
                item { GroupedRow(GroupPos.BOTTOM) { InkLine("课表文字颜色", style.pageInk) { onStyleChange(style.copy(pageInk = it), true) } } }

                item { EditorSectionHeader("其他样式") }
                item { GroupedRow(GroupPos.SINGLE) { WallpaperSettingRow(chooseWallpaper) } }
            }
            item { EditorSectionHeader("显示字段", isFirst = !mode.isGrid) }

            items(style.fieldOrder, key = { "field-${it.name}" }) { field ->
                val fieldStyle = style.fieldStyles.getValue(field)
                Box(Modifier.padding(bottom = 8.dp)) {
                    CourseCardFieldSetting(
                        field = field,
                        style = fieldStyle,
                        expanded = expandedField == field,
                        canMoveUp = style.fieldOrder.firstOrNull() != field,
                        canMoveDown = style.fieldOrder.lastOrNull() != field,
                        onToggleExpanded = { expandedField = if (expandedField == field) null else field },
                        onStyleChange = { next ->
                            onStyleChange(style.copy(fieldStyles = style.fieldStyles + (field to next)), true)
                        },
                        onMove = { direction ->
                            val oldIndex = style.fieldOrder.indexOf(field)
                            val newIndex = (oldIndex + direction).coerceIn(0, style.fieldOrder.lastIndex)
                            if (oldIndex != newIndex) {
                                val nextOrder = style.fieldOrder.toMutableList().apply {
                                    add(newIndex, removeAt(oldIndex))
                                }
                                onStyleChange(style.copy(fieldOrder = nextOrder), true)
                            }
                        },
                        onFontSizeChange = { size ->
                            onStyleChange(style.copy(fieldStyles = style.fieldStyles + (field to fieldStyle.copy(fontSizeSp = size))), false)
                        },
                        onLetterSpacingChange = { spacing ->
                            onStyleChange(style.copy(fieldStyles = style.fieldStyles + (field to fieldStyle.copy(letterSpacingSp = spacing))), false)
                        },
                        onMaxLinesChange = { maxLines ->
                            onStyleChange(style.copy(fieldStyles = style.fieldStyles + (field to fieldStyle.copy(maxLines = maxLines))), false)
                        },
                        onWidthFractionChange = { width ->
                            onStyleChange(style.copy(fieldStyles = style.fieldStyles + (field to fieldStyle.copy(widthFraction = width))), false)
                        },
                        onHorizontalAlignmentChange = { alignment ->
                            onStyleChange(style.copy(fieldStyles = style.fieldStyles + (field to fieldStyle.copy(horizontalAlignment = alignment))), true)
                        },
                        onCommit = onCommit,
                    )
                }
            }

            item { EditorSectionHeader("文字与卡片") }
            item {
                GroupedRow(GroupPos.TOP) {
                    FontFamilySetting(
                        selected = style.fontFamily,
                        onSelected = { onStyleChange(style.copy(fontFamily = it), true) },
                    )
                }
            }
            item {
                GroupedRow(GroupPos.MIDDLE) {
                    StyleSlider(
                        label = "行高",
                        value = style.lineHeightScale,
                        valueLabel = "${(style.lineHeightScale * 100).roundToInt()}%",
                        range = 0.8f..1.8f,
                        steps = 19,
                        testTag = "card-style-line-height",
                        onValueChange = { onStyleChange(style.copy(lineHeightScale = it), false) },
                        onValueChangeFinished = onCommit,
                    )
                }
            }
            item {
                GroupedRow(GroupPos.MIDDLE) {
                    StyleSlider(
                        label = "字段间距",
                        value = style.fieldSpacingDp,
                        valueLabel = "${style.fieldSpacingDp.roundToInt()} dp",
                        range = 0f..16f,
                        steps = 15,
                        testTag = "card-style-field-spacing",
                        onValueChange = { onStyleChange(style.copy(fieldSpacingDp = it), false) },
                        onValueChangeFinished = onCommit,
                    )
                }
            }
            item {
                GroupedRow(GroupPos.MIDDLE) {
                    StyleSlider(
                        label = "左右内边距",
                        value = style.horizontalPaddingDp,
                        valueLabel = "${style.horizontalPaddingDp.roundToInt()} dp",
                        range = 0f..24f,
                        steps = 23,
                        testTag = "card-style-horizontal-padding",
                        onValueChange = { onStyleChange(style.copy(horizontalPaddingDp = it), false) },
                        onValueChangeFinished = onCommit,
                    )
                }
            }
            item {
                GroupedRow(GroupPos.MIDDLE) {
                    StyleSlider(
                        label = "上下内边距",
                        value = style.verticalPaddingDp,
                        valueLabel = "${style.verticalPaddingDp.roundToInt()} dp",
                        range = 0f..24f,
                        steps = 23,
                        testTag = "card-style-vertical-padding",
                        onValueChange = { onStyleChange(style.copy(verticalPaddingDp = it), false) },
                        onValueChangeFinished = onCommit,
                    )
                }
            }
            item {
                GroupedRow(GroupPos.BOTTOM) {
                    StyleSlider(
                        label = "圆角",
                        value = style.cornerRadiusDp,
                        valueLabel = "${style.cornerRadiusDp.roundToInt()} dp",
                        range = 0f..28f,
                        steps = 27,
                        testTag = "card-style-corner-radius",
                        onValueChange = { onStyleChange(style.copy(cornerRadiusDp = it), false) },
                        onValueChangeFinished = onCommit,
                    )
                }
            }

            if (mode == CourseCardMode.SCROLL) {
                val hasHeightSlider = style.heightMode != CourseCardHeightMode.CONTENT
                item { EditorSectionHeader("卡片高度") }
                item {
                    GroupedRow(if (hasHeightSlider) GroupPos.TOP else GroupPos.SINGLE) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            CourseCardHeightMode.values().forEach { heightMode ->
                                FilterChip(
                                    selected = style.heightMode == heightMode,
                                    onClick = { onStyleChange(style.copy(heightMode = heightMode), true) },
                                    label = { Text(heightMode.label) },
                                    modifier = Modifier.testTag("card-height-mode-${heightMode.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
                if (hasHeightSlider) {
                    item {
                        GroupedRow(GroupPos.BOTTOM) {
                            StyleSlider(
                                label = "高度",
                                value = style.heightDp,
                                valueLabel = "${style.heightDp.roundToInt()} dp",
                                range = 72f..320f,
                                steps = 30,
                                testTag = "card-style-height",
                                onValueChange = { onStyleChange(style.copy(heightDp = it), false) },
                                onValueChangeFinished = onCommit,
                            )
                        }
                    }
                }
            }
        }
        }
        }
        }
        SnackbarHost(
            hostState = notices,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) { data ->
            Snackbar(
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                action = data.visuals.actionLabel?.let { actionLabel ->
                    {
                        TextButton(
                            onClick = {
                                haptic.click()
                                data.performAction()
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.inversePrimary,
                            ),
                        ) {
                            Text(actionLabel, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private enum class GroupPos { SINGLE, TOP, MIDDLE, BOTTOM }

@Composable
private fun EditorSectionHeader(title: String, isFirst: Boolean = false, muted: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = if (isFirst) 4.dp else 18.dp, bottom = 8.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (muted) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                else MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun GroupedRow(
    position: GroupPos,
    muted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape: Shape = when (position) {
        GroupPos.SINGLE -> RoundedCornerShape(18.dp)
        GroupPos.TOP -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        GroupPos.MIDDLE -> RoundedCornerShape(0.dp)
        GroupPos.BOTTOM -> RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)
    }
    val immersive = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val isDark = LocalAppDarkTheme.current
    val containerColor = when {
        muted && isGlass -> if (isDark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.22f)
        muted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (immersive) 0.22f else 0.30f)
        isGlass -> if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.48f)
        immersive -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val dividerColor = if (isGlass) {
        if (isDark) Color.White.copy(alpha = if (muted) 0.07f else 0.12f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (muted) 0.28f else 0.42f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (muted) 0.32f else 0.45f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
    ) {
        Column(Modifier.fillMaxWidth()) {
            content()
            if (position == GroupPos.TOP || position == GroupPos.MIDDLE) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.5.dp,
                    color = dividerColor,
                )
            }
        }
    }
}

internal enum class SettingRequirement {
    NON_FOCUS_GRID,
    SCROLLING_GRID_ONLY,
    TIMELINE_OFF,
    AUTO_HEIGHT_OFF,
}

internal enum class LockedSettingAction(val label: String) {
    DISABLE_FOCUS("关闭聚焦"),
    DISABLE_FOCUS_AND_SWITCH_TO_SCROLL("关闭并切滚动"),
    SWITCH_TO_SCROLL("切到滚动"),
}

internal fun lockedSettingAction(
    mode: CourseCardMode,
    overview: Boolean,
    requirement: SettingRequirement,
): LockedSettingAction? = when (requirement) {
    SettingRequirement.NON_FOCUS_GRID -> when (mode) {
        CourseCardMode.FOCUS -> LockedSettingAction.DISABLE_FOCUS
        else -> null
    }
    SettingRequirement.SCROLLING_GRID_ONLY -> when (mode) {
        CourseCardMode.FOCUS -> if (overview) {
            LockedSettingAction.DISABLE_FOCUS_AND_SWITCH_TO_SCROLL
        } else {
            LockedSettingAction.DISABLE_FOCUS
        }
        CourseCardMode.GRID -> LockedSettingAction.SWITCH_TO_SCROLL
        else -> null
    }
    SettingRequirement.TIMELINE_OFF,
    SettingRequirement.AUTO_HEIGHT_OFF -> null
}

internal fun lockedSettingMessage(
    mode: CourseCardMode,
    overview: Boolean,
    settingLabel: String,
    requirement: SettingRequirement,
): String = when (requirement) {
    SettingRequirement.NON_FOCUS_GRID -> when (mode) {
        CourseCardMode.FOCUS -> {
            val base = if (overview) "总览" else "滚动"
            "当前处于课程聚焦（$base）模式，无法调整「$settingLabel」。点右侧按钮可立即关闭，或前往「我的 › 课表设置」调整"
        }
        CourseCardMode.SCROLL ->
            "当前处于列表／今日模式，无法调整「$settingLabel」，请先在课表右上角切换到周课表模式"
        else ->
            "当前模式无法调整「$settingLabel」"
    }
    SettingRequirement.SCROLLING_GRID_ONLY -> when (mode) {
        CourseCardMode.FOCUS -> if (overview) {
            "当前处于课程聚焦（总览）模式，无法调整「$settingLabel」。点右侧按钮可立即关闭并切到滚动模式，或前往「我的 › 课表设置」调整"
        } else {
            "当前处于课程聚焦（滚动）模式，无法调整「$settingLabel」。点右侧按钮可立即关闭，或前往「我的 › 课表设置」调整"
        }
        CourseCardMode.GRID ->
            "当前处于总览模式，无法调整「$settingLabel」。点右侧按钮可立即切到滚动模式，或前往「我的 › 课表设置」调整"
        CourseCardMode.SCROLL ->
            "当前处于列表／今日模式，无法调整「$settingLabel」，请先在课表右上角切换到周课表并开启滚动模式"
        CourseCardMode.GRID_SCROLL ->
            "当前模式无法调整「$settingLabel」"
    }
    SettingRequirement.TIMELINE_OFF ->
        "当前已开启 24 小时时间轴，无法调整「$settingLabel」，请先关闭上方「24 小时时间轴」"
    SettingRequirement.AUTO_HEIGHT_OFF ->
        "当前已开启自动适配高度，无法调整「$settingLabel」，请先关闭上方「自动适配高度」"
}

@Composable
private fun FocusModeBanner(
    onDisableFocusMode: () -> Unit,
    onOpenTimetableSettings: () -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    val immersive = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val isDark = LocalAppDarkTheme.current
    val bannerColor = when {
        isGlass -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isDark) 0.42f else 0.58f)
        immersive -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val bannerBorder = if (isGlass) {
        BorderStroke(
            0.75.dp,
            if (isDark) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
        )
    } else {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp)
            .testTag("focus-mode-banner"),
        shape = RoundedCornerShape(18.dp),
        color = bannerColor,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = bannerBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    modifier = Modifier.padding(top = 2.dp).size(18.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = "当前处于课程聚焦模式，部分网格与卡片排版由系统自动托管",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        haptic.confirm()
                        onDisableFocusMode()
                    },
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("focus-banner-disable"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text("关闭课程聚焦", style = MaterialTheme.typography.labelLarge)
                }
                TextButton(
                    onClick = {
                        haptic.click()
                        onOpenTimetableSettings()
                    },
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("focus-banner-settings"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Text("前往课表设置", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun LockedSetting(
    label: String,
    requirement: SettingRequirement,
    explain: (String, SettingRequirement) -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = .44f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("locked-setting-$label")
            .semantics { stateDescription = "不可调整" }
            .clickable(onClickLabel = "查看不可调整原因") { explain(label, requirement) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = muted)
        Icon(Icons.Default.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = .36f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseCardFieldSetting(
    field: CourseCardField,
    style: CourseCardFieldStyle,
    expanded: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggleExpanded: () -> Unit,
    onStyleChange: (CourseCardFieldStyle) -> Unit,
    onMove: (Int) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onLetterSpacingChange: (Float) -> Unit,
    onMaxLinesChange: (Int) -> Unit,
    onWidthFractionChange: (Float) -> Unit,
    onHorizontalAlignmentChange: (CourseCardHorizontalAlignment) -> Unit,
    onCommit: () -> Unit,
) {
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "字段展开箭头")
    val immersive = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val isDark = LocalAppDarkTheme.current
    val cardColor = when {
        isGlass -> if (isDark) Color.White.copy(alpha = if (expanded) 0.11f else 0.08f)
            else Color.White.copy(alpha = if (expanded) 0.58f else 0.48f)
        immersive -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        expanded -> MaterialTheme.colorScheme.primary.copy(alpha = if (isGlass) 0.55f else 0.35f)
        isGlass -> if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = cardColor,
        border = BorderStroke(
            width = if (expanded) 1.dp else 0.5.dp,
            color = borderColor,
        ),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("card-field-row-${field.name.lowercase()}")
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${field.label}排版设置"
                            stateDescription = if (expanded) "已展开" else "已收起"
                        }
                        .clickable(onClick = onToggleExpanded),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = field.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).rotate(chevronRotation),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onMove(-1) }, enabled = canMoveUp, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "${field.label}上移", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onMove(1) }, enabled = canMoveDown, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "${field.label}下移", modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(4.dp))
                Switch(
                    checked = style.visible,
                    onCheckedChange = { onStyleChange(style.copy(visible = it)) },
                    modifier = Modifier.testTag("field-visible-${field.name.lowercase()}").semantics {
                        contentDescription = "显示${field.label}"
                    },
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    val maxSize = CourseCardStyleDefaults.maximumFontSize(field)
                    val sizeSteps = ((maxSize - 8f) * 2f).roundToInt() - 1
                    StyleSlider(
                        label = "字号",
                        value = style.fontSizeSp,
                        valueLabel = "${"%.1f".format(Locale.ROOT, style.fontSizeSp)} sp",
                        range = 8f..maxSize,
                        steps = sizeSteps,
                        testTag = "field-font-size-${field.name.lowercase()}",
                        onValueChange = onFontSizeChange,
                        onValueChangeFinished = onCommit,
                    )
                    StyleSlider(
                        label = "字距",
                        value = style.letterSpacingSp,
                        valueLabel = "${"%.1f".format(Locale.ROOT, style.letterSpacingSp)} sp",
                        range = -0.5f..2f,
                        steps = 24,
                        testTag = "field-letter-spacing-${field.name.lowercase()}",
                        onValueChange = onLetterSpacingChange,
                        onValueChangeFinished = onCommit,
                    )
                    val maxLineCount = CourseCardStyleDefaults.maximumLines(field)
                    StyleSlider(
                        label = "最多行数",
                        value = style.maxLines.toFloat(),
                        valueLabel = "${style.maxLines} 行",
                        range = 1f..maxLineCount.toFloat(),
                        steps = maxLineCount - 2,
                        testTag = "field-max-lines-${field.name.lowercase()}",
                        onValueChange = { onMaxLinesChange(it.roundToInt()) },
                        onValueChangeFinished = onCommit,
                    )
                    StyleSlider(
                        label = "占用宽度",
                        value = style.widthFraction,
                        valueLabel = "${(style.widthFraction * 100).roundToInt()}%",
                        range = 0.25f..1f,
                        steps = 14,
                        testTag = "field-width-${field.name.lowercase()}",
                        onValueChange = onWidthFractionChange,
                        onValueChangeFinished = onCommit,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("位置", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CourseCardHorizontalAlignment.values().forEach { alignment ->
                                FilterChip(
                                    selected = style.horizontalAlignment == alignment,
                                    onClick = { onHorizontalAlignmentChange(alignment) },
                                    label = { Text(alignment.label) },
                                    modifier = Modifier.testTag("field-align-${alignment.name.lowercase()}-${field.name.lowercase()}"),
                                )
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
private fun FontFamilySetting(
    selected: CourseCardFontFamily,
    onSelected: (CourseCardFontFamily) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("字体", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                "教 A-203 · 08:30",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = selected.toComposeFontFamilyShared(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CourseCardFontFamily.values().forEach { family ->
                FilterChip(
                    selected = selected == family,
                    onClick = { onSelected(family) },
                    label = {
                        Text(
                            text = family.label,
                            fontFamily = family.toComposeFontFamilyShared(),
                        )
                    },
                    modifier = Modifier.testTag("card-font-${family.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
private fun StyleSlider(
    label: String,
    value: Float,
    valueLabel: String,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    testTag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val pillBg by animateColorAsState(
        when {
            dragging -> MaterialTheme.colorScheme.primaryContainer
            isGlass -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "滑块数值背景",
    )
    val valueColor by animateColorAsState(
        if (dragging) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "滑块数值颜色",
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(8.dp))
            Surface(shape = RoundedCornerShape(8.dp), color = pillBg) {
                Text(
                    valueLabel,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = valueColor,
                )
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            interactionSource = interaction,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth().testTag(testTag).semantics {
                contentDescription = label
                stateDescription = valueLabel
            },
        )
    }
}

@Composable
private fun PreviewHandle(
    onDrag: (Float) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    onToggle: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    val color by animateColorAsState(
        if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .42f),
        label = "面板把手颜色",
    )
    val width by animateDpAsState(if (dragging) 64.dp else 40.dp, label = "面板把手宽度")
    Box(Modifier.fillMaxWidth().height(34.dp)
        .draggable(
            state = rememberDraggableState(onDrag),
            orientation = Orientation.Vertical,
            interactionSource = interaction,
            onDragStarted = { onDragStateChange(true) },
            onDragStopped = { onDragStateChange(false) },
        )
        .clickable(onClick = onToggle).semantics { contentDescription = "调整预览高度" },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(width, 4.dp).background(color, RoundedCornerShape(2.dp)))
    }
}

@Composable
private fun ToggleLine(title: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Switch(checked, change, Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun WallpaperSettingRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text("课表背景壁纸", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text("选择图片", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun OutlineSettingRow(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("边框", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        listOf("无", "实线", "虚线").forEachIndexed { i, name ->
            FilterChip(
                selected = selected == i,
                onClick = { onSelect(i) },
                label = { Text(name, style = MaterialTheme.typography.labelMedium) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
private fun MeasureLine(title: String, value: Float, range: ClosedFloatingPointRange<Float>, finish: () -> Unit, unit: String = " dp", change: (Float) -> Unit) {
    StyleSlider(title, value, "${value.roundToInt()}$unit", range, (range.endInclusive - range.start).toInt() - 1, "style-$title", change, finish)
}

@Composable
private fun InkLine(title: String, ink: Int?, change: (Int?) -> Unit) {
    val inks = listOf(null, 0xff18191c.toInt(), 0xffffffff.toInt(), 0xff173f73.toInt(), 0xff88422a.toInt(), 0xff185640.toInt())
    val names = listOf("自动", "墨黑", "白色", "深蓝", "陶红", "松绿")
    var open by remember { mutableStateOf(false) }
    val currentIndex = inks.indexOf(ink).coerceAtLeast(0)
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Box {
            Surface(
                onClick = { open = true },
                shape = RoundedCornerShape(999.dp),
                color = if (isGlass) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ColorSwatchDot(inks[currentIndex], sizeDp = 14)
                    Text(names[currentIndex], style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            AppGlassDropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(16.dp)) {
                inks.forEachIndexed { i, argb ->
                    DropdownMenuItem(
                        text = { Text(names[i]) },
                        leadingIcon = { ColorSwatchDot(argb, sizeDp = 18) },
                        trailingIcon = {
                            if (i == currentIndex) Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary)
                        },
                        onClick = { change(argb); open = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchDot(argb: Int?, sizeDp: Int) {
    val shape = RoundedCornerShape(999.dp)
    val fill = argb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), shape),
    )
}
