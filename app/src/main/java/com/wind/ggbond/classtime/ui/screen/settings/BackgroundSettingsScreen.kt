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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.kyant.shapes.Capsule
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.BackgroundScheme
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperLayer
import com.wind.ggbond.classtime.ui.theme.glass.GlassCapabilityLevel
import com.wind.ggbond.classtime.ui.theme.glass.GlassCardSpec
import com.wind.ggbond.classtime.ui.theme.glass.GlassLiveParamsState
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassBackdropHost
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassChromeSurface
import com.wind.ggbond.classtime.ui.theme.glass.glassStaticBackgroundSource
import com.wind.ggbond.classtime.ui.theme.glass.lightweightGlassCard
import com.wind.ggbond.classtime.ui.theme.glass.rememberGlassBackdropHost
import com.wind.ggbond.classtime.ui.theme.glass.rememberGlassCapability
import com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_WALLPAPERS = 10
private val PreviewPillCapsuleShape = Capsule()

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
    val currentGlassMaterial = LocalGlassMaterial.current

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

    val topBarColors = if (currentGlassMaterial != GlassMaterial.NONE) {
        val colors = MaterialTheme.colorScheme
        TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            navigationIconContentColor = colors.onSurface,
            titleContentColor = colors.onSurface,
            actionIconContentColor = colors.onSurface,
        )
    } else {
        wallpaperTopAppBarColors()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("背景与主题", style = MaterialTheme.typography.titleLarge) },
                modifier = Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.TOP_APP_BAR,
                    shape = RectangleShape,
                    useDynamicContent = false,
                    symmetricLens = false,
                ),
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = topBarColors,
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

            item(key = "glass-material-card") {
                GlassMaterialSettingsCard(
                    glassPrefs = glassPrefs,
                    activeWallpaper = library.active,
                    wallpaperEnabled = library.enabled,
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

private enum class GlassMaterialOption(
    val material: GlassMaterial,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    NONE(GlassMaterial.NONE, "关闭", "经典纯色界面", Icons.Outlined.BlurOff),
    FROSTED(GlassMaterial.FROSTED, "毛玻璃", "丝滑柔焦通透", Icons.Outlined.BlurOn),
    MATTE(GlassMaterial.MATTE, "磨砂玻璃", "细腻微粒哑光", Icons.Outlined.Grain),
    LIQUID(GlassMaterial.LIQUID, "液态玻璃", "光学折射高光", Icons.Outlined.WaterDrop),
}

@Composable
private fun GlassMaterialSettingsCard(
    glassPrefs: GlassPreferences,
    activeWallpaper: BackgroundScheme?,
    wallpaperEnabled: Boolean,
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
    var lastActiveMaterial by remember {
        mutableStateOf(
            if (glassPrefs.material != GlassMaterial.NONE) glassPrefs.material else GlassMaterial.FROSTED,
        )
    }
    if (glassPrefs.material != GlassMaterial.NONE && lastActiveMaterial != glassPrefs.material) {
        lastActiveMaterial = glassPrefs.material
    }
    val displayMaterial = if (glassPrefs.material != GlassMaterial.NONE) {
        glassPrefs.material
    } else {
        lastActiveMaterial
    }

    val isCustomized = glassPrefs.material != GlassMaterial.NONE ||
        abs(glassPrefs.intensity - GlassPreferences.DEFAULT_INTENSITY) > 0.005f ||
        !glassPrefs.applyToCourseCards ||
        !glassPrefs.applyToDialogs ||
        !glassPrefs.reduceEffectsOnLowPower

    val headerSubtitle = when (glassPrefs.material) {
        GlassMaterial.NONE -> "为导航栏、顶栏、卡片与弹窗赋予通透层次"
        GlassMaterial.FROSTED -> "已启用柔焦通透质感，实时响应界面背景"
        GlassMaterial.MATTE -> "已启用细腻微粒哑光，高对比温和护眼"
        GlassMaterial.LIQUID -> "已启用光学折射质感，呈现灵动高光层次"
    }

    val capabilityHint = when {
        capability == GlassCapabilityLevel.SCRIM_FALLBACK ->
            "当前设备不支持硬件背景模糊，已自动切换为高对比半透明质感模式。"
        displayMaterial == GlassMaterial.LIQUID && capability == GlassCapabilityLevel.HARDWARE_BLUR ->
            "当前系统低于 Android 13 或已启用省电降级，液态玻璃将以柔和模糊与镜面高光呈现。"
        else -> null
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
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
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "玻璃材质",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = headerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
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
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("glass-reset-button"),
                    ) {
                        Text("重置", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassMaterialOption.entries.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { option ->
                            val selected = glassPrefs.material == option.material
                            GlassMaterialOptionTile(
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
                }
            }

            AnimatedVisibility(
                visible = glassPrefs.material != GlassMaterial.NONE,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlassLivePreviewCanvas(
                        glassPrefs = glassPrefs,
                        displayMaterial = displayMaterial,
                        activeWallpaper = activeWallpaper,
                        wallpaperEnabled = wallpaperEnabled,
                    )

                    GlassIntensitySlider(
                        intensity = glassPrefs.intensity,
                        enabled = enabled,
                        onPreviewIntensity = onPreviewIntensity,
                        onCommitPreview = onCommitPreview,
                    )

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassToggleRow(
                            title = "应用于课表卡片",
                            description = "为课程卡片叠加轻量高光与通透质感",
                            checked = glassPrefs.applyToCourseCards,
                            enabled = enabled,
                            testTag = "glass-switch-course-cards",
                            onCheckedChange = onApplyToCourseCardsChange,
                        )
                        GlassToggleRow(
                            title = "应用于弹窗与面板",
                            description = "周次选择、课程详情与对话框启用玻璃背景",
                            checked = glassPrefs.applyToDialogs,
                            enabled = enabled,
                            testTag = "glass-switch-dialogs",
                            onCheckedChange = onApplyToDialogsChange,
                        )
                        GlassToggleRow(
                            title = "低性能/省电自动降级",
                            description = "低内存或关闭系统动画时自动切换为轻量效果",
                            checked = glassPrefs.reduceEffectsOnLowPower,
                            enabled = enabled,
                            testTag = "glass-switch-low-power",
                            onCheckedChange = onReduceOnLowPowerChange,
                        )
                    }

                    if (capabilityHint != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(
                                0.5.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("glass-capability-hint"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = capabilityHint,
                                    style = MaterialTheme.typography.bodySmall,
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
private fun GlassMaterialOptionTile(
    option: GlassMaterialOption,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f)
        },
        label = "glassTileContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        },
        label = "glassTileBorder",
    )
    val iconBg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
        },
        label = "glassTileIconBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "glassTileIconTint",
    )

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .testTag("glass-material-${option.material.name.lowercase()}")
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconTint,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = option.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun GlassLivePreviewCanvas(
    glassPrefs: GlassPreferences,
    displayMaterial: GlassMaterial,
    activeWallpaper: BackgroundScheme?,
    wallpaperEnabled: Boolean,
) {
    val isDark = LocalAppDarkTheme.current
    val density = LocalDensity.current
    val haptic = rememberAppHapticFeedback()

    val displayPrefs = remember(glassPrefs, displayMaterial) {
        if (glassPrefs.material == displayMaterial) {
            glassPrefs
        } else {
            glassPrefs.copy(material = displayMaterial)
        }
    }

    // 自包含预览宿主：与全局壳层完全隔离，拖动浮层或强度滑块绝不污染全局背景采集宿主
    val previewHost = rememberGlassBackdropHost()
    val previewLiveParams = remember { GlassLiveParamsState(displayPrefs) }
    SideEffect {
        if (previewLiveParams.value != displayPrefs) {
            previewLiveParams.value = displayPrefs
        }
    }

    val initialOffsetYPx = remember(density) { with(density) { (-20).dp.toPx() } }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(initialOffsetYPx) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var pillSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(previewSize, pillSize, density) {
        if (previewSize.width > 0 && previewSize.height > 0 && pillSize.width > 0 && pillSize.height > 0) {
            val edgePaddingPx = with(density) { 10.dp.toPx() }
            val maxAbsX = ((previewSize.width - pillSize.width) * 0.5f - edgePaddingPx).coerceAtLeast(0f)
            val maxAbsY = ((previewSize.height - pillSize.height) * 0.5f - edgePaddingPx).coerceAtLeast(0f)
            dragOffsetX = dragOffsetX.coerceIn(-maxAbsX, maxAbsX)
            dragOffsetY = dragOffsetY.coerceIn(-maxAbsY, maxAbsY)
        }
    }

    val pillHeadline = when (displayMaterial) {
        GlassMaterial.FROSTED -> "柔焦玻璃浮层"
        GlassMaterial.MATTE -> "磨砂玻璃浮层"
        GlassMaterial.LIQUID -> "液态折射透镜"
        GlassMaterial.NONE -> "实时预览"
    }
    val sampleCardColor = MaterialTheme.colorScheme.primary
    val sampleCardTextColor = MaterialTheme.colorScheme.onPrimary

    CompositionLocalProvider(
        LocalGlassMaterial provides displayMaterial,
        LocalGlassLiveParams provides previewLiveParams,
        LocalGlassBackdropHost provides previewHost,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(
                    0.5.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    RoundedCornerShape(16.dp),
                )
                .onSizeChanged { previewSize = it }
                .testTag("glass-live-preview"),
        ) {
            // [Z=0] 局部静态采集源（壁纸或主题协调渐变 + 微缩彩色课表色块）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics {}
                    .glassStaticBackgroundSource(previewHost, displayMaterial),
            ) {
                GlassPreviewBackdropContent(
                    activeWallpaper = activeWallpaper,
                    wallpaperEnabled = wallpaperEnabled,
                    isDark = isDark,
                )
            }

            // [Z=1] 可交互前景：可拖动胶囊玻璃浮层 + 角落轻量玻璃课程卡片样本
            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = displayPrefs.applyToCourseCards,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 86.dp, max = 112.dp)
                            .lightweightGlassCard(
                                GlassCardSpec(
                                    material = displayMaterial,
                                    intensity = displayPrefs.intensity,
                                    baseColor = sampleCardColor,
                                    cornerRadius = 10.dp,
                                    isDark = isDark,
                                    isWallpaperEnabled = true,
                                ),
                            )
                            .testTag("glass-preview-course-card")
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "卡片质感",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = sampleCardTextColor,
                                maxLines = 1,
                            )
                            Text(
                                text = "A203 · 1–2节",
                                style = MaterialTheme.typography.labelSmall,
                                color = sampleCardTextColor.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                        .onSizeChanged { pillSize = it }
                        .pointerInput(Unit) {
                            val edgePaddingPx = 10.dp.toPx()
                            detectDragGestures(
                                onDragStart = { haptic.tick() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val maxAbsX = ((previewSize.width - pillSize.width) * 0.5f - edgePaddingPx)
                                        .coerceAtLeast(0f)
                                    val maxAbsY = ((previewSize.height - pillSize.height) * 0.5f - edgePaddingPx)
                                        .coerceAtLeast(0f)
                                    dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-maxAbsX, maxAbsX)
                                    dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-maxAbsY, maxAbsY)
                                },
                            )
                        }
                        .glassChromeSurface(
                            role = GlassSurfaceRole.FLOATING_PILL,
                            shape = PreviewPillCapsuleShape,
                            host = previewHost,
                            isDark = isDark,
                            isWallpaperEnabled = true,
                            useDynamicContent = false,
                            symmetricLens = true,
                        )
                        .testTag("glass-preview-pill")
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenWith,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = pillHeadline,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = "拖动体验折射与模糊",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassPreviewBackdropContent(
    activeWallpaper: BackgroundScheme?,
    wallpaperEnabled: Boolean,
    isDark: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val visibleWallpaper = activeWallpaper?.takeIf { wallpaperEnabled }
    if (visibleWallpaper != null) {
        WallpaperLayer(visibleWallpaper, livePreview = false)
    } else {
        val gradientColors = remember(colors, isDark) {
            if (isDark) {
                listOf(
                    colors.primaryContainer.copy(alpha = 0.92f),
                    colors.surfaceContainerHigh,
                    colors.tertiaryContainer.copy(alpha = 0.88f),
                    colors.secondaryContainer.copy(alpha = 0.90f),
                )
            } else {
                listOf(
                    colors.primaryContainer.copy(alpha = 0.92f),
                    colors.tertiaryContainer.copy(alpha = 0.86f),
                    colors.secondaryContainer.copy(alpha = 0.90f),
                    colors.primary.copy(alpha = 0.34f),
                )
            }
        }
        val orbPrimary = colors.primary.copy(alpha = if (isDark) 0.42f else 0.36f)
        val orbTertiary = colors.tertiary.copy(alpha = if (isDark) 0.38f else 0.34f)
        val orbSecondary = colors.secondary.copy(alpha = if (isDark) 0.32f else 0.28f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = gradientColors,
                    ),
                )
                .drawBehind {
                    val maxDim = size.maxDimension
                    if (maxDim <= 0f) return@drawBehind
                    val primaryRadius = (maxDim * 0.48f).coerceAtLeast(1f)
                    val tertiaryRadius = (maxDim * 0.44f).coerceAtLeast(1f)
                    val secondaryRadius = (maxDim * 0.42f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(orbPrimary, Color.Transparent),
                            center = Offset(size.width * 0.18f, size.height * 0.22f),
                            radius = primaryRadius,
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.22f),
                        radius = primaryRadius,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(orbTertiary, Color.Transparent),
                            center = Offset(size.width * 0.84f, size.height * 0.26f),
                            radius = tertiaryRadius,
                        ),
                        center = Offset(size.width * 0.84f, size.height * 0.26f),
                        radius = tertiaryRadius,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(orbSecondary, Color.Transparent),
                            center = Offset(size.width * 0.52f, size.height * 0.88f),
                            radius = secondaryRadius,
                        ),
                        center = Offset(size.width * 0.52f, size.height * 0.88f),
                        radius = secondaryRadius,
                    )
                },
        )
    }

    // 彩色微缩课表色块：无论有无壁纸都提供清晰边界与色块，便于直观对比模糊、磨砂与液态折射
    val blockAlpha = if (visibleWallpaper != null) 0.82f else 0.92f
    val mathColor = (if (isDark) Color(0xFFD96B52) else Color(0xFFE87354)).copy(alpha = blockAlpha)
    val physicsColor = (if (isDark) Color(0xFF2D8CA8) else Color(0xFF2E9BBA)).copy(alpha = blockAlpha)
    val codingColor = (if (isDark) Color(0xFF6B63C9) else Color(0xFF6C63D6)).copy(alpha = blockAlpha)
    val englishColor = (if (isDark) Color(0xFF3E9A72) else Color(0xFF3FA87B)).copy(alpha = blockAlpha)
    val gridLineColor = (if (isDark) Color.White else Color.Black).copy(alpha = 0.08f)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val rows = 3
                for (i in 1 until rows) {
                    val y = size.height * i / rows
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassPreviewMockCourseBlock(
                name = "高等数学",
                room = "教A-203",
                color = mathColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.25f),
            )
            GlassPreviewMockCourseBlock(
                name = "大学英语",
                room = "语音室",
                color = englishColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.85f),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(modifier = Modifier.height(14.dp))
            GlassPreviewMockCourseBlock(
                name = "大学物理",
                room = "理B-406",
                color = physicsColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassPreviewMockCourseBlock(
                name = "程序设计",
                room = "机房C305",
                color = codingColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.1f),
            )
            Spacer(modifier = Modifier.weight(0.9f))
        }
    }
}

@Composable
private fun GlassPreviewMockCourseBlock(
    name: String,
    room: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = room,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.86f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GlassIntensitySlider(
    intensity: Float,
    enabled: Boolean,
    onPreviewIntensity: (Float) -> Unit,
    onCommitPreview: () -> Unit,
) {
    val haptic = rememberAppHapticFeedback()
    val percent = (intensity * 100f).coerceIn(20f, 100f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Opacity,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "玻璃强度",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
                Text(
                    text = "${percent.roundToInt()}%",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium,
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
                .testTag("glass-intensity-slider")
                .semantics { contentDescription = "玻璃强度" },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "轻透",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "浓郁",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}
