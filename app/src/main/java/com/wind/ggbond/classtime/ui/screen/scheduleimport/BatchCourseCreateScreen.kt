@file:OptIn(ExperimentalLayoutApi::class)

package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.navigation.BottomNavItem
import com.wind.ggbond.classtime.ui.screen.course.components.WeekSelectorDialog
import com.wind.ggbond.classtime.ui.components.ScheduleSelectionState
import com.wind.ggbond.classtime.ui.components.ScheduleExpiredDialog
import com.wind.ggbond.classtime.ui.components.CreateScheduleDialog
import com.wind.ggbond.classtime.util.DateUtils
import com.wind.ggbond.classtime.util.WeekParser

enum class BatchPhase(val label: String) {
    BASIC_INFO("基础信息"),
    DETAILED_CONFIG("上课安排"),
    PREVIEW("核对课程")
}

enum class ConfigStep(val step: Int) {
    TIME_SCHEDULE(1),
    WEEK_SELECTION(2),
    REMINDER_AND_NOTES(3)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchCourseCreateScreen(
    navController: NavController,
    viewModel: BatchCourseCreateViewModel = hiltViewModel()
) {
    val courseItems by viewModel.courseItems.collectAsState()
    val saveState by viewModel.saveState.collectAsState()
    val showWeekSelectorState by viewModel.showWeekSelector.collectAsState()
    val showClipboardImport by viewModel.showClipboardImport.collectAsState()
    val scheduleState by viewModel.scheduleState.collectAsState()

    var currentPhase by rememberSaveable { mutableStateOf(BatchPhase.BASIC_INFO) }
    var currentCourseIndex by rememberSaveable { mutableIntStateOf(0) }
    var currentConfigStep by rememberSaveable { mutableIntStateOf(1) }
    var editingPreviewSchedule by rememberSaveable { mutableStateOf(false) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            snackbarMessage = null
        }
    }

