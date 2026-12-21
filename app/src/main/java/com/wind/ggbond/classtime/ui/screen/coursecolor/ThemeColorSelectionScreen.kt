package com.wind.ggbond.classtime.ui.screen.coursecolor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import kotlin.math.roundToInt
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassCardSpec
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import com.wind.ggbond.classtime.ui.theme.glass.lightweightGlassCard
import com.wind.ggbond.classtime.util.AppLogger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeColorSelectionScreen(
    navController: NavController,
    viewModel: ThemeColorSelectionViewModel = hiltViewModel()
) {
    val selectedThemeColor by viewModel.selectedThemeColor.collectAsState()
    val previewColors by viewModel.previewColors.collectAsState()
    val previewCourses = previewColors.toList()
    val isApplying by viewModel.isApplying.collectAsState()
    var showCustomPicker by remember { mutableStateOf(false) }
    val applyResult by viewModel.applyResult.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val haptic = rememberAppHapticFeedback()
    LaunchedEffect(applyResult) {
        applyResult?.let {
            haptic.confirm()
            snackbar.showSnackbar(it)
            viewModel.clearApplyResult()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            GlassTopAppBar(
                title = { Text("课程主题配色") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        },
        bottomBar = {
            GlassPanelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RectangleShape,
                tier = GlassPanelTier.REAL_GLASS,
                role = GlassSurfaceRole.BOTTOM_NAV_BAR,
                symmetricLens = false,
                tonalFallbackColor = MaterialTheme.colorScheme.surface
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = { haptic.click(); viewModel.applyThemeColors() },
                        enabled = !isApplying && previewCourses.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        if (isApplying) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Text("应用课程配色")
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)) {
            PresetThemeSection(selectedThemeColor, { haptic.tick(); viewModel.selectThemeColor(it) }, { haptic.click(); showCustomPicker = true })
            CoursePalettePreview(previewCourses)
        }
    }
    if (showCustomPicker) {
        CustomColorPickerDialog(
            selectedColor = selectedThemeColor,
            previewCourses = previewCourses,
            onSelect = viewModel::selectThemeColor,
            onDismiss = { showCustomPicker = false },
            onApply = { viewModel.applyThemeColors(); showCustomPicker = false },
            isApplying = isApplying,
        )
    }
}

private val presetThemes = listOf(
    "经典蓝" to 0xFF0058BC.toInt(),
    "翡翠绿" to 0xFF10B981.toInt(),
    "极光紫" to 0xFF8B5CF6.toInt(),
    "琥珀金" to 0xFFF59E0B.toInt()
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetThemeSection(
    selectedColor: Int,
    onSelect: (Int) -> Unit,
    onCustomClick: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "预设色系",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

        }
        Spacer(modifier = Modifier.height(12.dp))
        GlassPanelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                presetThemes.forEach { (name, color) ->
                    PresetColorItem(
                        name = name,
                        color = color,
                        isSelected = selectedColor == color,
                        onClick = { onSelect(color) }
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.widthIn(min = 48.dp).clickable { onCustomClick() }
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.sweepGradient(
                                    colors = listOf(
                                        Color.Red, Color.Yellow, Color.Green,
                                        Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                                    )
                                )
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "自定义",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "自定义",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetColorItem(
    name: String,
    color: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 48.dp).clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(color))
                .then(
                    if (isSelected) {
                        Modifier.border(
                            3.dp,
                            MaterialTheme.colorScheme.primaryContainer,
                            CircleShape
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = com.wind.ggbond.classtime.ui.theme.contentColorForBackground(Color(color)),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}

@Composable
internal fun CoursePalettePreview(courses: List<Pair<String, String>>) {
    val glassMaterial = LocalGlassMaterial.current
    val liveParams = LocalGlassLiveParams.current
    val isDark = LocalAppDarkTheme.current
    val isWallpaperEnabled = LocalWallpaperEnabled.current
    val applyToCards by remember(liveParams) {
        derivedStateOf { liveParams.value.applyToCourseCards }
    }
    val glassIntensity by remember(liveParams) {
        derivedStateOf { liveParams.value.intensity }
    }
    val effectiveMaterial = if (applyToCards) glassMaterial else GlassMaterial.NONE

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("课程预览", style = MaterialTheme.typography.titleMedium)
        if (courses.isEmpty()) Text("当前课表没有课程", style = MaterialTheme.typography.bodyMedium)
        courses.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (name, hex) ->
                    val color = Color(android.graphics.Color.parseColor(hex))
                    val contentColor = com.wind.ggbond.classtime.ui.theme.contentColorForBackground(color)
                    val spec = GlassCardSpec(
                        material = effectiveMaterial,
                        intensity = glassIntensity,
                        baseColor = color,
                        cornerRadius = 10.dp,
                        isDark = isDark,
                        isWallpaperEnabled = isWallpaperEnabled,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .lightweightGlassCard(spec)
                    ) {
                        Text(
                            text = name,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CustomColorPickerDialog(
    selectedColor: Int,
    previewCourses: List<Pair<String, String>>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    isApplying: Boolean
) {
    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义颜色") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HsvColorPickerContent(selectedColor, onSelect)
                CoursePalettePreview(previewCourses.take(4))
            }
        },
        confirmButton = { Button(onClick = onApply, enabled = !isApplying && previewCourses.isNotEmpty()) { Text("应用课程配色") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun HsvColorPickerContent(
    selectedColor: Int,
    onSelect: (Int) -> Unit,
    onValidityChange: (Boolean) -> Unit = {},
    showHexPreview: Boolean = true
) {
    var hue by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var value by remember { mutableFloatStateOf(1f) }
    var isUserInteracting by remember { mutableStateOf(false) }

    LaunchedEffect(selectedColor) {
        if (!isUserInteracting) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(selectedColor, hsv)
            if (hsv[1] > 0.01f) {
                hue = hsv[0]
            }
            saturation = hsv[1]
            value = hsv[2]
        }
    }

    SaturationValuePanel(
        hue = hue,
        saturation = saturation,
        value = value,
        onSVChange = { s, v ->
            saturation = s
            value = v
            val color = android.graphics.Color.HSVToColor(floatArrayOf(hue, s, v))
            onSelect(color)
        },
        onInteractionStart = { isUserInteracting = true },
        onInteractionEnd = { isUserInteracting = false }
    )

    HueSlider(
        hue = hue,
        onHueChange = { newHue ->
            hue = newHue
            val color = android.graphics.Color.HSVToColor(floatArrayOf(newHue, saturation, value))
            onSelect(color)
        },
        onInteractionStart = { isUserInteracting = true },
        onInteractionEnd = { isUserInteracting = false }
    )

    HexInputWithPreview(
        selectedColor = selectedColor,
        onValidityChange = onValidityChange,
        showPreview = showHexPreview,
        onColorChange = { color ->
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(color, hsv)
            hue = hsv[0]
            saturation = hsv[1]
            value = hsv[2]
            onSelect(color)
        }
    )
}

@Composable
private fun SaturationValuePanel(
    hue: Float,
    saturation: Float,
    value: Float,
    onSVChange: (Float, Float) -> Unit,
    onInteractionStart: () -> Unit = {},
    onInteractionEnd: () -> Unit = {}
) {
    val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    val currentOnSVChange by rememberUpdatedState(onSVChange)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp)
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = "饱和度与明度" }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val s = (offset.x / size.width).coerceIn(0f, 1f)
                        val v = (1f - offset.y / size.height).coerceIn(0f, 1f)
                        onInteractionStart()
                        currentOnSVChange(s, v)
                        onInteractionEnd()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { onInteractionStart() },
                        onDragEnd = { onInteractionEnd() },
                        onDragCancel = { onInteractionEnd() }
                    ) { change, _ ->
                        change.consume()
                        val s = (change.position.x / size.width).coerceIn(0f, 1f)
                        val v = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                        currentOnSVChange(s, v)
                    }
                }
        ) {
            drawRect(color = hueColor)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, Color.Transparent)
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black)
                )
            )

            val indicatorRadius = 10.dp.toPx()
            val inset = indicatorRadius + 2.dp.toPx()
            val indicatorX = (saturation * size.width).coerceIn(inset, size.width - inset)
            val indicatorY = ((1f - value) * size.height).coerceIn(inset, size.height - inset)
            drawCircle(Color.Black.copy(alpha = .65f), indicatorRadius, Offset(indicatorX, indicatorY), style = Stroke(4.dp.toPx()))
            drawCircle(
                color = Color.White,
                radius = indicatorRadius,
                center = Offset(indicatorX, indicatorY),
                style = Stroke(width = 3.dp.toPx())
            )
        }
    }
}

