package com.wind.ggbond.classtime.ui.screen.coursecolor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.navigation.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseColorSettingsScreen(
    navController: NavController,
    viewModel: CourseColorSettingsViewModel = hiltViewModel()
) {
    val previewColors by viewModel.previewColors.collectAsState()
    val haptic = rememberAppHapticFeedback()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors(),
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("课程颜色") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {

            if (previewColors.isNotEmpty()) item { PreviewSection(previewColors) }

            item {
                ColorOptionCard(
                    icon = Icons.Default.ColorLens,
                    title = "主题色调",
                    onClick = { haptic.click(); navController.navigate(Screen.ThemeColorSelection.route) }
                )
            }

            item {
                ColorOptionCard(
                    icon = Icons.Default.Shuffle,
                    title = "随机生成",
                    onClick = { haptic.click(); navController.navigate(Screen.RandomColorScheme.route) }
                )
            }

            item {
                ColorOptionCard(
                    icon = Icons.Default.TouchApp,
                    title = "手动选色",
                    onClick = { haptic.click(); navController.navigate(Screen.ManualColorAdjustment.route) }
                )
            }


        }
    }
}

@Composable
private fun ColorOptionCard(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled.current) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        ListItem(
            headlineContent = { Text(title) },
            leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
            trailingContent = { Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            ) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
private fun PreviewSection(colors: List<String>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "当前配色",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            colors.take(8).forEach { colorHex ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            try { Color(android.graphics.Color.parseColor(colorHex)) }
                            catch (_: Exception) { Color.Gray }
                        )
                )
            }
        }
    }
}
