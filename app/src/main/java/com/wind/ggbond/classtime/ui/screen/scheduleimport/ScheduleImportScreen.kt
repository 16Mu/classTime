package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.wallpaperTopAppBarColors

/** 通用导入入口只负责选择方式，具体导入流程由各自路由承载。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleImportScreen(nav: NavController) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = wallpaperTopAppBarColors(),
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("导入课表") },
                navigationIcon = { TransferBack(nav::navigateUp) },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            TransferAction("教务导入", Icons.Outlined.School) { nav.navigate(Screen.SchoolSelection.route) }
            TransferAction("JSON / AI 导入", Icons.Outlined.FolderOpen) { nav.navigate(Screen.JsonImport.route) }
            TransferAction("批量添加课程", Icons.Outlined.PlaylistAdd) { nav.navigate(Screen.BatchCourseCreate.route) }
            TransferAction("面对面扫一扫", Icons.Outlined.QrCodeScanner) { nav.navigate(Screen.ScheduleQrScan.route) }
        }
    }
}