    when (val state = scheduleState) {
        is ScheduleSelectionState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
        }
        is ScheduleSelectionState.NeedCreate -> {
            CreateScheduleDialog(
                onConfirm = { name, startDate, totalWeeks -> viewModel.createSchedule(name, startDate, totalWeeks) },
                onDismiss = { navController.navigateUp() }
            )
            return
        }
        is ScheduleSelectionState.Expired -> {
            ScheduleExpiredDialog(
                schedule = state.schedule,
                onContinue = { viewModel.confirmUseExpiredSchedule() },
                onCreateNew = { viewModel.switchToCreateNewSchedule() },
                onDismiss = { navController.navigateUp() }
            )
            return
        }
        is ScheduleSelectionState.Ready -> {}
    }

    LaunchedEffect(saveState) {
        when (val state = saveState) {
            is BatchSaveState.Success -> {
                snackbarHostState.showSnackbar(
                    "成功创建 ${state.courseCount} 门课程（${state.recordCount} 条记录）",
                    duration = SnackbarDuration.Short
                )
                kotlinx.coroutines.delay(800)
                // 直接导航到课表标签页，不使用 Screen.Main.createRoute
                navController.navigate(BottomNavItem.Schedule.route) {
                    // 清空到根路由
                    popUpTo(navController.graph.startDestinationId) {
                        inclusive = false
                    }
                    // 避免重复导航
                    launchSingleTop = true
                    // 恢复状态
                    restoreState = true
                }
            }
            is BatchSaveState.Error -> {
                snackbarHostState.showSnackbar(state.message, duration = SnackbarDuration.Long)
                viewModel.resetSaveState()
            }
            else -> {}
        }
    }

    val canNavigateBack = saveState !is BatchSaveState.Saving && saveState !is BatchSaveState.Success
    val focusManager = LocalFocusManager.current
    val goBack: () -> Unit = {
        focusManager.clearFocus()
        when (currentPhase) {
            BatchPhase.BASIC_INFO -> navController.navigateUp()
            BatchPhase.DETAILED_CONFIG -> {
                currentPhase = if (editingPreviewSchedule) BatchPhase.PREVIEW else BatchPhase.BASIC_INFO
                editingPreviewSchedule = false
            }
            BatchPhase.PREVIEW -> currentPhase = BatchPhase.DETAILED_CONFIG
        }
    }
    BackHandler(enabled = currentPhase != BatchPhase.BASIC_INFO) {
        if (canNavigateBack) goBack()
    }

    Scaffold(
        // 外层导航容器已经留出了系统导航栏空间。
        modifier = Modifier.consumeWindowInsets(WindowInsets.navigationBars).imePadding(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("批量添加课程") },
                navigationIcon = {
                    IconButton(onClick = goBack, enabled = canNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    if (currentPhase == BatchPhase.BASIC_INFO) {
                        IconButton(onClick = {
                            focusManager.clearFocus()
                            viewModel.showClipboardImport(courseItems.firstOrNull()?.id ?: 0L)
                        }) {
                            Icon(Icons.Default.ContentPasteGo, "从剪贴板导入")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            BatchPhaseHeader(currentPhase)
            when (currentPhase) {
                BatchPhase.BASIC_INFO -> BasicInfoPhase(
                    courseItems = courseItems,
                    viewModel = viewModel,
                    onNext = {
                        focusManager.clearFocus()
                        currentCourseIndex = 0
                        currentConfigStep = 1
                        currentPhase = BatchPhase.DETAILED_CONFIG
                    }
                )

                BatchPhase.DETAILED_CONFIG -> DetailedConfigPhase(
                    courseItems = courseItems,
                    currentIndex = currentCourseIndex,
                    currentStep = currentConfigStep,
                    editingPreviewSchedule = editingPreviewSchedule,
                    viewModel = viewModel,
                    onNextCourse = {
                        if (currentCourseIndex < courseItems.size - 1) {
                            currentCourseIndex++
                            currentConfigStep = 1
                        }
                    },
                    onStepChange = { currentConfigStep = it },
                    onComplete = {
                        val incompleteIndex = courseItems.indexOfFirst { !it.hasCompleteSchedule() }
                        if (incompleteIndex >= 0) {
                            currentCourseIndex = incompleteIndex
                            currentConfigStep = if (courseItems[incompleteIndex].hasValidTimeSlots()) 2 else 1
                        } else {
                            currentPhase = BatchPhase.PREVIEW
                            editingPreviewSchedule = false
                        }
                    },
                    onCourseClick = { index ->
                        focusManager.clearFocus()
                        currentCourseIndex = index
                        currentConfigStep = 1
                    }
                )

                BatchPhase.PREVIEW -> PreviewPhase(
                    courseItems = courseItems,
                    onEdit = { index ->
                        editingPreviewSchedule = true
                        currentCourseIndex = index
                        currentConfigStep = 1
                        currentPhase = BatchPhase.DETAILED_CONFIG
                    },
                    onSaveAll = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.saveAll()
                    },
                    viewModel = viewModel,
                    isSaving = saveState is BatchSaveState.Saving,
                    isSaveComplete = saveState is BatchSaveState.Success
                )
            }
        }
    }

    (saveState as? BatchSaveState.Saving)?.let { state ->
        BatchSaveProgressDialog(message = state.message)
    }

    if (showWeekSelectorState != null) {
        WeekSelectorDialog(
            selectedWeeks = viewModel.getCurrentEditingWeeks(),
            onDismiss = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.hideWeekSelector()
            },
            onConfirm = { weeks ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.confirmWeekSelection(weeks)
            }
        )
    }

    showClipboardImport?.let { importTarget ->
        ClipboardImportDialog(
            onDismiss = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.hideClipboardImport()
            },
            onConfirm = { text ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                snackbarMessage = viewModel.applyFromClipboard(importTarget, text)
                viewModel.hideClipboardImport()
            },
            clipboardManager = LocalClipboardManager.current
        )
    }
}

