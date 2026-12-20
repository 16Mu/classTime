package com.wind.ggbond.classtime.ui.screen.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.R
import com.wind.ggbond.classtime.ui.components.PreferenceIcon
import com.wind.ggbond.classtime.ui.components.PreferenceItemText
import com.wind.ggbond.classtime.ui.components.PreferenceNavigationItem
import com.wind.ggbond.classtime.ui.components.PreferenceSectionTitle
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.settings.SettingsViewModel
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalBottomBarClearance
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassBackdropHost
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassChromeSurface
import com.wind.ggbond.classtime.ui.theme.glass.glassScrollableContentSource
import com.wind.ggbond.classtime.util.AppLogger
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    navController: NavController,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    mainViewModel: com.wind.ggbond.classtime.ui.viewmodel.MainViewModel = hiltViewModel()
) {
    val compactModeEnabled by settingsViewModel.compactModeEnabled.collectAsState()
    val showWeekendEnabled by settingsViewModel.showWeekendEnabled.collectAsState()
    val reminderEnabled by settingsViewModel.reminderEnabled.collectAsState()
    val defaultReminderMinutes by settingsViewModel.defaultReminderMinutes.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        settingsViewModel.messageEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun hapticClick(onClick: () -> Unit): () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }

    fun hapticToggle(onToggle: (Boolean) -> Unit): (Boolean) -> Unit = { value ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onToggle(value)
    }

    val glassMaterial = LocalGlassMaterial.current
    val backdropHost = LocalGlassBackdropHost.current
    val bottomClearance = LocalBottomBarClearance.current
    val isGlassEnabled = glassMaterial != GlassMaterial.NONE
    val colors = MaterialTheme.colorScheme

    Scaffold(
        contentWindowInsets = if (isGlassEnabled) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomClearance),
            )
        },
        topBar = {
            TopAppBar(
                modifier = Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.TOP_APP_BAR,
                    shape = RectangleShape,
                    useDynamicContent = false,
                    symmetricLens = false,
                ),
                colors = if (isGlassEnabled) {
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                        navigationIconContentColor = colors.onSurface,
                        titleContentColor = colors.onSurface,
                        actionIconContentColor = colors.onSurface,
                    )
                } else {
                    com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors()
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("我的") },
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .glassScrollableContentSource(
                    host = backdropHost,
                    material = glassMaterial,
                    enabled = true,
                ),
            contentPadding = PaddingValues(bottom = 32.dp + bottomClearance)
        ) {
            // === 课表配置 ===
            item { PreferenceSectionTitle("课表配置", isFirst = true) }
            item { PreferenceNavigationItem(Icons.Default.CalendarToday, "课表管理", "管理课表信息和学期日期", hapticClick { navController.navigate(Screen.SemesterManagement.createRoute()) }) }
            item { PreferenceNavigationItem(Icons.Default.Numbers, "课表设置", "", hapticClick { navController.navigate(Screen.SectionCountConfig.route) }) }
            item { PreferenceNavigationItem(Icons.Default.Schedule, "上下课时间", "配置每节课的起止时间", hapticClick { navController.navigate(Screen.ClassTimeConfig.createRoute()) }) }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }

            // === 显示偏好 ===
            item { PreferenceSectionTitle("显示偏好") }
            item { PreferenceNavigationItem(Icons.Default.Style, "课表外观", "", hapticClick { navController.navigate(Screen.CourseCardStyle.route) }) }
            item { ProfileSwitchItem(Icons.Default.ViewCompact, "课程聚焦", "收缩空白行列，放大课程内容", compactModeEnabled, hapticToggle { settingsViewModel.updateCompactModeEnabled(it) }) }
            item { ProfileSwitchItem(Icons.Default.Weekend, "显示周末", if (showWeekendEnabled) "周一到周日" else "周一到周五", showWeekendEnabled, hapticToggle { settingsViewModel.updateShowWeekendEnabled(it) }) }
            item { PreferenceNavigationItem(Icons.Default.Wallpaper, "背景与主题", "", hapticClick { navController.navigate(Screen.BackgroundSettings.route) }) }
            item { PreferenceNavigationItem(Icons.Default.Palette, "课程颜色", "", hapticClick { navController.navigate(Screen.CourseColorSettings.route) }) }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }

            // === 提醒设置 ===
            item { PreferenceSectionTitle("提醒设置") }
            item { PreferenceNavigationItem(Icons.Default.Notifications, "课程提醒", if (reminderEnabled) "已开启，提前 $defaultReminderMinutes 分钟通知" else "点击配置提醒选项", hapticClick { navController.navigate(Screen.ReminderSettings.route) }) }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }

            item { PreferenceSectionTitle("教务同步") }
            item { PreferenceNavigationItem(Icons.Default.Sync, "教务自动同步", "设置同步间隔与课程变化通知", hapticClick { navController.navigate(Screen.ShiguangAutoSync.route) }) }
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }

            // === 关于 ===
            item { PreferenceSectionTitle("关于") }
            item { PreferenceNavigationItem(Icons.Default.Info, "关于时课", "v${com.wind.ggbond.classtime.BuildConfig.VERSION_NAME}",
                hapticClick { navController.navigate(Screen.About.route) }) }
            item { PreferenceNavigationItem(Icons.Default.WarningAmber, stringResource(id = R.string.disclaimer_title), stringResource(id = R.string.disclaimer_subtitle), { settingsViewModel.showDisclaimerDialog() }) }

            // === 危险区域 ===
            item { Spacer(Modifier.height(24.dp)) }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.2f)) }
            item { ProfileDangerItem(Icons.Default.DeleteForever, "清除所有数据", "删除所有课程、学期和设置，不可恢复", { settingsViewModel.showClearDataDialog() }) }
        }
    }

    if (settingsViewModel.showClearDataDialog.collectAsState().value) {
        AlertDialog(
            onDismissRequest = { settingsViewModel.hideClearDataDialog() },
            title = { Text("清除所有数据") },
            text = { Text("此操作将删除所有课程、学期和设置信息，且无法恢复。确定要继续吗？") },
            confirmButton = {
                TextButton(hapticClick {
                    settingsViewModel.clearAllData()
                    settingsViewModel.hideClearDataDialog()
                }) { Text("清除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(hapticClick { settingsViewModel.hideClearDataDialog() }) { Text("取消") }
            }
        )
    }

    if (settingsViewModel.showDisclaimerDialog.collectAsState().value) {
        val disclaimerText = remember {
            try {
                context.assets.open("disclaimer.txt").use { inputStream ->
                    java.io.BufferedReader(java.io.InputStreamReader(inputStream, "UTF-8")).use { it.readText() }
                }
            } catch (_: Exception) { context.getString(R.string.disclaimer_content) }
        }
        AlertDialog(
            onDismissRequest = { settingsViewModel.hideDisclaimerDialog() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = "警告", Modifier.size(24.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text("免责声明")
                }
            },
            text = {
                LazyColumn(Modifier.fillMaxWidth()) {
                    item { Text(disclaimerText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            },
            confirmButton = {
                TextButton(hapticClick { settingsViewModel.hideDisclaimerDialog() }) { Text(stringResource(id = R.string.disclaimer_acknowledge)) }
            }
        )
    }


}

// ==================== 共享子组件 ====================

@Composable
private fun ProfileRowContent(
    icon: ImageVector, iconContainerColor: Color, iconTint: Color,
    title: String, subtitle: String, titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable () -> Unit = {}
) {
    Surface(Modifier.fillMaxWidth(), color = Color.Transparent) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreferenceIcon(icon, iconContainerColor, iconTint)
            Spacer(Modifier.width(12.dp))
            PreferenceItemText(title, subtitle, titleColor)
            trailing()
        }
    }
}

// ==================== 行项目组件 ====================

@Composable
private fun ProfileSwitchItem(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    ProfileRowContent(icon, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.primary, title, subtitle,
        titleColor = if (!enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else MaterialTheme.colorScheme.onSurface
    ) {
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun ProfileDangerItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(onClick = onClick), color = Color.Transparent) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreferenceIcon(icon, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(12.dp))
            PreferenceItemText(title, subtitle, MaterialTheme.colorScheme.error)
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
        }
    }
}
