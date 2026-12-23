// [Monet] 已排查：该文件不涉及课程颜色渲染，无需适配
package com.wind.ggbond.classtime.ui.screen.reminder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavController
import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 课程提醒设置页面（二级页面）
 * 包含提醒总开关、偏好设置、实时通知（Android 16+）与权限状态
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSettingsScreen(
    navController: NavController,
    viewModel: ReminderSettingsViewModel = hiltViewModel()
) {
    val reminderEnabled by viewModel.reminderEnabled.collectAsState()
    val defaultReminderMinutes by viewModel.defaultReminderMinutes.collectAsState()
    val headsUpNotificationEnabled by viewModel.headsUpNotificationEnabled.collectAsState()
    val liveNotificationEnabled by viewModel.liveNotificationEnabled.collectAsState()
    val liveNotificationReady by viewModel.liveNotificationReady.collectAsState()
    val permissionStates by viewModel.permissionStates.collectAsState()
    val showMinutesSelector by viewModel.showMinutesSelector.collectAsState()
    val showLivePermissionDialog by viewModel.showLivePermissionDialog.collectAsState()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messageEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // 页面每次可见时刷新权限状态与策略
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding()) },
        topBar = {
            GlassTopAppBar(
                title = { Text("课程提醒") },
                navigationIcon = {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        navController.navigateUp()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp + navBarBottom)
        ) {
            // ==================== 总开关 ====================
            item {
                GlassPanelSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(18.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                ) {
                    ReminderMasterSwitch(
                        enabled = reminderEnabled,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.updateReminderEnabled(it)
                        }
                    )
                }
            }

            // ==================== 提醒偏好（开启后显示）====================
            item {
                AnimatedVisibility(
                    visible = reminderEnabled,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        SectionTitle("提醒偏好")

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
                                    .padding(vertical = 4.dp)
                            ) {
                                // 提前提醒时间
                                ReminderSettingsItem(
                                    icon = Icons.Default.Timer,
                                    title = "提前提醒时间",
                                    subtitle = "$defaultReminderMinutes 分钟",
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.showMinutesSelector()
                                    }
                                )

                                // 实时通知（支持实时通知的 Android 16+ 设备展示）
                                if (viewModel.supportsLiveNotification) {
                                    ReminderSettingsSwitchItem(
                                        icon = Icons.Default.Timelapse,
                                        title = "实时通知",
                                        subtitle = when {
                                            !liveNotificationEnabled -> "仅使用普通提醒"
                                            liveNotificationReady -> "课前及上课期间持续显示倒计时"
                                            else -> "需开启下方的通知权限"
                                        },
                                        checked = liveNotificationEnabled,
                                        onCheckedChange = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.updateLiveNotificationEnabled(it)
                                        }
                                    )
                                }

                                // 普通横幅通知
                                ReminderSettingsSwitchItem(
                                    icon = Icons.Default.NotificationsActive,
                                    title = "普通横幅通知",
                                    subtitle = "普通提醒显示为横幅",
                                    checked = headsUpNotificationEnabled,
                                    onCheckedChange = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.updateHeadsUpNotificationEnabled(it)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // ==================== 权限状态（开启后显示）====================
            item {
                AnimatedVisibility(
                    visible = reminderEnabled,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        SectionTitle("权限状态")

                        if (permissionStates.isNotEmpty()) {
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
                                        .padding(vertical = 4.dp)
                                ) {
                                    permissionStates.forEach { permission ->
                                        PermissionStatusItem(
                                            permission = permission,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                navController.navigate(
                                                    Screen.PermissionTutorial.createRoute(permission.type.name)
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ==================== 调试工具（仅 Debug 构建打包）====================
            if (ReminderDebugTools.isEnabled) {
                item {
                    AnimatedVisibility(
                        visible = reminderEnabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        ReminderDebugTools.ToolsSection(
                            onShowMessage = { viewModel.postMessage(it) }
                        )
                    }
                }
            }
        }
    }

    // ==================== 对话框 ====================

    if (showLivePermissionDialog) {
        AppGlassAlertDialog(
            onDismissRequest = viewModel::hideLivePermissionDialog,
            title = { Text("设置实时通知权限") },
            text = { Text("请在系统通知设置中开启实时通知和横幅通知。OPPO 等系统需要同时开启这两项。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.hideLivePermissionDialog()
                    navController.navigate(Screen.PermissionTutorial.createRoute(PermissionType.LIVE_NOTIFICATION.name))
                }) {
                    Text("设置权限")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::hideLivePermissionDialog) {
                    Text("稍后")
                }
            }
        )
    }

    // 提前提醒时间（5–60 分钟）
    if (showMinutesSelector) {
        MinutesSelectorDialog(
            currentMinutes = defaultReminderMinutes,
            onSelect = { minutes ->
                viewModel.updateDefaultReminderMinutes(minutes)
                viewModel.hideMinutesSelector()
            },
            onDismiss = { viewModel.hideMinutesSelector() }
        )
    }
}

// ==================== 子组件 ====================

@Composable
internal fun reminderIconContainerColor(
    highlighted: Boolean = false,
    muted: Boolean = false,
): Color {
    val isGlassOrWallpaper = LocalGlassMaterial.current != GlassMaterial.NONE || LocalWallpaperEnabled.current
    val colors = MaterialTheme.colorScheme
    return when {
        muted -> if (isGlassOrWallpaper) colors.onSurface.copy(alpha = 0.08f) else colors.surfaceVariant
        highlighted -> if (isGlassOrWallpaper) colors.primary.copy(alpha = 0.18f) else colors.primaryContainer
        else -> if (isGlassOrWallpaper) colors.primary.copy(alpha = 0.12f) else colors.surfaceVariant
    }
}

/**
 * 提醒总开关区域
 */
@Composable
private fun ReminderMasterSwitch(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp),
                color = reminderIconContainerColor(highlighted = enabled, muted = !enabled)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (enabled) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "课程提醒",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (enabled) "已开启，将在上课前提醒你" else "开启后，将在上课前提醒你",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = "课程提醒总开关" }
            )
        }
    }
}