@Composable
private fun BatchSaveProgressDialog(message: String) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                CircularProgressIndicator()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "正在创建课程",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardImportDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager
) {
    var text by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        clipboardManager.getText()?.let { text = it.toString() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("从剪贴板导入") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("粘贴课程信息") },
                placeholder = { Text("在此粘贴从其他应用复制的课程信息...") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(12.dp)
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text) },
                enabled = text.isNotBlank()
            ) { Text("导入") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun BatchPhaseHeader(phase: BatchPhase) {
    val colors = MaterialTheme.colorScheme
    val position = phase.ordinal + 1
    val total = BatchPhase.entries.size
    val progressDescription = "$position / $total"
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(phase.label, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text(progressDescription, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { position.toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = colors.primary,
            trackColor = colors.surfaceContainerHighest
        )
    }
}

@Composable
private fun BatchFooter(
    action: String,
    onAction: () -> Unit,
    enabled: Boolean = true,
    secondaryAction: String? = null,
    onSecondaryAction: () -> Unit = {},
    message: String? = null
) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colors.outlineVariant)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                message?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (secondaryAction != null) {
                        TextButton(
                            onClick = onSecondaryAction,
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface)
                        ) { Text(secondaryAction) }
                    }
                    FilledTonalButton(
                        onClick = onAction,
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer
                        )
                    ) { Text(action) }
                }
            }
        }
    }
}

@Composable
private fun BasicInfoPhase(
    courseItems: List<BatchCourseItem>,
    viewModel: BatchCourseCreateViewModel,
    onNext: () -> Unit
) {
    val listState = rememberLazyListState()
    var expandedId by rememberSaveable { mutableStateOf(courseItems.firstOrNull()?.id) }
    var scrollTarget by remember { mutableStateOf<Long?>(null) }
    var showNameErrors by rememberSaveable { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<BatchCourseItem?>(null) }
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val targetIndex = courseItems.indexOfFirst { it.id == scrollTarget }

    LaunchedEffect(targetIndex) {
        if (targetIndex >= 0) {
            listState.scrollToItem(targetIndex)
            scrollTarget = null
        }
    }

    fun openCourse(id: Long) {
        expandedId = id
        scrollTarget = id
    }

    fun addCourse() {
        focusManager.clearFocus()
        showNameErrors = false
        openCourse(viewModel.addCourseItemCollapsed())
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "${courseItems.size} 门课程",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant
            )
            Button(
                onClick = ::addCourse,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("添加课程")
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(courseItems, key = { _, course -> course.id }) { index, course ->
                val isExpanded = expandedId == course.id
                val missingName = showNameErrors && course.courseName.isBlank()
                Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(onClickLabel = if (isExpanded) "收起课程" else "编辑课程") {
                                    focusManager.clearFocus()
                                    if (isExpanded) expandedId = null else openCourse(course.id)
                                }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (course.courseName.isNotBlank()) {
                                Text("${index + 1}", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    course.courseName.ifBlank { "课程 ${index + 1}" },
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val details = listOf(course.teacher, course.defaultClassroom)
                                    .filter { it.isNotBlank() }.joinToString(" · ")
                                if (!isExpanded && (missingName || details.isNotEmpty())) {
                                    Text(
                                        text = if (missingName) "请填写课程名称" else details,
                                        color = if (missingName) colors.error else colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                        }
                        if (isExpanded) {
                            BasicInfoFields(
                                course = course,
                                nameError = missingName,
                                canDelete = courseItems.size > 1,
                                viewModel = viewModel,
                                onDelete = { pendingRemoval = course }
                            )
                        }
                    }
                }
            }
        }

        BatchFooter(
            action = "设置上课安排",
            enabled = courseItems.isNotEmpty(),
            onAction = {
                val invalid = courseItems.firstOrNull { it.courseName.isBlank() }
                if (invalid == null) onNext()
                else {
                    showNameErrors = true
                    openCourse(invalid.id)
                }
            }
        )
    }

    pendingRemoval?.let { course ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text("移除课程？") },
            text = { Text("将移除「${course.courseName.ifBlank { "未命名课程" }}」和已填写的上课安排。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeCourseItem(course.id)
                    pendingRemoval = null
                    courseItems.firstOrNull { it.id != course.id }?.let { openCourse(it.id) }
                }, colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) { Text("移除") }
            },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun batchFieldColors(): TextFieldColors {
    val colors = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.onSurfaceVariant,
        unfocusedBorderColor = colors.onSurfaceVariant.copy(alpha = 0.78f),
        focusedLabelColor = colors.onSurfaceVariant,
        cursorColor = colors.onSurfaceVariant,
        errorLabelColor = colors.onErrorContainer,
        errorSupportingTextColor = colors.onErrorContainer
    )
}

