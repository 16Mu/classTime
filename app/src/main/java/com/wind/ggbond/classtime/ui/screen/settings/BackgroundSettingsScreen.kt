package com.wind.ggbond.classtime.ui.screen.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.selection.toggleable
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
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.BackgroundScheme
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassCapabilityLevel
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import com.wind.ggbond.classtime.ui.theme.glass.rememberGlassCapability
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_WALLPAPERS = 10

private enum class BackgroundSettingsTab(
    val label: String,
    val tag: String,
    val icon: ImageVector,
) {
    APPEARANCE("外观", "bg-tab-appearance", Icons.Outlined.Contrast),
    WALLPAPER("壁纸", "bg-tab-wallpaper", Icons.Outlined.Wallpaper),
    GLASS("玻璃材质", "bg-tab-glass", Icons.Outlined.AutoAwesome),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundSettingsScreen(
    navController: NavController,
    viewModel: BackgroundSettingsViewModel = hiltViewModel(),
) {
    val library by viewModel.library.collectAsState()
    val appearance by viewModel.appearance.collectAsState()
    val glassPrefs by viewModel.glassPreferences.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val error by viewModel.error.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val haptic = rememberAppHapticFeedback()
    val selected = library.selected

    var activeTab by rememberSaveable { mutableStateOf(BackgroundSettingsTab.APPEARANCE) }

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.commitGlassPreview()
        }
    }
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
            if (id == null) {
                viewModel.add(Uri.parse(colorUri), color, selected?.timetableOnly ?: false)
                activeTab = BackgroundSettingsTab.WALLPAPER
            } else {
                viewModel.setColor(id, color)
            }
            pendingUri = null
            editingId = null
        }
    }

    library.images.firstOrNull { it.id == deletingId }?.let { scheme ->
        AppGlassAlertDialog(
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
        AppGlassAlertDialog(
            onDismissRequest = { renamingId = null },
            icon = { Icon(Icons.Outlined.Edit, null) },
            title = { Text("壁纸名称") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(40) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = glassOutlinedTextFieldColors(),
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
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
        topBar = {
            GlassTopAppBar(
                title = { Text("背景与主题", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { haptic.click(); navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // 顶部固定合一实时预览台：无论切换外观、壁纸还是玻璃材质，均实时联动所见即所得
            UnifiedThemeGlassPreview(
                glassPrefs = glassPrefs,
                selectedWallpaper = selected,
                wallpaperEnabled = library.enabled,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )

            // 紧凑 3 分段 Tab 导航条（大幅压缩原 3 屏纵深至单屏内舒适交互）
            BackgroundSettingsTabBar(
                activeTab = activeTab,
                wallpaperCount = library.images.size,
                glassActive = glassPrefs.material != GlassMaterial.NONE,
                onSelectTab = { tab ->
                    if (activeTab != tab) {
                        haptic.tick()
                        activeTab = tab
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
            )

            // 下方独立轻滚动面板：仅展示当前 Tab 紧凑内容（≤ 1 屏）
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("appearance-settings"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = 18.dp + navBarBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (activeTab) {
                    BackgroundSettingsTab.APPEARANCE -> {
                        item(key = "appearance-card") {
                            AppearanceSettings(
                                preferences = appearance,
                                seedColor = library.active?.seedColor ?: BackgroundScheme.DEFAULT_SEED_COLOR,
                                enabled = !busy,
                                onModeChange = { haptic.tick(); viewModel.setThemeMode(it) },
                                onManualThemeChange = { haptic.tick(); viewModel.selectManualTheme(it) },
                                onPeriodChange = { start, end -> haptic.confirm(); viewModel.setDarkPeriod(start, end) },
                                onOpenCourseColors = {
                                    navController.navigate(Screen.CourseColorSettings.route)
                                },
                            )
                        }
                    }

                    BackgroundSettingsTab.WALLPAPER -> {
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
                                    WallpaperEffectControlsCard(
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

                    BackgroundSettingsTab.GLASS -> {
                        item(key = "glass-material-card") {
                            GlassMaterialControlsCard(
                                glassPrefs = glassPrefs,
                                enabled = !busy,
                                onSelectMaterial = { viewModel.selectGlassMaterial(it) },
                                onPreviewIntensity = { viewModel.previewGlassIntensity(it) },
                                onCommitPreview = viewModel::commitGlassPreview,
                                onApplyToCourseCardsChange = { viewModel.setGlassApplyToCourseCards(it) },
                                onApplyToDialogsChange = { viewModel.setGlassApplyToDialogs(it) },
                                onReduceOnLowPowerChange = { viewModel.setGlassReduceOnLowPower(it) },
                                onReset = { viewModel.resetGlassPreferences() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundSettingsTabBar(
    activeTab: BackgroundSettingsTab,
    wallpaperCount: Int,
    glassActive: Boolean,
    onSelectTab: (BackgroundSettingsTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassPanelSurface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        borderWhenFlat = true,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BackgroundSettingsTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    label = "bgTabBg",
                )
                val fg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "bgTabFg",
                )
                val badgeText = when (tab) {
                    BackgroundSettingsTab.WALLPAPER -> if (wallpaperCount > 0) " $wallpaperCount" else ""
                    BackgroundSettingsTab.GLASS -> if (glassActive) " · 开" else ""
                    BackgroundSettingsTab.APPEARANCE -> ""
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .testTag(tab.tag)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelectTab(tab) },
                        )
                        .padding(horizontal = 6.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = fg,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = tab.label + badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
    GlassPanelSurface(
        shape = RoundedCornerShape(20.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        borderWhenFlat = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !busy, onClick = onPickImage)
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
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
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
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
    GlassPanelSurface(
        shape = RoundedCornerShape(20.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        borderWhenFlat = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Wallpaper,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "使用壁纸",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${selected.name} · ${images.size}/$MAX_WALLPAPERS",
                        style = MaterialTheme.typography.labelSmall,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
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
            .size(width = 76.dp, height = 102.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(if (selected) 2.5.dp else 0.8.dp, borderColor, RoundedCornerShape(14.dp))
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
                .clip(RoundedCornerShape(if (selected) 11.dp else 14.dp)),
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(34.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(scheme.seedColor))
                    .border(0.8.dp, Color.White.copy(alpha = 0.8f), CircleShape),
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
                    .padding(5.dp)
                    .size(19.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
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
            .size(width = 76.dp, height = 102.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(30.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "添加",
                style = MaterialTheme.typography.labelSmall,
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
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.48f)
    }
    val contentColor = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (swatchColor != null) {
                Box(
                    Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Spacer(Modifier.width(4.dp))
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = contentColor,
            )
            Spacer(Modifier.width(4.dp))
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
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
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
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .selectable(
                            selected = active,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(isTimetableOnly) },
                        )
                        .padding(horizontal = 11.dp, vertical = 6.dp),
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
private fun WallpaperEffectControlsCard(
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

    GlassPanelSurface(
        shape = RoundedCornerShape(20.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        borderWhenFlat = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "壁纸调节",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (dark) "深色外观独立可见度与模糊" else "浅色外观独立可见度与模糊",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isCustomized) {
                    TextButton(
                        onClick = onReset,
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("重置", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            CompactWallpaperSlider(
                label = "壁纸模糊度",
                icon = Icons.Outlined.BlurOn,
                value = selected.blurRadius.toFloat(),
                enabled = !busy,
                change = { onPreviewBlur(it.roundToInt()) },
                save = onSavePreview,
            )

            CompactWallpaperSlider(
                label = if (dark) "深色背景可见度" else "浅色背景可见度",
                icon = Icons.Outlined.Opacity,
                value = visibility * 100f,
                enabled = !busy,
                change = { onPreviewTransparency(it / 100f) },
                save = onSavePreview,
            )
        }
    }
}

@Composable
private fun CompactWallpaperSlider(
    label: String,
    icon: ImageVector,
    value: Float,
    enabled: Boolean,
    change: (Float) -> Unit,
    save: () -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            ) {
                Text(
                    text = "${value.roundToInt()}%",
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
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
            modifier = Modifier
                .height(34.dp)
                .semantics { contentDescription = label },
        )
    }
}

private enum class GlassMaterialOption(
    val material: GlassMaterial,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    NONE(GlassMaterial.NONE, "关闭", "经典纯色界面，零额外图层", Icons.Outlined.BlurOff),
    FROSTED(GlassMaterial.FROSTED, "毛玻璃", "丝滑柔焦通透，深色自动烟熏提亮", Icons.Outlined.BlurOn),
    MATTE(GlassMaterial.MATTE, "磨砂玻璃", "细腻微粒哑光，温和护眼不发黑", Icons.Outlined.Grain),
    LIQUID(GlassMaterial.LIQUID, "液态玻璃", "光学折射与镜面高光，全组件真玻璃", Icons.Outlined.WaterDrop),
}

@Composable
private fun GlassMaterialControlsCard(
    glassPrefs: GlassPreferences,
    enabled: Boolean,
    onSelectMaterial: (GlassMaterial) -> Unit,
    onPreviewIntensity: (Float) -> Unit,
    onCommitPreview: () -> Unit,
    onApplyToCourseCardsChange: (Boolean) -> Unit,
    onApplyToDialogsChange: (Boolean) -> Unit,
    onReduceOnLowPowerChange: (Boolean) -> Unit,
    onReset: () -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    val capability = rememberGlassCapability(glassPrefs.reduceEffectsOnLowPower)
    val currentOption = GlassMaterialOption.entries.first { it.material == glassPrefs.material }

    val isCustomized = glassPrefs.material != GlassMaterial.NONE ||
        abs(glassPrefs.intensity - GlassPreferences.DEFAULT_INTENSITY) > 0.005f ||
        !glassPrefs.applyToCourseCards ||
        !glassPrefs.applyToDialogs ||
        !glassPrefs.reduceEffectsOnLowPower

    val capabilityHint = when {
        capability == GlassCapabilityLevel.SCRIM_FALLBACK ->
            "当前设备不支持硬件背景模糊，已自动切换为高对比半透明质感模式。"
        glassPrefs.material == GlassMaterial.LIQUID && capability == GlassCapabilityLevel.HARDWARE_BLUR ->
            "当前系统低于 Android 13 或已启用省电降级，液态玻璃将以柔和模糊与镜面高光呈现。"
        else -> null
    }

    GlassPanelSurface(
        shape = RoundedCornerShape(20.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        borderWhenFlat = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "界面材质",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = currentOption.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isCustomized) {
                    TextButton(
                        onClick = {
                            haptic.confirm()
                            onReset()
                        },
                        enabled = enabled,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("glass-reset-button"),
                    ) {
                        Text("重置", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // 紧凑单行 4 档玻璃材质选择器（省去 ~74dp 纵深，保留所有 testTag 与选中语义）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlassMaterialOption.entries.forEach { option ->
                    val selected = glassPrefs.material == option.material
                    CompactGlassMaterialChip(
                        option = option,
                        selected = selected,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (!selected) {
                                haptic.tick()
                                onSelectMaterial(option.material)
                            }
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = glassPrefs.material != GlassMaterial.NONE,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompactGlassIntensitySlider(
                        intensity = glassPrefs.intensity,
                        enabled = enabled,
                        onPreviewIntensity = onPreviewIntensity,
                        onCommitPreview = onCommitPreview,
                    )

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        GlassToggleRow(
                            title = "应用于课表卡片",
                            description = "课程卡片叠加轻量高光与通透质感",
                            checked = glassPrefs.applyToCourseCards,
                            enabled = enabled,
                            testTag = "glass-switch-course-cards",
                            onCheckedChange = onApplyToCourseCardsChange,
                        )
                        GlassToggleRow(
                            title = "应用于弹窗与面板",
                            description = "全应用弹窗、底部抽屉与菜单启用真玻璃背景",
                            checked = glassPrefs.applyToDialogs,
                            enabled = enabled,
                            testTag = "glass-switch-dialogs",
                            onCheckedChange = onApplyToDialogsChange,
                        )
                        GlassToggleRow(
                            title = "低性能/省电自动降级",
                            description = "低内存或关闭动画时切换为高对比轻量衬底",
                            checked = glassPrefs.reduceEffectsOnLowPower,
                            enabled = enabled,
                            testTag = "glass-switch-low-power",
                            onCheckedChange = onReduceOnLowPowerChange,
                        )
                    }

                    if (capabilityHint != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f),
                            border = BorderStroke(
                                0.5.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("glass-capability-hint"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(15.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = capabilityHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactGlassMaterialChip(
    option: GlassMaterialOption,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.38f)
        },
        label = "glassChipContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        },
        label = "glassChipBorder",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "glassChipContent",
    )

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .testTag("glass-material-${option.material.name.lowercase()}")
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = option.icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = option.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactGlassIntensitySlider(
    intensity: Float,
    enabled: Boolean,
    onPreviewIntensity: (Float) -> Unit,
    onCommitPreview: () -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    val percent = (intensity * 100f).coerceIn(20f, 100f)

    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Opacity,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "玻璃强度",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            ) {
                Text(
                    text = "${percent.roundToInt()}%",
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Slider(
            value = percent,
            valueRange = 20f..100f,
            onValueChange = { raw ->
                val quantizedPercent = ((raw / 2f).roundToInt() * 2).coerceIn(20, 100)
                onPreviewIntensity(quantizedPercent / 100f)
            },
            onValueChangeFinished = {
                haptic.tick()
                onCommitPreview()
            },
            enabled = enabled,
            modifier = Modifier
                .height(34.dp)
                .testTag("glass-intensity-slider")
                .semantics { contentDescription = "玻璃强度" },
        )
    }
}

@Composable
private fun GlassToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .testTag(testTag)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { next ->
                    haptic.tick()
                    onCheckedChange(next)
                },
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}