/**
 * 分类标题
 */
@Composable
internal fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
    )
}

/**
 * 通用设置项（点击跳转类型）
 */
@Composable
internal fun ReminderSettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(8.dp),
                color = reminderIconContainerColor()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            )
        }
    }
}

/**
 * 通用设置项（Switch 类型）
 */
@Composable
private fun ReminderSettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(8.dp),
                color = reminderIconContainerColor()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = title }
            )
        }
    }
}

/**
 * 权限状态列表项
 */
@Composable
private fun PermissionStatusItem(
    permission: PermissionState,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(8.dp),
                shape = RoundedCornerShape(4.dp),
                color = when (permission.isGranted) {
                    true -> MaterialTheme.colorScheme.primary
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            ) {}

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = permission.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = permission.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }

            if (permission.isGranted == true) {
                Text(
                    text = "已开启",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Text(
                    text = if (permission.isGranted == null) "去确认" else "去开启",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (permission.isGranted == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            )
        }
    }
}

/** 数字按整行吸附，单位固定在选中行右侧。 */
@Composable
private fun MinutesSelectorDialog(
    currentMinutes: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val min = CourseNotificationPolicy.MIN_UI_LEAD_MINUTES
    val max = CourseNotificationPolicy.MAX_UI_LEAD_MINUTES
    val initialIndex = currentMinutes.coerceIn(min, max) - min
    val wheel = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val rowHeight = with(LocalDensity.current) { maxOf(48.dp, 34.sp.toDp()) }
    val unitSpace = with(LocalDensity.current) { 40.sp.toDp() }
    val selectedIndex by remember(wheel) {
        derivedStateOf {
            val layout = wheel.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
                ?: wheel.firstVisibleItemIndex
        }
    }
    LaunchedEffect(wheel) {
        snapshotFlow { selectedIndex }.drop(1).collect {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("提前提醒时间") },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth().height(rowHeight * 3),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(rowHeight),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.primaryContainer,
                    border = BorderStroke(0.75.dp, colors.primary.copy(alpha = 0.25f)),
                ) {}
                LazyColumn(
                    state = wheel,
                    modifier = Modifier.fillMaxSize().testTag("reminder-minutes-wheel"),
                    contentPadding = PaddingValues(vertical = rowHeight),
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = wheel),
                ) {
                    items(max - min + 1) { index ->
                        val minutes = min + index
                        val active = selectedIndex == index
                        Box(
                            Modifier.fillMaxWidth().height(rowHeight)
                                .semantics {
                                    selected = active
                                    contentDescription = "$minutes 分钟"
                                }
                                .clickable { scope.launch { wheel.animateScrollToItem(index) } }
                                .padding(end = unitSpace),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = minutes.toString(),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                modifier = Modifier.graphicsLayer {
                                    val distance = abs(index - wheel.firstVisibleItemIndex -
                                        wheel.firstVisibleItemScrollOffset / rowHeight.toPx()).coerceAtMost(1f)
                                    alpha = 1f - 0.32f * distance
                                    scaleX = 1f - 0.26f * distance
                                    scaleY = scaleX
                                },
                            )
                        }
                    }
                }
                Text(
                    text = "分钟",
                    modifier = Modifier.offset(x = unitSpace / 2),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onPrimaryContainer,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSelect(min + selectedIndex) }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