@Composable
private fun BasicInfoFields(
    course: BatchCourseItem,
    nameError: Boolean,
    canDelete: Boolean,
    viewModel: BatchCourseCreateViewModel,
    onDelete: () -> Unit
) {
    var showDetails by rememberSaveable(course.id) { mutableStateOf(false) }
    var credit by rememberSaveable(course.id) { mutableStateOf(course.credit?.toString().orEmpty()) }
    LaunchedEffect(course.credit) {
        if (credit.toFloatOrNull() != course.credit) credit = course.credit?.toString().orEmpty()
    }
    val colors = MaterialTheme.colorScheme
    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = batchFieldColors()
    val nextKeyboard = KeyboardOptions(imeAction = ImeAction.Next)

    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = course.courseName,
            onValueChange = { viewModel.updateCourseName(course.id, it) },
            label = { Text("课程名称（必填）") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = nameError,
            supportingText = if (nameError) ({ Text("请填写课程名称") }) else null,
            keyboardOptions = nextKeyboard,
            shape = fieldShape,
            colors = fieldColors
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = course.teacher,
                onValueChange = { viewModel.updateTeacher(course.id, it) },
                label = { Text("教师") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = nextKeyboard,
                shape = fieldShape,
                colors = fieldColors
            )
            OutlinedTextField(
                value = course.defaultClassroom,
                onValueChange = { viewModel.updateDefaultClassroom(course.id, it) },
                label = { Text("教室") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = if (showDetails) ImeAction.Next else ImeAction.Done),
                shape = fieldShape,
                colors = fieldColors
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(
                onClick = { showDetails = !showDetails },
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
            ) {
                Text("学分与课程类型")
                Spacer(Modifier.width(4.dp))
                Icon(if (showDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, "移除课程", tint = colors.onSurfaceVariant)
                }
            }
        }
        if (showDetails) {
            OutlinedTextField(
                value = credit,
                onValueChange = { next ->
                    if (next.matches(Regex("[0-9]{0,5}(\\.[0-9]{0,2})?"))) {
                        credit = next
                        viewModel.updateCredit(course.id, next.toFloatOrNull())
                    }
                },
                label = { Text("学分") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                shape = fieldShape,
                colors = fieldColors
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("必修", "选修").forEach { type ->
                    FilterChip(
                        selected = course.courseType == type,
                        onClick = { viewModel.updateCourseType(course.id, type.takeUnless { it == course.courseType }) },
                        label = { Text(type) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailedConfigPhase(
    courseItems: List<BatchCourseItem>,
    currentIndex: Int,
    currentStep: Int,
    editingPreviewSchedule: Boolean,
    viewModel: BatchCourseCreateViewModel,
    onNextCourse: () -> Unit,
    onStepChange: (Int) -> Unit,
    onComplete: () -> Unit,
    onCourseClick: (Int) -> Unit
) {
    val course = courseItems.getOrNull(currentIndex) ?: return
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val timeValid = course.hasValidTimeSlots()
    val weeksValid = course.timeSlots.all { it.customWeeks.isNotEmpty() }
    val validationMessage = when {
        currentStep == 1 && !timeValid -> "请完善时间段配置"
        currentStep == 2 && !weeksValid -> "请为所有时间段选择周次"
        else -> null
    }
    val hasNextCourse = !editingPreviewSchedule && currentIndex < courseItems.lastIndex

    Column(Modifier.fillMaxSize()) {
        if (courseItems.size > 1) {
            CourseProgressIndicator(courseItems, currentIndex, onCourseClick)
        } else {
            Text(
                course.courseName,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("时间", "周次", "提醒与备注").forEachIndexed { index, label ->
                val step = index + 1
                val selected = step == currentStep
                Surface(
                    modifier = Modifier.weight(if (index == 2) 1.45f else 1f),
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) colors.secondaryContainer else colors.background,
                    contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
                ) {
                    Box(
                        Modifier.selectable(
                            selected = selected,
                            enabled = step <= currentStep,
                            role = Role.Tab,
                            onClick = { focusManager.clearFocus(); onStepChange(step) }
                        ).heightIn(min = 48.dp).padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(course.id, currentStep) {
                when (currentStep) {
                    1 -> TimeScheduleStep(course, course.id, viewModel)
                    2 -> WeekSelectionStep(course, course.id, viewModel)
                    3 -> ReminderAndNotesStep(course, viewModel)
                }
            }
        }
        BatchFooter(
            action = when {
                currentStep == 1 -> "设置周次"
                currentStep == 2 -> "设置提醒与备注"
                hasNextCourse -> "下一门课程"
                editingPreviewSchedule -> "返回核对"
                else -> "核对课程"
            },
            onAction = {
                focusManager.clearFocus()
                when {
                    currentStep < 3 -> onStepChange(currentStep + 1)
                    hasNextCourse -> onNextCourse()
                    else -> onComplete()
                }
            },
            enabled = validationMessage == null,
            secondaryAction = "上一步".takeIf { currentStep > 1 },
            onSecondaryAction = { focusManager.clearFocus(); onStepChange(currentStep - 1) },
            message = validationMessage
        )
    }
}

private fun BatchCourseItem.hasValidTimeSlots(): Boolean = timeSlots.isNotEmpty() && timeSlots.all { slot ->
    slot.dayOfWeek in 1..7 && slot.startSection >= 1 && slot.sectionCount >= 1
}

private fun BatchCourseItem.hasCompleteSchedule(): Boolean =
    hasValidTimeSlots() && timeSlots.all { it.customWeeks.isNotEmpty() }

@Composable
private fun CourseProgressIndicator(
    courses: List<BatchCourseItem>,
    currentIndex: Int,
    onCourseClick: (Int) -> Unit
) {
    val state = rememberLazyListState()
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(currentIndex) {
        if (state.layoutInfo.visibleItemsInfo.none { it.index == currentIndex }) {
            state.scrollToItem(currentIndex)
        }
    }
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        itemsIndexed(courses, key = { _, item -> item.id }) { index, course ->
            val selected = index == currentIndex
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
                contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
            ) {
                Box(
                    Modifier.selectable(selected = selected, role = Role.Tab) {
                        if (!selected) onCourseClick(index)
                    }.widthIn(max = 188.dp).heightIn(min = 48.dp).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${index + 1}. ${course.courseName}",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeScheduleStep(course: BatchCourseItem, courseId: Long, viewModel: BatchCourseCreateViewModel) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val newestId = latestTimeSlotId(course.timeSlots)
    var expandedId by rememberSaveable { mutableStateOf(newestId) }
    var pendingRemoval by remember { mutableStateOf<TimeSlot?>(null) }
    LaunchedEffect(newestId) {
        expandedId = newestId
        listState.scrollToItem(0)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "add_slot") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = { focusManager.clearFocus(); viewModel.addTimeSlot(courseId) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("添加时间段")
                }
            }
        }
        itemsIndexed(course.timeSlots, key = { _, slot -> slot.id }) { index, slot ->
            if (expandedId == slot.id) {
                TimeSlotEditRowExpanded(
                    slotIndex = course.timeSlots.size - index,
                    slot = slot,
                    canDelete = course.timeSlots.size > 1,
                    onDelete = { pendingRemoval = slot },
                    onUpdate = { day, start, duration, room ->
                        if (day != slot.dayOfWeek) viewModel.updateSlotDayOfWeek(courseId, slot.id, day)
                        if (start != slot.startSection) viewModel.updateSlotStartSection(courseId, slot.id, start)
                        if (duration != slot.sectionCount) viewModel.updateSlotEndSection(courseId, slot.id, duration)
                        if (room != slot.classroom) viewModel.updateSlotClassroom(courseId, slot.id, room)
                    },
                    defaultClassroom = course.defaultClassroom,
                    viewModel = viewModel
                )
            } else {
                Surface(
                    onClick = { focusManager.clearFocus(); expandedId = slot.id },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceContainerLow
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(slotTimeLabel(slot), style = MaterialTheme.typography.titleSmall)
                            val room = slot.classroom.ifBlank { course.defaultClassroom }
                            if (room.isNotBlank()) Text(room, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ExpandMore, null)
                    }
                }
            }
        }
    }
    pendingRemoval?.let { slot ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text("移除时间段？") },
            text = { Text("将移除 ${slotTimeLabel(slot)} 的上课安排和周次。") },
            confirmButton = {
                TextButton(onClick = {
                    focusManager.clearFocus()
                    viewModel.removeTimeSlot(courseId, slot.id)
                    expandedId = latestTimeSlotId(course.timeSlots.filter { it.id != slot.id })
                    pendingRemoval = null
                }, colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) { Text("移除") }
            },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun WeekSelectionStep(course: BatchCourseItem, courseId: Long, viewModel: BatchCourseCreateViewModel) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(course.timeSlots, key = { it.id }) { slot ->
            Surface(
                onClick = { viewModel.showWeekSelector(courseId, slot.id) },
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(slotTimeLabel(slot), style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (slot.customWeeks.isEmpty()) "选择周次" else WeekParser.formatWeekList(slot.customWeeks),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ReminderAndNotesStep(course: BatchCourseItem, viewModel: BatchCourseCreateViewModel) {
    var reminderEnabled by remember(course.id) { mutableStateOf(course.reminderEnabled) }
    var reminderMinutes by remember(course.id) { mutableIntStateOf(course.reminderMinutes) }
    var notes by remember(course.id) { mutableStateOf(course.note) }

    LaunchedEffect(course.id, course.reminderEnabled) {
        if (reminderEnabled != course.reminderEnabled) {
            reminderEnabled = course.reminderEnabled
        }
    }
    LaunchedEffect(course.id, course.reminderMinutes) {
        if (reminderMinutes != course.reminderMinutes) {
            reminderMinutes = course.reminderMinutes
        }
    }
    LaunchedEffect(course.id, course.note) {
        if (notes != course.note) {
            notes = course.note
        }
    }
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerLow) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("课前提醒", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = reminderEnabled,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                reminderEnabled = it
                                viewModel.updateReminderEnabled(course.id, it)
                            }
                        )
                    }

                    if (reminderEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                        Text(
                            text = "提前提醒时间",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )

                        val options = listOf(
                            5 to "5分钟",
                            10 to "10分钟",
                            15 to "15分钟",
                            30 to "30分钟",
                            60 to "1小时"
                        )
                        var showCustomInput by remember { mutableStateOf(false) }
                        var customMinutes by remember { mutableStateOf("") }
                        
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            options.forEach { (minutes, label) ->
                                val isSelected = reminderMinutes == minutes && !showCustomInput
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = if (isSelected) colors.secondaryContainer else colors.surfaceContainerHighest,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        reminderMinutes = minutes
                                        viewModel.updateReminderMinutes(course.id, minutes)
                                        showCustomInput = false
                                        customMinutes = ""
                                    }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            
                            // 自定义选项
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = if (showCustomInput) colors.secondaryContainer else colors.surfaceContainerHighest,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showCustomInput = true
                                    customMinutes = if (reminderMinutes !in options.map { it.first }) {
                                        reminderMinutes.toString()
                                    } else {
                                        ""
                                    }
                                }
                            ) {
                                Text(
                                    text = "自定义",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (showCustomInput) FontWeight.Bold else FontWeight.Normal,
                                    color = if (showCustomInput) colors.onSecondaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                        
                        // 自定义输入框
                        if (showCustomInput) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = customMinutes,
                                onValueChange = { newValue ->
                                    customMinutes = newValue
                                    newValue.toIntOrNull()?.let { minutes ->
                                        if (minutes in 1..120) {
                                            reminderMinutes = minutes
                                            viewModel.updateReminderMinutes(course.id, minutes)
                                        }
                                    }
                                },
                                label = { Text("自定义分钟数") },
                                placeholder = { Text("输入1-120之间的数字") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                isError = customMinutes.toIntOrNull()?.let { it !in 1..120 } ?: (customMinutes.isNotBlank()),
                                supportingText = {
                                    if (customMinutes.isNotBlank()) {
                                        val value = customMinutes.toIntOrNull()
                                        if (value == null) {
                                            Text("请输入有效数字", color = MaterialTheme.colorScheme.error)
                                        } else if (value !in 1..120) {
                                            Text("范围应为1-120分钟", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                        Text(
                            text = "提醒预览",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) {
                                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.NotificationsActive, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp)) }
                                    }
                                    Text(text = "课程提醒", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                }

                                Text(text = course.courseName.ifBlank { "未命名课程" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)

                                buildString {
                                    append("")
                                    val locations = course.timeSlots.mapNotNull { slot ->
                                        slot.classroom.ifBlank { course.defaultClassroom.ifBlank { null } }
                                    }.distinct()
                                    if (locations.isNotEmpty()) {
                                        append(locations.joinToString(" / "))
                                    } else {
                                        append("未设置教室")
                                    }
                                }.also {
                                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                buildString {
                                    append("")
                                    val timeInfos = course.timeSlots.map { slot ->
                                        "${DateUtils.getDayOfWeekName(slot.dayOfWeek)} 第${slot.startSection}-${slot.startSection + slot.sectionCount - 1}节"
                                    }
                                    append(timeInfos.joinToString("、"))
                                }.also {
                                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                if (course.teacher.isNotBlank()) {
                                    Text(text = "${course.teacher}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = "提前 $reminderMinutes 分钟提醒",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerLow) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "课程备注（可选）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = {
                            notes = it
                            viewModel.updateNote(course.id, it)
                        },
                        label = { Text("备注") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(12.dp)
                    )

                    val templates = listOf(
                        "期中考试占比30%",
                        "需要携带绘图工具",
                        "实验课注意安全",
                        "需要自带电脑"
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        templates.forEach { template ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = {
                                    notes = if (notes.isBlank()) template else "$notes; $template"
                                    viewModel.updateNote(course.id, notes)
                                }
                            ) {
                                Text(
                                    text = template,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
private fun PreviewPhase(
    courseItems: List<BatchCourseItem>,
    onEdit: (Int) -> Unit,
    onSaveAll: () -> Unit,
    viewModel: BatchCourseCreateViewModel,
    isSaving: Boolean,
    isSaveComplete: Boolean
) {
    var editingCourse by remember { mutableStateOf<BatchCourseItem?>(null) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(courseItems, key = { _, course -> course.id }) { index, course ->
                PreviewCard(
                    course = course,
                    onEdit = { editingCourse = course },
                    onEditSchedule = { onEdit(index) }
                )
            }
        }
        BatchFooter(
            action = when {
                isSaving -> "正在创建…"
                isSaveComplete -> "创建完成"
                else -> "创建 ${courseItems.size} 门课程"
            },
            enabled = !isSaving && !isSaveComplete,
            onAction = onSaveAll
        )
    }

    editingCourse?.let { course ->
        QuickEditDialog(
            courseItem = course,
            onDismiss = { editingCourse = null },
            onConfirm = { updatedCourse ->
                viewModel.updateCourseItem(updatedCourse)
                editingCourse = null
            }
        )
    }
}

@Composable
private fun PreviewCard(course: BatchCourseItem, onEdit: () -> Unit, onEditSchedule: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(course.courseName, style = MaterialTheme.typography.titleMedium)
                    val details = listOf(course.teacher, course.defaultClassroom).filter { it.isNotBlank() }.joinToString(" · ")
                    if (details.isNotEmpty()) {
                        Text(details, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "编辑课程信息") }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Column(
                Modifier.fillMaxWidth().clickable(onClickLabel = "编辑上课安排", onClick = onEditSchedule)
                    .heightIn(min = 48.dp).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                course.timeSlots.forEach { slot ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(slotTimeLabel(slot), style = MaterialTheme.typography.bodyMedium)
                            val details = listOf(
                                if (slot.customWeeks.isEmpty()) "未设置周次" else WeekParser.formatWeekList(slot.customWeeks),
                                slot.classroom.takeIf { it != course.defaultClassroom }.orEmpty()
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            Text(
                                details,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (slot.customWeeks.isEmpty()) colors.error else colors.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                    }
                }
                if (course.timeSlots.isEmpty()) {
                    Text("未设置上课时间", style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
            }
        }
    }
}

private fun slotTimeLabel(slot: TimeSlot): String {
    val end = slot.startSection + slot.sectionCount - 1
    val sections = if (slot.startSection == end) "第${end}节" else "第${slot.startSection}–${end}节"
    return "${DateUtils.getDayOfWeekName(slot.dayOfWeek)} · $sections"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeSlotEditRowExpanded(
    slotIndex: Int,
    slot: TimeSlot,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onUpdate: (Int, Int, Int, String) -> Unit,
    defaultClassroom: String,
    viewModel: BatchCourseCreateViewModel
) {
    val haptic = LocalHapticFeedback.current
    val maxSectionCount by viewModel.maxSectionCount.collectAsState()
    val fieldColors = batchFieldColors()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("时间段 $slotIndex", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, "移除时间段", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            var expandedDay by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = expandedDay, onExpandedChange = { expandedDay = it }) {
                OutlinedTextField(
                    value = DateUtils.getDayOfWeekName(slot.dayOfWeek),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("星期") },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedDay) },
                    colors = fieldColors
                )
                ExposedDropdownMenu(expanded = expandedDay, onDismissRequest = { expandedDay = false }) {
                    (1..7).forEach { day -> DropdownMenuItem(text = { Text(DateUtils.getDayOfWeekName(day)) }, onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onUpdate(day, slot.startSection, slot.sectionCount, slot.classroom); expandedDay = false }) }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                var startText by rememberSaveable(slot.startSection) { mutableStateOf(slot.startSection.toString()) }
                var endText by rememberSaveable(slot.startSection, slot.sectionCount) { mutableStateOf((slot.startSection + slot.sectionCount - 1).toString()) }
                var startError by remember { mutableStateOf<String?>(null) }
                var endError by remember { mutableStateOf<String?>(null) }
                
                OutlinedTextField(
                    value = startText,
                    onValueChange = { newValue ->
                        startText = newValue
                        newValue.toIntOrNull()?.let { newStart ->
                            if (newStart < 1 || newStart > maxSectionCount) {
                                startError = "节次范围应为1-$maxSectionCount"
                            } else {
                                startError = null
                                // 自动设置结束节次为起始+1，默认持续2节
                                val newEnd = (newStart + 1).coerceAtMost(maxSectionCount)
                                endText = newEnd.toString()
                                endError = null
                                onUpdate(slot.dayOfWeek, newStart, newEnd - newStart + 1, slot.classroom)
                            }
                        } ?: run {
                            startError = "请输入有效数字"
                        }
                    },
                    label = { Text("起始节次") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    colors = fieldColors,
                    isError = startError != null,
                    supportingText = startError?.let { { Text(it, style = MaterialTheme.typography.labelSmall) } }
                )
                Text(text = "~", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterVertically))
                OutlinedTextField(
                    value = endText,
                    onValueChange = { newValue ->
                        endText = newValue
                        newValue.toIntOrNull()?.let { newEnd ->
                            if (newEnd < 1 || newEnd > maxSectionCount) {
                                endError = "节次范围应为1-$maxSectionCount"
                            } else if (newEnd < slot.startSection) {
                                endError = "结束节次不能小于起始节次"
                            } else {
                                endError = null
                                // 计算持续节次（结束-起始+1）
                                val sectionCount = newEnd - slot.startSection + 1
                                onUpdate(slot.dayOfWeek, slot.startSection, sectionCount, slot.classroom)
                            }
                        } ?: run {
                            endError = "请输入有效数字"
                        }
                    },
                    label = { Text("结束节次") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    colors = fieldColors,
                    isError = endError != null,
                    supportingText = endError?.let { { Text(it, style = MaterialTheme.typography.labelSmall) } }
                )
            }

            OutlinedTextField(
                value = slot.classroom,
                onValueChange = { onUpdate(slot.dayOfWeek, slot.startSection, slot.sectionCount, it) },
                label = { Text("教室（可选）") },
                placeholder = { if (defaultClassroom.isNotBlank()) Text(defaultClassroom) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(10.dp),
                colors = fieldColors
            )
        }
    }
}

@Composable
private fun QuickEditDialog(
    courseItem: BatchCourseItem,
    onDismiss: () -> Unit,
    onConfirm: (BatchCourseItem) -> Unit
) {
    var name by remember(courseItem.id) { mutableStateOf(courseItem.courseName) }
    var teacher by remember(courseItem.id) { mutableStateOf(courseItem.teacher) }
    var classroom by remember(courseItem.id) { mutableStateOf(courseItem.defaultClassroom) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("快速编辑") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("课程名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("教师") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
                OutlinedTextField(
                    value = classroom,
                    onValueChange = { classroom = it },
                    label = { Text("教室") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onConfirm(
                        courseItem.copy(
                            courseName = name,
                            teacher = teacher,
                            defaultClassroom = classroom
                        )
                    )
                }
            ) {
                Text("确认")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
