package com.wind.ggbond.classtime.ui.screen.coursecolor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualColorAdjustmentScreen(
    navController: NavController,
    viewModel: ManualColorAdjustmentViewModel = hiltViewModel()
) {
    val courseItems by viewModel.courseItems.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val saveResult by viewModel.saveResult.collectAsState()
    val pendingChanges by viewModel.pendingColorChanges.collectAsState()
    var showDiscardDialog by remember { mutableStateOf(false) }
    val haptic = rememberAppHapticFeedback()

    val requestBack: () -> Unit = {
        if (pendingChanges.isNotEmpty() && !isSaving) {
            haptic.tick()
            showDiscardDialog = true
        } else if (!isSaving) {
            haptic.click()
            navController.navigateUp()
        }
    }

    BackHandler(enabled = pendingChanges.isNotEmpty() || isSaving) {
        requestBack()
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(saveResult) {
        saveResult?.let {
            haptic.confirm()
            snackbarHostState.showSnackbar(it)
            viewModel.clearSaveResult()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("手动选色") },
                navigationIcon = {
                    IconButton(onClick = requestBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = if (pendingChanges.isEmpty()) Modifier.navigationBarsPadding() else Modifier
            )
        },
        bottomBar = {
            if (pendingChanges.isNotEmpty()) {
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
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = {
                                haptic.click()
                                viewModel.saveAllChanges()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            enabled = !isSaving
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("保存全部修改 (${pendingChanges.size})", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        val navBarBottom = if (pendingChanges.isEmpty()) {
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        } else {
            0.dp
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 12.dp,
                end = 16.dp,
                bottom = 12.dp + navBarBottom
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                items = courseItems,
                key = { it.courseName }
            ) { item ->
                CourseColorRow(
                    item = item,
                    onClick = {
                        haptic.click()
                        navController.navigate(Screen.CourseColorPicker.createRoute(item.courseName))
                    }
                )
            }

            if (courseItems.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Inbox,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "当前课表没有课程",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AppGlassAlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("放弃未保存的配色？") },
            text = { Text("还有 ${pendingChanges.size} 门课程的配色尚未保存，退出后修改将会丢失。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.reject()
                        showDiscardDialog = false
                        navController.navigateUp()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("放弃")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    haptic.click()
                    showDiscardDialog = false
                }) {
                    Text("继续编辑")
                }
            }
        )
    }
}

@Composable
private fun CourseColorRow(
    item: CourseColorItem,
    onClick: () -> Unit
) {
    val isDark = LocalAppDarkTheme.current
    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.courseName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = item.timeInfo,
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(
                        try { Color(android.graphics.Color.parseColor(item.color)) }
                        catch (_: Exception) { Color.Gray }
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.28f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        shape = CircleShape
                    )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}