@Composable
private fun HueSlider(
    hue: Float,
    onHueChange: (Float) -> Unit,
    onInteractionStart: () -> Unit = {},
    onInteractionEnd: () -> Unit = {}
) {
    val currentOnHueChange by rememberUpdatedState(onHueChange)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "色相",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.5.sp,
                fontSize = 12.sp
            )
            Text(
                text = "${hue.roundToInt()}°",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .semantics {
                        contentDescription = "选择色相"
                        progressBarRangeInfo = ProgressBarRangeInfo(hue, 0f..360f)
                        setProgress { currentOnHueChange(it.coerceIn(0f, 360f)); true }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val h = (offset.x / size.width * 360f).coerceIn(0f, 360f)
                            onInteractionStart()
                            currentOnHueChange(h)
                            onInteractionEnd()
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { onInteractionStart() },
                            onDragEnd = { onInteractionEnd() },
                            onDragCancel = { onInteractionEnd() }
                        ) { change, _ ->
                            change.consume()
                            val h = (change.position.x / size.width * 360f).coerceIn(0f, 360f)
                            currentOnHueChange(h)
                        }
                    }
            ) {
                val hueColors = listOf(
                    Color.Red, Color.Yellow, Color.Green,
                    Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(colors = hueColors),
                    topLeft = Offset(0f, 12.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width, 24.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())
                )

                val thumbX = ((hue / 360f) * size.width).coerceIn(10.dp.toPx(), size.width - 10.dp.toPx())
                drawCircle(
                    color = Color.White,
                    radius = 10.dp.toPx(),
                    center = Offset(thumbX, size.height / 2)
                )
                drawCircle(
                    color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))),
                    radius = 7.dp.toPx(),
                    center = Offset(thumbX, size.height / 2)
                )
            }
        }
    }
}

@Composable
private fun HexInputWithPreview(
    selectedColor: Int,
    onColorChange: (Int) -> Unit,
    onValidityChange: (Boolean) -> Unit = {},
    showPreview: Boolean = true
) {
    var hexText by remember(selectedColor) {
        mutableStateOf(
            Integer.toHexString(selectedColor).uppercase().padStart(6, '0').takeLast(6)
        )
    }

    LaunchedEffect(hexText) { onValidityChange(hexText.length == 6) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = hexText,
            onValueChange = { input ->
                val filtered = input.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }.take(6)
                hexText = filtered.uppercase()
                if (filtered.length == 6) {
                    try {
                        val color = android.graphics.Color.parseColor("#$filtered")
                        onColorChange(color)
                    } catch (e: Exception) { AppLogger.e("Safety", "操作异常", e) }
                }
            },
            modifier = Modifier.weight(1f),
            label = { Text("颜色代码") },
            isError = hexText.length != 6,
            prefix = {
                Text(
                    text = "#",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium
            ),
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            colors = glassOutlinedTextFieldColors()
        )
        if (showPreview) Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(selectedColor))
                .border(2.dp, Color.White, CircleShape)
        )
    }
}
