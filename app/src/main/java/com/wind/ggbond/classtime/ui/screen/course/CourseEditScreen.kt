package com.wind.ggbond.classtime.ui.screen.course

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.screen.course.components.toHexString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.screen.course.components.AdvancedSettingsSection
import com.wind.ggbond.classtime.ui.screen.course.components.BasicInfoSection
import com.wind.ggbond.classtime.ui.screen.course.components.WeekSelectorDialog
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseEditScreen(
    navController: NavController,
    courseId: Long?,
    defaultDayOfWeek: Int? = null,
    defaultStartSection: Int? = null,
    defaultSectionCount: Int? = null,
    defaultWeekNumber: Int? = null,
    defaultCourseName: String? = null,
    viewModel: CourseEditViewModel = hiltViewModel()
) {
    LaunchedEffect(courseId) {
        if (courseId != null && courseId > 0) {
            viewModel.loadCourse(courseId)
        }
    }
    LaunchedEffect(courseId, defaultDayOfWeek, defaultStartSection, defaultSectionCount, defaultWeekNumber, defaultCourseName) {
        if (courseId == null) {
            viewModel.applyDefaultsIfNeeded(
                dayOfWeek = defaultDayOfWeek,
                startSection = defaultStartSection,
                sectionCount = defaultSectionCount,
                weekNumber = defaultWeekNumber,
                courseName = defaultCourseName
            )
        }
    }

    val isEdit = remember(courseId) { courseId != null && courseId > 0 }

    val courseName by viewModel.courseName.collectAsState()
    val teacher by viewModel.teacher.collectAsState()
    val classroom by viewModel.classroom.collectAsState()
    val dayOfWeek by viewModel.dayOfWeek.collectAsState()
    val startSection by viewModel.startSection.collectAsState()
    val sectionCount by viewModel.sectionCount.collectAsState()
    val selectedWeeks by viewModel.selectedWeeks.collectAsState()
    val selectedColor by viewModel.selectedColor.collectAsState()
    val reminderEnabled by viewModel.reminderEnabled.collectAsState()
    val reminderMinutes by viewModel.reminderMinutes.collectAsState()
    val note by viewModel.note.collectAsState()
    val credit by viewModel.credit.collectAsState()
    val totalWeeks by viewModel.totalWeeks.collectAsState()

    val showWeekSelector by viewModel.showWeekSelector.collectAsState()
    val showColorPicker by viewModel.showColorPicker.collectAsState()

    val saveState by viewModel.saveState.collectAsState()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsState()
    var showDiscardDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    val context = LocalContext.current
    val haptic = rememberAppHapticFeedback()

    val requestBack: () -> Unit = {
        if (hasUnsavedChanges && saveState !is SaveState.Saving) {
            haptic.tick()
            showDiscardDialog = true
        } else if (saveState !is SaveState.Saving) {
            haptic.click()
            navController.navigateUp()
        }
    }

    BackHandler(enabled = hasUnsavedChanges || saveState is SaveState.Saving) {
        requestBack()
    }

    LaunchedEffect(saveState) {
        when (val state = saveState) {
            is SaveState.Success -> {
                haptic.confirm()
                val previous = navController.previousBackStackEntry
                previous?.savedStateHandle?.set("course_saved", state.message)
                viewModel.resetSaveState()
                if (!navController.popBackStack()) {
                    navController.navigate(com.wind.ggbond.classtime.ui.navigation.BottomNavItem.Schedule.route) {
                        launchSingleTop = true
                    }
                }
            }
            is SaveState.Error -> {
                haptic.reject()
                snackbarHostState.showSnackbar(
                    message = state.message,
                    duration = SnackbarDuration.Long
                )
                viewModel.resetSaveState()
            }
            SaveState.Idle, SaveState.Saving -> {}
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .imePadding()
            )
        },
        topBar = {
            GlassTopAppBar(
                title = { Text(if (isEdit) "编辑课程" else "新增课程") },
                navigationIcon = {
                    IconButton(onClick = requestBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = {
                            haptic.click()
                            viewModel.saveCourse()
                        },
                        enabled = saveState !is SaveState.Saving && courseName.isNotBlank(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        if (saveState is SaveState.Saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "确认",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (saveState is SaveState.Saving) "保存中..." else "保存")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            BasicInfoSection(
                courseName = courseName,
                onCourseNameChange = { viewModel.updateCourseName(it) },
                teacher = teacher,
                onTeacherChange = { viewModel.updateTeacher(it) },
                classroom = classroom,
                onClassroomChange = { viewModel.updateClassroom(it) },
                dayOfWeek = dayOfWeek,
                onDayOfWeekChange = { viewModel.updateDayOfWeek(it) },
                startSection = startSection,
                onStartSectionChange = { viewModel.updateStartSection(it) },
                sectionCount = sectionCount,
                onSectionCountChange = { viewModel.updateSectionCount(it) },
                selectedWeeks = selectedWeeks.toSet(),
                onShowWeekSelector = { viewModel.showWeekSelector() }
            )

            Spacer(modifier = Modifier.height(16.dp))

            AdvancedSettingsSection(
                selectedColor = selectedColor,
                onColorChange = { viewModel.updateColor(it) },
                onShowColorPicker = { viewModel.showColorPicker() },
                reminderEnabled = reminderEnabled,
                onReminderEnabledChange = { viewModel.updateReminderEnabled(it) },
                reminderMinutes = reminderMinutes,
                onReminderMinutesChange = { viewModel.updateReminderMinutes(it) },
                credit = credit,
                onCreditChange = { viewModel.updateCredit(it) },
                note = note,
                onNoteChange = { viewModel.updateNote(it) }
            )
        }
    }

    if (showWeekSelector) {
        WeekSelectorDialog(
            selectedWeeks = selectedWeeks,
            maxWeeks = totalWeeks,
            onDismiss = {
                haptic.click()
                viewModel.hideWeekSelector()
            },
            onConfirm = { weeks ->
                haptic.confirm()
                viewModel.updateSelectedWeeks(weeks)
                viewModel.hideWeekSelector()
            }
        )
    }

    if (showColorPicker) {
        AppGlassAlertDialog(
            onDismissRequest = { viewModel.hideColorPicker() },
            title = { Text("选择颜色") },
            text = {
                Column {
                    com.wind.ggbond.classtime.ui.theme.CourseColors.chunked(5).forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            row.forEach { color ->
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(color)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                            RoundedCornerShape(24.dp)
                                        )
                                        .clickable {
                                            haptic.tick()
                                            viewModel.updateColor(toHexString(color))
                                            viewModel.hideColorPicker()
                                        }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    haptic.click()
                    viewModel.hideColorPicker()
                }) {
                    Text("关闭")
                }
            }
        )
    }

    if (showDiscardDialog) {
        AppGlassAlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("放弃未保存的修改？") },
            text = { Text("当前课程信息尚未保存，退出后修改内容将会丢失。") },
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
