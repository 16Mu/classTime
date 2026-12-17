package com.wind.ggbond.classtime.ui.screen.coursecolor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RandomColorSchemeScreen(
    navController: NavController,
    viewModel: RandomColorSchemeViewModel = hiltViewModel()
) {
    val previewColors by viewModel.previewColors.collectAsState()
    val pendingColors by viewModel.pendingColorMap.collectAsState()
    val isApplying by viewModel.isApplying.collectAsState()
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
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = wallpaperTopAppBarColors(),
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("随机课程配色") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
            )
        },
        bottomBar = {
            Button(
                onClick = { haptic.click(); viewModel.applyRandomColors() },
                enabled = !isApplying && pendingColors.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 48.dp),
            ) {
                if (isApplying) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("应用课程配色")
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            OutlinedButton(
                onClick = { haptic.tick(); viewModel.generateRandomColors() },
                enabled = !isApplying && previewColors.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Default.Shuffle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("随机换色")
            }
            CoursePalettePreview(previewColors.toList())
        }
    }
}
