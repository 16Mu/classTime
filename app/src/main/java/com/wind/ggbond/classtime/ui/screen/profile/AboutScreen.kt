package com.wind.ggbond.classtime.ui.screen.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.scheduleimport.TransferBack
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AboutScreen(nav: NavController, update: com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val context = LocalContext.current
    val updateState by update.updateState.collectAsState()
    val downloadState by update.downloadState.collectAsState()
    val messages = remember { SnackbarHostState() }
    LaunchedEffect(updateState) {
        when (val state = updateState) {
            is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.NoUpdate -> {
                messages.showSnackbar("已是最新版本")
                update.resetUpdateState()
            }
            is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.Error -> {
                messages.showSnackbar("检查失败：${state.message}")
                update.resetUpdateState()
            }
            else -> Unit
        }
    }
    val scope = rememberCoroutineScope()
    val buildTime by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("build-time.txt").bufferedReader().use { it.readText().trim() } }
                .getOrNull()?.takeIf { it.isNotEmpty() } ?: "此构建未记录"
        }
    }
    fun open(action: String, uri: String) {
        if (!openUrl(context, action, uri)) scope.launch { messages.showSnackbar("此设备没有可打开此链接的应用") }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("关于时课") },
                navigationIcon = { TransferBack(nav::navigateUp) },
            )
        },
        snackbarHost = { SnackbarHost(messages, modifier = Modifier.navigationBarsPadding()) }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            AboutIdentity()
            GlassPanelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            ) {
                Column {
                    ListItem(
                        headlineContent = { Text("构建时间") },
                        supportingContent = { Text(buildTime ?: "读取中") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                when (val state = updateState) {
                                    is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.Checking -> "正在检查更新…"
                                    is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.NoUpdate -> "已是最新版本"
                                    is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.Error -> "检查失败，点击重试"
                                    else -> "检查应用更新"
                                }
                            )
                        },
                        modifier = Modifier.clickable(enabled = updateState !is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.Checking) {
                            update.checkUpdate(true)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassPanelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            ) {
                ListItem(
                    headlineContent = { Text("开源致谢") },
                    supportingContent = { Text("致谢仓库与贡献者名单") },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { nav.navigate(Screen.Acknowledgements.route) },
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("反馈", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.titleSmall)
            GlassPanelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            ) {
                Column {
                    ListItem(
                        headlineContent = { Text("GitHub Issues") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            open(Intent.ACTION_VIEW, "https://github.com/16Mu/classTime/issues")
                        },
                    )
                    ListItem(
                        headlineContent = { Text("classtime@ggbondpy.xin") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            open(Intent.ACTION_SENDTO, "mailto:classtime@ggbondpy.xin")
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
    val available = updateState as? com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.UpdateAvailable
    if (available != null) com.wind.ggbond.classtime.ui.components.UpdateDialog(
        versionInfo = available.versionInfo,
        currentVersion = BuildConfig.VERSION_NAME,
        onDismiss = { update.dismissUpdate() },
        onDownload = { url ->
            update.startDownload(url, available.versionInfo.sha256, available.versionInfo.effectiveReleasePageUrl())
        },
        downloadState = downloadState,
        onDownloadApk = { url ->
            update.startDownload(url, available.versionInfo.sha256, available.versionInfo.effectiveReleasePageUrl())
        },
        onInstall = { file -> update.installApk(file) },
        onResetDownload = { update.resetDownloadState() },
        currentVersionCode = BuildConfig.VERSION_CODE
    )
}

@Composable
internal fun AboutIdentity() {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(painterResource(com.wind.ggbond.classtime.R.drawable.about_logo), "时课标志",
            Modifier.size(112.dp).clip(RoundedCornerShape(28.dp)))
        Text("时课", style = MaterialTheme.typography.headlineLarge)
        Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun openUrl(context: Context, action: String, uri: String): Boolean = try {
    context.startActivity(Intent(action, Uri.parse(uri)))
    true
} catch (_: android.content.ActivityNotFoundException) {
    false
}
