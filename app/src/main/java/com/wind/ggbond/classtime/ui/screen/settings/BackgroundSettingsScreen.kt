package com.wind.ggbond.classtime.ui.screen.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.BackgroundScheme
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundSettingsScreen(navController: NavController, viewModel: BackgroundSettingsViewModel = hiltViewModel()) {
    val library by viewModel.library.collectAsState()
    val appearance by viewModel.appearance.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val error by viewModel.error.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val selected = library.selected
    var pendingUri by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pendingUri = uri?.toString()
        editingId = null
    }
    LaunchedEffect(error) {
        error?.let { snackbar.showSnackbar(it); viewModel.clearError() }
    }
    val colorUri = pendingUri ?: library.images.firstOrNull { it.id == editingId }?.uri
    if (colorUri != null) WallpaperColorDialog(Uri.parse(colorUri), onDismiss = { pendingUri = null; editingId = null }) { color ->
        val id = editingId
        if (id == null) viewModel.add(Uri.parse(colorUri), color, selected?.timetableOnly ?: false)
        else viewModel.setColor(id, color)
        pendingUri = null
        editingId = null
    }
    library.images.firstOrNull { it.id == deletingId }?.let { scheme ->
        AlertDialog(onDismissRequest = { deletingId = null }, title = { Text("删除壁纸") },
            text = { Text("删除「${scheme.name}」及其课程配色，无法撤销。") },
            confirmButton = { TextButton(onClick = { viewModel.delete(scheme); deletingId = null }) { Text("删除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingId = null }) { Text("取消") } })
    }
    if (renamingId != null) AlertDialog(onDismissRequest = { renamingId = null }, title = { Text("壁纸名称") },
        text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it.take(40) }, singleLine = true, label = { Text("名称") }) },
        confirmButton = { TextButton(onClick = { renamingId?.let { viewModel.rename(it, renameText) }; renamingId = null }) { Text("保存") } },
        dismissButton = { TextButton(onClick = { renamingId = null }) { Text("取消") } })

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TopAppBar(title = { Text("背景与主题", style = MaterialTheme.typography.titleLarge) }, windowInsets = WindowInsets(0, 0, 0, 0),
            colors = wallpaperTopAppBarColors(), navigationIcon = {
                IconButton(onClick = { navController.navigateUp() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
            }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(.36f).clip(RoundedCornerShape(16.dp)).testTag("appearance-timetable-preview")) {
                TimetableLivePreview()
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("appearance-settings"),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    AppearanceSettings(appearance, seedColor = library.active?.seedColor ?: BackgroundScheme.DEFAULT_SEED_COLOR, enabled = !busy,
                        onModeChange = viewModel::setThemeMode,
                        onManualThemeChange = viewModel::selectManualTheme,
                        onPeriodChange = viewModel::setDarkPeriod)
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("壁纸", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (selected != null) TextButton(onClick = { picker.launch("image/*") }, enabled = !busy && library.images.size < 10,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
                                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("添加")
                            }
                        }
                        if (selected == null) Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { picker.launch("image/*") }
                                .padding(horizontal = 18.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(14.dp))
                                Text("选择图片", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (selected != null) {
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = if (LocalWallpaperEnabled.current) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow) {
                            Column {
                                ListItem(headlineContent = { Text("使用壁纸", style = MaterialTheme.typography.bodyMedium) },
                                    trailingContent = { Switch(checked = library.enabled, onCheckedChange = viewModel::setEnabled,
                                        enabled = !busy, modifier = Modifier.semantics { contentDescription = "使用壁纸" }) },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent))
                                var scopeMenu by remember { mutableStateOf(false) }
                                Box {
                                    ListItem(headlineContent = { Text("应用范围", style = MaterialTheme.typography.bodyMedium) },
                                        trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(if (selected.timetableOnly) "仅课表" else "整个应用", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp))
                                        } }, colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                        modifier = Modifier.clickable(enabled = !busy) { scopeMenu = true })
                                    DropdownMenu(expanded = scopeMenu, onDismissRequest = { scopeMenu = false }) {
                                        listOf("整个应用", "仅课表").forEachIndexed { index, label ->
                                            DropdownMenuItem(text = { Text(label) }, onClick = { viewModel.setScope(selected.id, index == 1); scopeMenu = false })
                                        }
                                    }
                                }
                                ListItem(headlineContent = { Text("主题色", style = MaterialTheme.typography.bodyMedium) },
                                    trailingContent = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(11.dp)).background(Color(selected.seedColor)))
                                        Icon(Icons.Outlined.Colorize, "从壁纸重新取色", Modifier.size(20.dp))
                                    } }, colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    modifier = Modifier.clickable(enabled = !busy) { editingId = selected.id })
                            }
                        }
                    }
                    if (library.enabled) item {
                        val dark = LocalAppDarkTheme.current
                        val visibility = if (dark) selected.darkScrimTransparency else selected.lightScrimTransparency
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WallpaperSlider("壁纸模糊度", selected.blurRadius.toFloat(), !busy,
                                { viewModel.previewBlur(selected.id, it.roundToInt()) }, viewModel::savePreview)
                            WallpaperSlider(if (dark) "深色背景可见度" else "浅色背景可见度", visibility * 100f, !busy,
                                { viewModel.previewTransparency(selected.id, dark, it / 100f) }, viewModel::savePreview)
                        }
                    }
                    item {
                        LazyRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(library.images, key = { it.id }) { scheme ->
                                var menu by remember { mutableStateOf(false) }
                                Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(88.dp, 104.dp).clip(RoundedCornerShape(14.dp))
                                        .border(if (scheme.id == selected.id) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                                        .selectable(scheme.id == selected.id, enabled = !busy, role = Role.RadioButton) { viewModel.select(scheme.id) }) {
                                        AsyncImage(scheme.uri, scheme.name, Modifier.fillMaxSize().padding(4.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                                    }
                                    Box {
                                        TextButton(onClick = { menu = true }) { Text(scheme.name, maxLines = 1) }
                                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                            DropdownMenuItem(text = { Text("重命名") }, onClick = { menu = false; renameText = scheme.name; renamingId = scheme.id })
                                            DropdownMenuItem(text = { Text("删除") }, onClick = { menu = false; deletingId = scheme.id })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperSlider(label: String, value: Float, enabled: Boolean, change: (Float) -> Unit, save: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("${value.roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, valueRange = 0f..100f, onValueChange = change, onValueChangeFinished = save,
            enabled = enabled, modifier = Modifier.semantics { contentDescription = label })
    }
}
