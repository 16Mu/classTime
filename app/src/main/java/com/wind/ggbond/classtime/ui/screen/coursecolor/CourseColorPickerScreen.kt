package com.wind.ggbond.classtime.ui.screen.coursecolor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseColorPickerScreen(
    navController: NavController,
    courseName: String,
    viewModel: CourseColorPickerViewModel = hiltViewModel()
) {
    val selectedColor by viewModel.selectedColor.collectAsState()
    val originalColor by viewModel.originalColor.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val saveResult by viewModel.saveResult.collectAsState()
    var valid by remember { mutableStateOf(true) }
    val messages = remember { SnackbarHostState() }
    val haptic = rememberAppHapticFeedback()
    LaunchedEffect(courseName) { viewModel.initForCourse(courseName) }
    LaunchedEffect(saveResult) {
        saveResult?.let {
            haptic.confirm()
            messages.showSnackbar(it)
            viewModel.clearSaveResult()
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("课程颜色", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { haptic.click(); navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { haptic.click(); viewModel.saveColor() },
                        enabled = valid && !isSaving && selectedColor.isNotBlank()
                    ) {
                        if (isSaving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("保存")
                    }
                }
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = messages,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { padding ->
        if (selectedColor.isNotBlank()) CourseColorEditor(
            courseName, selectedColor, originalColor,
            viewModel::selectColor, Modifier.padding(padding), onValidityChange = { valid = it }
        )
    }
}

@Composable
internal fun CourseColorEditor(
    courseName: String,
    selectedColor: String,
    originalColor: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onValidityChange: (Boolean) -> Unit = {}
) {
    val color = remember(selectedColor) { android.graphics.Color.parseColor(selectedColor) }
    val haptic = rememberAppHapticFeedback()
    Column(
        modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GlassPanelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            tier = GlassPanelTier.LIGHTWEIGHT_GLASS
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(color))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    )
                    Text(
                        courseName,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
                CourseColorPresets(selectedColor) { haptic.tick(); onSelect(it) }
            }
        }
        GlassPanelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            tier = GlassPanelTier.LIGHTWEIGHT_GLASS
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                HsvColorPickerContent(
                    color,
                    { onSelect("#%06X".format(it and 0xFFFFFF)) },
                    onValidityChange,
                    showHexPreview = false
                )
                if (originalColor.isNotBlank()) {
                    TextButton(
                        onClick = { haptic.tick(); onSelect(originalColor) },
                        enabled = !selectedColor.equals(originalColor, true)
                    ) {
                        Text("恢复原色")
                    }
                }
            }
        }
    }
}
