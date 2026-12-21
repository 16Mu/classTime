package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar

/** 通用导入入口只负责选择方式，具体导入流程由各自路由承载。 */
@Composable
internal fun ScheduleImportScreen(nav: NavController) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("导入课表") },
                navigationIcon = { TransferBack(nav::navigateUp) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding(),
        ) {
            GlassPanelSurface(
                modifier = Modifier.fillMaxWidth(),
                tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    TransferAction("教务导入", Icons.Outlined.School) { nav.navigate(Screen.SchoolSelection.route) }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    TransferAction("JSON / AI 导入", Icons.Outlined.FolderOpen) { nav.navigate(Screen.JsonImport.route) }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    TransferAction("批量添加课程", Icons.Outlined.PlaylistAdd) { nav.navigate(Screen.BatchCourseCreate.route) }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    TransferAction("面对面扫一扫", Icons.Outlined.QrCodeScanner) { nav.navigate(Screen.ScheduleQrScan.route) }
                }
            }
        }
    }
}
