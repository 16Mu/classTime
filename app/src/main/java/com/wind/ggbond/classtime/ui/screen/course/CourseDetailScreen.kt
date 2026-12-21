package com.wind.ggbond.classtime.ui.screen.course

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.withResumed
import androidx.navigation.NavController
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.screen.course.components.AddExamDialog
import com.wind.ggbond.classtime.ui.navigation.Screen
import kotlinx.coroutines.launch
import com.wind.ggbond.classtime.util.DateUtils
import com.wind.ggbond.classtime.util.WeekParser
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground
import com.wind.ggbond.classtime.ui.theme.topGradientOverlayAlpha
import com.wind.ggbond.classtime.ui.theme.wallpaperAwareBackground
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.util.CourseColorProvider
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar

/**
 * 课程详情页面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailScreen(
    navController: NavController,
    courseId: Long,
    viewModel: CourseDetailViewModel = hiltViewModel()
) {
    LaunchedEffect(courseId, viewModel) {
        viewModel.loadCourse(courseId)
    }
    
    val course by viewModel.course.collectAsState()
    val showAdjustmentDialog by viewModel.showAdjustmentDialog.collectAsState()
    val currentSchedule by viewModel.currentSchedule.collectAsState()
    val currentWeekNumber by viewModel.currentWeekNumber.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val haptic = rememberAppHapticFeedback()
    
    val dynamicCourseColor = com.wind.ggbond.classtime.ui.theme.LocalCourseColors.current[course?.courseName]

    // 临时调课 ViewModel
    val adjustmentViewModel: CourseAdjustmentViewModel = hiltViewModel()
    val adjustmentSaveState by adjustmentViewModel.saveState.collectAsState()
    
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        },
        topBar = {
            GlassTopAppBar(
                title = { Text("课程详情") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    // Debug模式：测试通知按钮
                    if (BuildConfig.DEBUG) {
                        IconButton(
                            onClick = {
                                course?.let { c ->
                                    viewModel.sendTestNotification(c)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("已发送测试通知")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, "测试通知")
                        }
                        
                        if (BuildConfig.DEBUG) {
                            // 后台测试按钮（仅在 Debug 构建中可见）
                            IconButton(
                                onClick = {
                                    course?.let { c ->
                                        // 检查全屏通知权限（Android 14+）
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                            val notificationManager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                                            if (!notificationManager.canUseFullScreenIntent()) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("需要开启全屏通知权限才能在后台弹出，即将跳转到设置页面")
                                                }
                                                try {
                                                    val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                                        data = Uri.parse("package:${context.packageName}")
                                                    }
                                                    context.startActivity(intent)
                                                } catch (e: Exception) {
                                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.parse("package:${context.packageName}")
                                                    }
                                                    context.startActivity(intent)
                                                }
                                                return@IconButton
                                            }
                                        }
                                        
                                        viewModel.sendBackgroundTestNotification(c, 10)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("10秒后将发送通知，请切换到后台观察")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Schedule, "后台测试")
                            }
                        }
                        
                        // 通知设置按钮
                        IconButton(
                            onClick = {
                                // 跳转到应用通知设置
                                try {
                                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                    } else {
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    }
                                    context.startActivity(intent)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("请检查通知权限是否开启")
                                    }
                                } catch (e: Exception) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("无法打开设置页面")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Settings, "通知设置")
                        }
                    }
                    
                    IconButton(onClick = {
                        haptic.click()
                        navController.navigate(Screen.CourseEdit.createRoute(courseId))
                    }) {
                        Icon(Icons.Default.Edit, "编辑")
                    }
                    IconButton(onClick = {
                        haptic.reject()
                        viewModel.showDeleteDialog()
                    }, enabled = course?.id == courseId) {
                        Icon(Icons.Default.Delete, "删除")
                    }
                }
            )
        }
    ) { paddingValues ->
        course?.let { c ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                // 课程颜色卡片 - 现代化设计
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            try {
                                val colorStr = dynamicCourseColor ?: c.color
                                Color(android.graphics.Color.parseColor(colorStr))
                            } catch (e: Exception) {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        )
                ) {
                    val bg = try { 
                        val colorStr = dynamicCourseColor ?: c.color
                        Color(android.graphics.Color.parseColor(colorStr)) 
                    } catch (e: Exception) { MaterialTheme.colorScheme.primaryContainer }
                    val contentColor = contentColorForBackground(bg)
                    val overlayAlpha = topGradientOverlayAlpha(bg)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = overlayAlpha)
                                    )
                                )
                            )
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            // 课程图标
                            Surface(
                                modifier = Modifier.size(48.dp),
                                shape = CircleShape,
                                color = contentColor.copy(alpha = 0.15f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Book,
                                        contentDescription = "课程图标",
                                        tint = contentColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            // 课程名称（共享元素）
                            Text(
                                text = c.courseName,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = contentColor
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                // 基本信息
                InfoSection(title = "基本信息") {
                    InfoItem(label = "教师", value = c.teacher.ifEmpty { "未设置" })
                    InfoItem(label = "教室", value = c.classroom.ifEmpty { "未设置" })
                    InfoItem(
                        label = "学分",
                        value = com.wind.ggbond.classtime.util.CourseDisplayFormatter.formatCredit(c.credit).ifEmpty { "未设置" }
                    )
                    if (c.courseCode.isNotEmpty()) {
                        InfoItem(label = "课程代码", value = c.courseCode)
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 时间信息
                InfoSection(title = "时间安排") {
                    InfoItem(label = "星期", value = DateUtils.getDayOfWeekName(c.dayOfWeek))
                    InfoItem(
                        label = "节次",
                        value = com.wind.ggbond.classtime.util.CourseDisplayFormatter.formatSectionRange(c.startSection, c.sectionCount)
                    )
                    com.wind.ggbond.classtime.util.CourseDisplayFormatter.formatClockRange(c.customStartTime, c.customEndTime)?.let { clock ->
                        InfoItem(label = "自定义时间", value = clock)
                    }
                    InfoItem(
                        label = "周次",
                        value = com.wind.ggbond.classtime.util.CourseDisplayFormatter.formatCourseWeeks(c.weeks, c.weekExpression)
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 临时调课功能卡片
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.SwapHoriz,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "临时调课",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Text(
                            text = "如遇临时调课，可快速调整本周或其他周次的上课时间",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Button(
                            onClick = { viewModel.showAdjustmentDialog() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("设置临时调课")
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 考试安排卡片
                ExamInfoSection(
                    course = c,
                    viewModel = viewModel,
                    navController = navController
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 提醒设置卡片 - 带开关
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                    tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(6.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {}
                        
                            Text(
                                text = "提醒设置",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // 通知开关
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "上课提醒",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (c.reminderEnabled) "已开启" else "已关闭",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                            Switch(
                                checked = c.reminderEnabled,
                                onCheckedChange = { enabled ->
                                    viewModel.toggleReminderEnabled(enabled)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(if (enabled) "已开启上课提醒" else "已关闭上课提醒")
                                    }
                                }
                            )
                        }
                        
                        // 提前提醒时间设置（仅在开启提醒时显示）
                        if (c.reminderEnabled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)
                            )
                            InfoItem(
                                label = "提前提醒",
                                value = "${c.reminderMinutes}分钟"
                            )
                        }

                        if (BuildConfig.DEBUG) {
                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)
                            )
                            Text(
                                text = "后台通知测试（开发专用）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                        val notificationManager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                                        if (!notificationManager.canUseFullScreenIntent()) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("需要开启全屏通知权限才能在后台弹出，即将跳转设置")
                                            }
                                            try {
                                                val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                }
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                }
                                                context.startActivity(intent)
                                            }
                                            return@Button
                                        }
                                    }
                                    viewModel.sendBackgroundTestNotification(c, 10)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("10秒后将发送通知，请切换到后台观察")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("后台通知测试（10秒）")
                            }
                        }
                    }
                }
                
                // 备注
                if (c.note.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    InfoSection(title = "备注") {
                        Text(
                            text = c.note,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(80.dp))
            }
        } ?: run {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
    }
    
    CourseDetailWriteDialogs(
        courseId = courseId,
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
        onCourseDeleted = { navController.navigateUp() }
    )
    
    // 临时调课对话框
    if (showAdjustmentDialog && course != null && currentSchedule != null) {
        LaunchedEffect(Unit) {
            adjustmentViewModel.loadCourse(courseId, currentWeekNumber, currentSchedule?.totalWeeks ?: 20)
        }
        
        LaunchedEffect(adjustmentSaveState) {
            when (val state = adjustmentSaveState) {
                is CourseAdjustmentViewModel.SaveState.Success -> {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(state.message)
                    }
                    viewModel.hideAdjustmentDialog()
                    adjustmentViewModel.resetSaveState()
                }
                is CourseAdjustmentViewModel.SaveState.Error -> {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(state.message)
                    }
                    adjustmentViewModel.resetSaveState()
                }
                else -> {}
            }
        }

        val currentCourse = course
        val currentSch = currentSchedule
        if (currentCourse != null && currentSch != null) {
            com.wind.ggbond.classtime.ui.screen.course.components.CourseAdjustmentDialog(
                course = currentCourse,
                currentWeekNumber = adjustmentViewModel.originalWeekNumber.collectAsState().value,
                totalWeeks = currentSch.totalWeeks,
            newWeekNumber = adjustmentViewModel.newWeekNumber.collectAsState().value,
            newDayOfWeek = adjustmentViewModel.newDayOfWeek.collectAsState().value,
            newStartSection = adjustmentViewModel.newStartSection.collectAsState().value,
            newSectionCount = adjustmentViewModel.newSectionCount.collectAsState().value,
            newClassroom = adjustmentViewModel.newClassroom.collectAsState().value,
            reason = adjustmentViewModel.reason.collectAsState().value,
            hasConflict = adjustmentViewModel.hasConflict.collectAsState().value,
            conflictMessage = adjustmentViewModel.conflictMessage.collectAsState().value,
            isSaving = adjustmentSaveState is CourseAdjustmentViewModel.SaveState.Saving,
            onNewWeekNumberChange = { adjustmentViewModel.setNewWeekNumber(it) },
            onNewDayOfWeekChange = { adjustmentViewModel.setNewDayOfWeek(it) },
            onNewStartSectionChange = { adjustmentViewModel.setNewStartSection(it) },
            onNewSectionCountChange = { adjustmentViewModel.setNewSectionCount(it) },
            onNewClassroomChange = { adjustmentViewModel.setNewClassroom(it) },
            onReasonChange = { adjustmentViewModel.setReason(it) },
            onConfirm = { adjustmentViewModel.saveAdjustment() },
            onDismiss = { viewModel.hideAdjustmentDialog() }
            )
        }
    }
}

/** 整页和底部弹层共用的写入结果与课程、考试操作。 */
@Composable
internal fun CourseDetailWriteDialogs(
    courseId: Long,
    viewModel: CourseDetailViewModel,
    snackbarHostState: SnackbarHostState,
    onCourseDeleted: () -> Unit,
    onExamDeleted: () -> Unit = {},
    onCourseUpdated: () -> Unit = {}
) {
    // 消费成功结果会移除对话框，提示需要跟随页面的生命周期。
    val scope = rememberCoroutineScope()
    val haptic = rememberAppHapticFeedback()
    val writeState by viewModel.writeState.collectAsState()
    val state = writeState?.takeIf { it.courseId == courseId } ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnDeleted by rememberUpdatedState(onCourseDeleted)
    val currentOnExamDeleted by rememberUpdatedState(onExamDeleted)
    val currentOnUpdated by rememberUpdatedState(onCourseUpdated)
    if (state.status == DetailWriteStatus.Succeeded) {
        // 删除提交后 Room 可先发出空课程，成功回调不依赖课程行仍在界面上。
        LaunchedEffect(viewModel, state, lifecycle) {
            lifecycle.withResumed {
                if (viewModel.consumeSuccess(state)) {
                    haptic.confirm()
                    when (state.action) {
                        DetailAction.DeleteCourse -> currentOnDeleted()
                        DetailAction.DeleteExam -> currentOnExamDeleted()
                        DetailAction.AddExam -> scope.launch { snackbarHostState.showSnackbar("考试已添加") }
                        DetailAction.UpdateCourse -> currentOnUpdated()
                    }
                }
            }
        }
        return
    }

    // 课程编辑保留在弹层内；失败提示与重试按钮跟随原表单。
    if (state.action == DetailAction.UpdateCourse) return

    val saving = state.status == DetailWriteStatus.Saving
    val failed = state.status == DetailWriteStatus.Failed
    if (state.action == DetailAction.DeleteCourse) {
        AppGlassAlertDialog(
            onDismissRequest = viewModel::hideDeleteDialog,
            title = { Text("删除课程") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("删除课程会一并删除相关提醒、考试和调课记录。此操作无法撤销。")
                    if (failed) Text("删除失败，请重试", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.reject()
                        viewModel.deleteCourse(courseId)
                    },
                    enabled = !saving,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (saving) "删除中…" else "删除")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::hideDeleteDialog, enabled = !saving) { Text("取消") }
            }
        )
    } else if (state.action == DetailAction.DeleteExam) {
        val exams by viewModel.exams.collectAsState()
        val examName = exams.firstOrNull { it.id == state.examId }?.examType ?: "考试"
        AppGlassAlertDialog(
            onDismissRequest = viewModel::hideDeleteExamDialog,
            title = { Text("删除考试") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确定要删除这场${examName}吗？此操作无法撤销。")
                    if (failed) Text("删除失败，请重试", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.reject()
                        state.examId?.let(viewModel::deleteExam)
                    },
                    enabled = !saving,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (saving) "删除中…" else "删除")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::hideDeleteExamDialog, enabled = !saving) { Text("取消") }
            }
        )
    } else {
        val course by viewModel.course.collectAsState()
        val schedule by viewModel.currentSchedule.collectAsState()
        val currentWeekNumber by viewModel.currentWeekNumber.collectAsState()
        val courseVal = course?.takeIf { it.id == courseId } ?: return
        val scheduleVal = schedule ?: return
        val context = LocalContext.current
        if (failed) {
            LaunchedEffect(viewModel, state, lifecycle) {
                lifecycle.withResumed {
                    if (viewModel.resumeExamEditing(state)) {
                        Toast.makeText(context, "考试添加失败，请重试", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        // 仅在对话框重新创建时回填已提交的内容，普通失败重试保留原表单的编辑状态。
        val restoredDraft = remember(courseId) { state.examDraft }
        AddExamDialog(
            course = courseVal,
            currentWeek = currentWeekNumber,
            totalWeeks = scheduleVal.totalWeeks,
            onDismiss = viewModel::hideAddExamDialog,
            onConfirm = viewModel::saveExam,
            existingExam = restoredDraft,
            isSaving = saving
        )
    }
}

@Composable
fun InfoSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.size(6.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {}
                
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
fun InfoItem(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun ExamInfoSection(
    course: com.wind.ggbond.classtime.data.local.entity.Course,
    viewModel: CourseDetailViewModel,
    navController: NavController
) {
    val exams by viewModel.exams.collectAsState()
    
    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "考试安排",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                
                // 添加考试按钮
                TextButton(onClick = { viewModel.showAddExamDialog() }) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("添加")
                }
            }
            
            if (exams.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "暂无考试安排",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                
                exams.forEach { exam ->
                    ExamInfoItem(
                        exam = exam,
                        onDelete = { viewModel.showDeleteExamDialog(exam.id) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
fun ExamInfoItem(
    exam: com.wind.ggbond.classtime.data.local.entity.Exam,
    onDelete: () -> Unit
) {
    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
        tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainer,
        borderWhenFlat = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Assignment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = exam.examType,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "删除",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // 时间信息
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = exam.getTimeDescription(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // 地点信息
            if (exam.location.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = exam.location + if (exam.seat.isNotEmpty()) " (${exam.seat})" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            // 备注
            if (exam.note.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = exam.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
            }
        }
    }
}
