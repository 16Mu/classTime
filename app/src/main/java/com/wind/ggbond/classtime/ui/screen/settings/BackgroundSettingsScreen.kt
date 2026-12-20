package com.wind.ggbond.classtime.ui.screen.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.BackgroundScheme
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperLayer
import com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_WALLPAPERS = 10

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundSettingsScreen(
    navController: NavController,
    viewModel: BackgroundSettingsViewModel = hiltViewModel(),
) {
    val library by viewModel.library.collectAsState()
    val appearance by viewModel.appearance.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val error by viewModel.error.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val haptic = rememberAppHapticFeedback()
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
        error?.let {
            haptic.reject()
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }

    val colorUri = pendingUri ?: library.images.firstOrNull { it.id == editingId }?.uri
    if (colorUri != null) {
        WallpaperColorDialog(
            uri = Uri.parse(colorUri),
            onDismiss = {
                pendingUri = null
                editingId = null
            },
        ) { color ->
            haptic.confirm()
            val id = editingId
            if (id == null) viewModel.add(Uri.parse(colorUri), color, selected?.timetableOnly ?: false)
            else viewModel.setColor(id, color)
            pendingUri = null
            editingId = null
        }
    }

    library.images.firstOrNull { it.id == deletingId }?.let { scheme ->
        AlertDialog(
            onDismissRequest = { deletingId = null },
            icon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("删除壁纸") },
            text = { Text("删除「${scheme.name}」及其课程配色，无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.reject()
                        viewModel.delete(scheme)
                        deletingId = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { haptic.click(); deletingId = null }) {
                    Text("取消")
                }
            },
        )
    }

    if (renamingId != null) {
        AlertDialog(
            onDismissRequest = { renamingId = null },
            icon = { Icon(Icons.Outlined.Edit, null) },
            title = { Text("壁纸名称") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(40) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("名称") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.confirm()
                        renamingId?.let { viewModel.rename(it, renameText) }
                        renamingId = null
                    },
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { haptic.click(); renamingId = null }) {
                    Text("取消")
                }
            },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("背景与主题", style = MaterialTheme.typography.titleLarge) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = wallpaperTopAppBarColors(),
                navigationIcon = {
                    IconButton(onClick = { haptic.click(); navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("appearance-settings"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "appearance-card") {
                AppearanceSettings(
                    preferences = appearance,
                    seedColor = library.active?.seedColor ?: BackgroundScheme.DEFAULT_SEED_COLOR,
                    enabled = !busy,
                    onModeChange = { haptic.tick(); viewModel.setThemeMode(it) },
                    onManualThemeChange = { haptic.tick(); viewModel.selectManualTheme(it) },
                    onPeriodChange = { start, end -> haptic.confirm(); viewModel.setDarkPeriod(start, end) },
                )
            }

            if (selected == null) {
                item(key = "empty-wallpaper-card") {
                    EmptyWallpaperCard(
                        busy = busy,
                        onPickImage = {
                            haptic.click()
                            picker.launch("image/*")
                        },
                    )
                }
            } else {
                item(key = "wallpaper-library-card") {
                    WallpaperLibraryCard(
                        images = library.images,
                        selected = selected,
                        enabled = library.enabled,
                        busy = busy,
                        onToggleEnabled = { haptic.tick(); viewModel.setEnabled(it) },
                        onSelectWallpaper = { haptic.tick(); viewModel.select(it) },
                        onAddWallpaper = { haptic.click(); picker.launch("image/*") },
                        onPickColor = { haptic.click(); editingId = selected.id },
                        onRename = {
                            haptic.click()
                            renameText = selected.name
                            renamingId = selected.id
                        },
                        onDelete = {
                            haptic.reject()
                            deletingId = selected.id
                        },
                        onScopeChange = { timetableOnly ->
                            if (selected.timetableOnly != timetableOnly) {
                                haptic.tick()
                                viewModel.setScope(selected.id, timetableOnly)
                            }
                        },
                    )
                }

                if (library.enabled) {
                    item(key = "wallpaper-effect-card") {
                        val dark = LocalAppDarkTheme.current
                        WallpaperEffectCard(
                            selected = selected,
                            dark = dark,
                            busy = busy,
                            onPreviewBlur = { viewModel.previewBlur(selected.id, it) },
                            onPreviewTransparency = { viewModel.previewTransparency(selected.id, dark, it) },
                            onSavePreview = viewModel::savePreview,
                            onReset = {
                                haptic.confirm()
                                viewModel.resetEffects(selected.id, dark)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyWallpaperCard(
    busy: Boolean,
    onPickImage: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = settingsSectionContainerColor(),
        border = BorderStroke(0.5.dp, settingsSectionBorderColor()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !busy, onClick = onPickImage)
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "壁纸",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "从相册导入图片，自动提取配套主题色（最多 $MAX_WALLPAPERS 张）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onPickImage,
                enabled = !busy,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("选择图片", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun WallpaperLibraryCard(
    images: List<BackgroundScheme>,
    selected: BackgroundScheme,
    enabled: Boolean,
    busy: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectWallpaper: (String) -> Unit,
    onAddWallpaper: () -> Unit,
    onPickColor: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onScopeChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = settingsSectionContainerColor(),
        border = BorderStroke(0.5.dp, settingsSectionBorderColor()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Wallpaper,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "使用壁纸",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${selected.name} · ${images.size}/$MAX_WALLPAPERS",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = "使用壁纸" },
                )
            }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(images, key = { it.id }) { scheme ->
                    WallpaperPosterTile(
                        scheme = scheme,
                        selected = scheme.id == selected.id,
                        enabled = !busy,
                        onClick = { onSelectWallpaper(scheme.id) },
                    )
                }
                if (images.size < MAX_WALLPAPERS) {
                    item(key = "add-wallpaper-tile") {
                        AddWallpaperTile(
                            enabled = !busy,
                            onClick = onAddWallpaper,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WallpaperQuickActionButton(
                    label = "主题色",
                    icon = Icons.Outlined.Colorize,
                    swatchColor = Color(selected.seedColor),
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1.15f)
                        .semantics { contentDescription = "从壁纸重新取色" },
                    onClick = onPickColor,
                )
                WallpaperQuickActionButton(
                    label = "重命名",
                    icon = Icons.Outlined.Edit,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    onClick = onRename,
                )
                WallpaperQuickActionButton(
                    label = "删除",
                    icon = Icons.Outlined.DeleteOutline,
                    destructive = true,
                    enabled = !busy,
                    modifier = Modifier.weight(0.9f),
                    onClick = onDelete,
                )
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "应用范围",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                ScopeSegmentedControl(
                    timetableOnly = selected.timetableOnly,
                    enabled = !busy,
                    onSelect = onScopeChange,
                )
            }
        }
    }
}

@Composable
private fun WallpaperPosterTile(
    scheme: BackgroundScheme,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        label = "wallpaperTileBorder",
    )
    Box(
        modifier = Modifier
            .size(width = 92.dp, height = 124.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(if (selected) 2.5.dp else 0.8.dp, borderColor, RoundedCornerShape(16.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        AsyncImage(
            model = scheme.uri,
            contentDescription = scheme.name,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (selected) 3.dp else 0.dp)
                .clip(RoundedCornerShape(if (selected) 13.dp else 16.dp)),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(42.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)),
                    )
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(scheme.seedColor))
                    .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape),
            )
            Text(
                text = scheme.name,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun AddWallpaperTile(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(width = 92.dp, height = 124.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "添加",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WallpaperQuickActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    swatchColor: Color? = null,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val containerColor = if (destructive) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    }
    val contentColor = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (swatchColor != null) {
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Spacer(Modifier.width(5.dp))
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = contentColor,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ScopeSegmentedControl(
    timetableOnly: Boolean,
    enabled: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
    ) {
        Row(
            modifier = Modifier
                .padding(3.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(false to "整个应用", true to "仅课表").forEach { (isTimetableOnly, label) ->
                val active = timetableOnly == isTimetableOnly
                val bg by animateColorAsState(
                    targetValue = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                    label = "scopeSegmentBg",
                )
                val fg by animateColorAsState(
                    targetValue = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "scopeSegmentFg",
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(bg)
                        .selectable(
                            selected = active,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(isTimetableOnly) },
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = fg,
                    )
                }
            }
        }
    }
}

@Composable
private fun WallpaperEffectCard(
    selected: BackgroundScheme,
    dark: Boolean,
    busy: Boolean,
    onPreviewBlur: (Int) -> Unit,
    onPreviewTransparency: (Float) -> Unit,
    onSavePreview: () -> Unit,
    onReset: () -> Unit,
) {
    val visibility = if (dark) selected.darkScrimTransparency else selected.lightScrimTransparency
    val defaultVisibility = if (dark) 0.25f else 0.40f
    val isCustomized = selected.blurRadius != 0 || abs(visibility - defaultVisibility) > 0.01f

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = settingsSectionContainerColor(),
        border = BorderStroke(0.5.dp, settingsSectionBorderColor()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "壁纸效果",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (dark) "当前调节深色外观下的模糊与通透度" else "当前调节浅色外观下的模糊与通透度",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isCustomized) {
                    TextButton(
                        onClick = onReset,
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("重置", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        0.5.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(16.dp),
                    )
                    .testTag("appearance-wallpaper-preview"),
            ) {
                WallpaperLayer(selected, livePreview = true)
            }

            WallpaperSlider(
                label = "壁纸模糊度",
                icon = Icons.Outlined.BlurOn,
                startHint = "原图",
                endHint = "柔和",
                value = selected.blurRadius.toFloat(),
                enabled = !busy,
                change = { onPreviewBlur(it.roundToInt()) },
                save = onSavePreview,
            )

            WallpaperSlider(
                label = if (dark) "深色背景可见度" else "浅色背景可见度",
                icon = Icons.Outlined.Opacity,
                startHint = "柔和遮罩",
                endHint = "更清晰",
                value = visibility * 100f,
                enabled = !busy,
                change = { onPreviewTransparency(it / 100f) },
                save = onSavePreview,
            )
        }
    }
}

@Composable
private fun WallpaperSlider(
    label: String,
    icon: ImageVector,
    startHint: String,
    endHint: String,
    value: Float,
    enabled: Boolean,
    change: (Float) -> Unit,
    save: () -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
                Text(
                    text = "${value.roundToInt()}%",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Slider(
            value = value,
            valueRange = 0f..100f,
            onValueChange = change,
            onValueChangeFinished = {
                haptic.tick()
                save()
            },
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = startHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = endHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
