package com.wind.ggbond.classtime.ui.screen.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDropdownMenu
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences
import com.wind.ggbond.classtime.service.shiguang.ShiguangLoginCredentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShiguangAutoSyncScreen(
    navController: NavController,
    viewModel: ShiguangAutoSyncViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val binding by viewModel.binding.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val error by viewModel.error.collectAsState()
    val context = LocalContext.current
    val syncing = settings.lastStatus == "正在同步…"
    val syncFailed = settings.requiresUserAction ||
        listOf("失败", "无法", "错误", "不存在", "未找到", "失效", "不可用", "未能").any { settings.lastStatus.contains(it) }
    val syncSucceeded = settings.lastStatus == "课表已是最新" || settings.lastStatus.startsWith("新增") ||
        settings.lastStatus.startsWith("已与教务课表核对")
    var intervalExpanded by remember { mutableStateOf(false) }
    var confirmUnbind by remember { mutableStateOf(false) }
    var editCredentials by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setNotifyChanges(true)
        else viewModel.notificationPermissionDenied()
    }

    LaunchedEffect(error) {
        error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }

    if (confirmUnbind) {
        AppGlassAlertDialog(
            onDismissRequest = { confirmUnbind = false },
            title = { Text("解除教务绑定") },
            text = { Text("将停止自动同步并解除本地绑定，同时清除该校的教务登录态与已保存账号；已导入的课表不会删除。") },
            confirmButton = {
                TextButton(onClick = { viewModel.unbind(); confirmUnbind = false }) {
                    Text("解除绑定", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmUnbind = false }) { Text("取消") } }
        )
    }
    if (editCredentials && binding != null) {
        LoginCredentialsDialog(
            host = binding!!.loginUrl.toHttpUrlOrNull()?.host.orEmpty(),
            credentials = binding!!.credentials,
            onDismiss = { editCredentials = false },
            onSave = { username, password -> viewModel.saveCredentials(username, password) { editCredentials = false } },
            onClear = { viewModel.clearCredentials { editCredentials = false } }
        )
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
        topBar = {
            GlassTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("教务自动同步", fontWeight = FontWeight.SemiBold)
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Text("BETA", Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(
                start = 20.dp,
                top = 16.dp,
                end = 20.dp,
                bottom = 16.dp + navBarBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(binding?.schoolName ?: if (loading) "正在读取绑定…" else "尚未绑定教务系统",
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                if (binding != null) Text(binding!!.adapterName, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (binding != null) {
                                val needsAction = settings.requiresUserAction
                                Surface(shape = CircleShape,
                                    color = if (needsAction) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer) {
                                    Row(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(if (needsAction) Icons.Default.Warning else Icons.Default.CheckCircle, null,
                                            modifier = Modifier.size(15.dp), tint = if (needsAction) MaterialTheme.colorScheme.onErrorContainer
                                            else MaterialTheme.colorScheme.onSecondaryContainer)
                                        Text(if (needsAction) "待处理" else "已绑定", style = MaterialTheme.typography.labelMedium,
                                            color = if (needsAction) MaterialTheme.colorScheme.onErrorContainer
                                            else MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                            }
                        }
                        if (binding != null) {
                            if (settings.requiresUserAction) {
                                Text("登录需要处理，自动同步已暂停", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = { navController.navigate(Screen.SchoolSelection.route) },
                                contentPadding = PaddingValues(horizontal = 0.dp)) {
                                Text("更换或重新绑定教务系统")
                            }
                        } else if (!loading) {
                            Button(onClick = { navController.navigate(Screen.SchoolSelection.route) }, modifier = Modifier.fillMaxWidth()) {
                                Text("导入课表并绑定")
                            }
                        }
                    }
                }
            }

            item { SettingsSectionTitle("同步设置") }
            item {
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    borderWhenFlat = true,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (binding != null) {
                            ListItem(
                                leadingContent = { Icon(Icons.Outlined.Key, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary) },
                                headlineContent = { Text("登录信息") },
                                supportingContent = { Text(if (binding!!.credentials == null) "未设置" else "已加密保存") },
                                trailingContent = {
                                    TextButton(onClick = { editCredentials = true }) {
                                        Text(if (binding!!.credentials == null) "设置" else "编辑")
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            )
                        }
                        ListItem(
                            leadingContent = { Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text("自动同步") },
                            supportingContent = { Text(if (settings.requiresUserAction) "等待完成教务登录" else "启动课表时自动更新，并按设定间隔后台检查") },
                            trailingContent = {
                                Switch(
                                    checked = settings.enabled,
                                    onCheckedChange = viewModel::setEnabled,
                                    modifier = Modifier.semantics { contentDescription = "自动同步" },
                                    enabled = binding != null && !loading,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                        ListItem(
                            leadingContent = { Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text("同步间隔") },
                            supportingContent = { Text("冷启动自动检查（15 分钟内不重复），后台按此间隔兜底") },
                            trailingContent = {
                                Box {
                                    TextButton(onClick = { intervalExpanded = true }, enabled = binding != null) {
                                        Text(formatSyncInterval(settings.intervalHours))
                                    }
                                    AppGlassDropdownMenu(expanded = intervalExpanded, onDismissRequest = { intervalExpanded = false }) {
                                        ShiguangAutoSyncPreferences.UI_INTERVALS_HOURS.forEach { hours ->
                                            DropdownMenuItem(
                                                text = { Text(formatSyncIntervalOption(hours)) },
                                                onClick = { intervalExpanded = false; viewModel.setInterval(hours) },
                                            )
                                        }
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                        ListItem(
                            leadingContent = { Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text("课程变化通知") },
                            trailingContent = {
                                Switch(
                                    checked = settings.notifyChanges,
                                    modifier = Modifier.semantics { contentDescription = "课程变化通知" },
                                    onCheckedChange = { enabled ->
                                        if (enabled && Build.VERSION.SDK_INT >= 33 &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        else viewModel.setNotifyChanges(enabled)
                                    },
                                    enabled = binding != null && !loading
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }

            item {
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(when {
                            syncFailed -> MaterialTheme.colorScheme.errorContainer
                            syncSucceeded -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }),
                            contentAlignment = Alignment.Center) {
                            if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(when {
                                syncFailed -> Icons.Default.Warning
                                syncSucceeded -> Icons.Default.CheckCircle
                                else -> Icons.Default.CloudSync
                            },
                                contentDescription = null, modifier = Modifier.size(20.dp),
                                tint = when {
                                    syncFailed -> MaterialTheme.colorScheme.onErrorContainer
                                    syncSucceeded -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                })
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("最近同步", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(settings.lastStatus.ifBlank { "尚未同步" }, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (syncFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            if (settings.lastSyncAt > 0) Text(
                                SYNC_TIME_FORMAT.format(Instant.ofEpochMilli(settings.lastSyncAt).atZone(ZoneId.systemDefault())),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = viewModel::syncNow,
                    enabled = binding != null && !loading && !syncing,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Default.Sync, null, Modifier.size(20.dp))
                    Spacer(Modifier.size(9.dp))
                    Text(if (syncing) "正在同步" else "立即同步")
                }
            }
            if (binding != null) {
                item {
                    TextButton(onClick = { confirmUnbind = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("解除绑定", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

private val SYNC_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm")

private fun formatSyncInterval(hours: Int): String = when (hours) {
    24 -> "每天"
    48 -> "每 2 天"
    72 -> "每 3 天"
    else -> "每 $hours 小时"
}

private fun formatSyncIntervalOption(hours: Int): String = when (hours) {
    24 -> "每天（推荐）"
    else -> formatSyncInterval(hours)
}

@Composable
private fun LoginCredentialsDialog(
    host: String,
    credentials: ShiguangLoginCredentials?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onClear: () -> Unit
) {
    var username by remember { mutableStateOf(credentials?.username.orEmpty()) }
    var password by remember { mutableStateOf(credentials?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }
    val fieldColors = glassOutlinedTextFieldColors()
    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("教务登录信息") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(host, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(username, { username = it }, label = { Text("账号") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                OutlinedTextField(password, { password = it }, label = { Text("密码") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "隐藏密码" else "显示密码")
                        }
                    })
                Text("登录失效时自动填写；仅加密保存在本机。", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (credentials != null) TextButton(onClick = onClear) { Text("清除登录信息") }
            }
        },
        confirmButton = {
            TextButton(enabled = username.isNotBlank() && password.isNotEmpty(),
                onClick = { onSave(username, password) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
