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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.ui.screen.scheduleimport.TransferBack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(nav: NavController, update: com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val context = LocalContext.current
    val updateState by update.updateState.collectAsState()
    var showAcknowledgements by remember { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }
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

    Scaffold(topBar = { TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0), colors = com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors(),title = { Text("关于时课") }, navigationIcon = { TransferBack(nav::navigateUp) }) },
        snackbarHost = { SnackbarHost(messages) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            AboutIdentity()
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column {
                    ListItem(headlineContent = { Text("构建时间") }, supportingContent = { Text(buildTime ?: "读取中") },
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent))
                    ListItem(headlineContent = { Text(when (val state = updateState) {
                        is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.Checking -> "正在检查更新…"
                        is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.NoUpdate -> "已是最新版本"
                        is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.Error -> "检查失败，点击重试"
                        else -> "检查应用更新"
                    }) }, modifier = Modifier.clickable(enabled = updateState !is com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.Checking) { update.checkUpdate(true) },
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent))
                }
            }
            ListItem(headlineContent = { Text("开源致谢") },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                modifier = Modifier.clickable { showAcknowledgements = true })
            Spacer(Modifier.height(12.dp))
            Text("反馈", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.titleSmall)
            ListItem(headlineContent = { Text("GitHub Issues") }, modifier = Modifier.clickable {
                open(Intent.ACTION_VIEW, "https://github.com/16Mu/classTime/issues")
            })
            ListItem(headlineContent = { Text("classtime@ggbondpy.xin") }, modifier = Modifier.clickable {
                open(Intent.ACTION_SENDTO, "mailto:classtime@ggbondpy.xin")
            })
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showAcknowledgements) ModalBottomSheet(onDismissRequest = { showAcknowledgements = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text("开源致谢", Modifier.padding(horizontal = 24.dp, vertical = 12.dp), style = MaterialTheme.typography.titleLarge)
            acknowledgements.forEach { (name, role, url) ->
                ListItem(headlineContent = { Text(name) }, supportingContent = { Text(role) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.clickable { open(Intent.ACTION_VIEW, url) })
            }
        }
    }
    val available = updateState as? com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel.UpdateState.UpdateAvailable
    if (available != null) com.wind.ggbond.classtime.ui.components.UpdateDialog(
        versionInfo = available.versionInfo, currentVersion = BuildConfig.VERSION_NAME,
        onDismiss = update::dismissUpdate,
        onDownload = { update.dismissUpdate(); open(Intent.ACTION_VIEW, it) })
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

private val acknowledgements = listOf(
    Triple("拾光课表适配仓库", "教务适配 · MIT", "https://github.com/ShiGuangSchedule/shiguang_warehouse"),
    Triple("AndroidX", "Compose、Room、WorkManager、Glance · Apache-2.0", "https://github.com/androidx/androidx"),
    Triple("Hilt", "依赖注入 · Apache-2.0", "https://github.com/google/dagger"),
    Triple("OkHttp", "网络请求 · Apache-2.0", "https://github.com/square/okhttp"),
    Triple("MaterialKolor", "主题配色 · Apache-2.0", "https://github.com/jordond/MaterialKolor"),
    Triple("ZXing", "二维码编解码 · Apache-2.0", "https://github.com/zxing/zxing"),
    Triple("ZXing Android Embedded", "连续相机扫码 · Apache-2.0", "https://github.com/journeyapps/zxing-android-embedded"),
    Triple("TXQR", "动态二维码传输方案参考 · MIT", "https://github.com/divan/txqr"),
    Triple("Coil", "图片加载 · Apache-2.0", "https://github.com/coil-kt/coil")
)
