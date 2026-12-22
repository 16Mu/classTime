package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.components.CreateScheduleDialog
import com.wind.ggbond.classtime.ui.components.ScheduleExpiredDialog
import com.wind.ggbond.classtime.ui.components.ScheduleSelectionState
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.navigation.BottomNavItem
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.util.CourseDisplayFormatter
import com.wind.ggbond.classtime.util.DateUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class TimeSlotEditorTarget(
    val courseId: Long,
    val editingSlot: TimeSlot?
)

/**
 * 批量添加课程页面（单页聚合卡片流）
 *
 * 交互流程：
 * 1. 空态引导点击「添加第一门课程」→ 轻量弹窗填基础信息 → 卡片插入顶部自动展开，引导点击「添加时间段」；
 * 2. 点击「添加时间段」→ ModalBottomSheet 配置星期、节次/自定义时间、周次与教室 → 带动画插入当前课程；
 * 3. 完成一门课程后引导点击底部「添加课程」→ 编排三段联动动画：
 *    (a) 已展开卡片弹簧收缩
 *    (b) 新卡片从顶部插入并将下方卡片平滑向下挤压（LazyColumn animateItem）
 *    (c) 列表平滑滚动跟随回顶并实时自动展开新课程卡片
 * 4. 所有改动实时持久化草稿，保存时若当前课表已有课程，引导选择「新建课表」或「添加到当前课表」。
 */
@Composable
fun BatchCourseCreateScreen(
    navController: NavController,
    viewModel: BatchCourseCreateViewModel = hiltViewModel()
) {
    val courseItems by viewModel.courseItems.collectAsState()
    val saveState by viewModel.saveState.collectAsState()
    val draftStatus by viewModel.draftStatus.collectAsState()
    val scheduleState by viewModel.scheduleState.collectAsState()
    val currentSchedule by viewModel.currentSchedule.collectAsState()
    val existingCourseCount by viewModel.existingCourseCount.collectAsState()
    val totalWeeks by viewModel.totalWeeks.collectAsState()
    val classTimes by viewModel.classTimes.collectAsState()
    val maxSectionCount by viewModel.maxSectionCount.collectAsState()
    val courseColorPreviewMap by viewModel.courseColorPreviewMap.collectAsState()
    val slotConflicts by viewModel.slotConflicts.collectAsState()
    val animatingCourseId by viewModel.animatingCourseId.collectAsState()
    val animatingSlotId by viewModel.animatingSlotId.collectAsState()
    val showClipboardImport by viewModel.showClipboardImport.collectAsState()

    val classTimeMap = remember(classTimes) { classTimes.associateBy { it.sectionNumber } }
    val batchConflicts = remember(slotConflicts) {
        slotConflicts.filterValues { it.conflictType.isBatchInternal }
    }
    val scheduleConflicts = remember(slotConflicts) {
        slotConflicts.filterValues { it.conflictType == ConflictType.SCHEDULE_CONFLICT }
    }

    val haptic = rememberAppHapticFeedback()
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val immersive = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val colors = MaterialTheme.colorScheme

    var showCourseDialog by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<BatchCourseItem?>(null) }
    var timeSlotTarget by remember { mutableStateOf<TimeSlotEditorTarget?>(null) }
    var pendingDeleteCourse by remember { mutableStateOf<BatchCourseItem?>(null) }
    var pendingDeleteSlot by remember { mutableStateOf<Pair<Long, TimeSlot>?>(null) }
    var showClearDraftDialog by remember { mutableStateOf(false) }
    var showSaveConfirmDialog by remember { mutableStateOf(false) }
    var addAnimationJob by remember { mutableStateOf<Job?>(null) }

    // 退后台或离开页面时立即落盘当前草稿，确保实时保存不丢最后一次操作
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.flushDraftNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.flushDraftNow()
        }
    }

    when (val state = scheduleState) {
        is ScheduleSelectionState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }
        is ScheduleSelectionState.NeedCreate -> {
            CreateScheduleDialog(
                onConfirm = { name, startDate, weeks ->
                    viewModel.createSchedule(name, startDate, weeks)
                },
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
        is ScheduleSelectionState.Ready -> Unit
    }

    LaunchedEffect(saveState) {
        when (val state = saveState) {
            is BatchSaveState.Success -> {
                haptic.confirm()
                val msg = if (!state.createdScheduleName.isNullOrBlank()) {
                    "已新建「${state.createdScheduleName}」并保存 ${state.courseCount} 门课程（${state.recordCount} 个时段）"
                } else {
                    "成功保存 ${state.courseCount} 门课程（${state.recordCount} 个时间段）"
                }
                snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
                delay(550)
                navController.navigate(BottomNavItem.Schedule.route) {
                    popUpTo(navController.graph.startDestinationId) { inclusive = false }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            is BatchSaveState.Error -> {
                haptic.reject()
                snackbarHostState.showSnackbar(state.message, duration = SnackbarDuration.Long)
                viewModel.resetSaveState()
            }
            else -> Unit
        }
    }

    fun startAddCourseChoreography(
        courseName: String,
        teacher: String,
        defaultClassroom: String,
        credit: Float?,
        courseType: String?,
        note: String
    ) {
        val hadExisting = courseItems.isNotEmpty()
        val hadExpanded = courseItems.any { it.isExpanded }
        addAnimationJob?.cancel()
        addAnimationJob = coroutineScope.launch {
            if (hadExisting) {
                // 阶段 (a)：先前已创建的课程时间安排播放弹簧收缩动画
                viewModel.collapseAllCourses()
                // 阶段 (b)：新课程从顶部插入，LazyColumn animateItem 将下方卡片平滑向下挤压
                val newId = viewModel.addCourseCollapsed(
                    courseName = courseName,
                    teacher = teacher,
                    defaultClassroom = defaultClassroom,
                    credit = credit,
                    courseType = courseType,
                    note = note
                )
                // 阶段 (c-1)：列表平滑滚动跟随顶部插入点
                delay(50)
                listState.animateScrollToItem(index = 0)
                // 阶段 (c-2)：与收缩/挤压尾段衔接，实时自动展开新课程卡片
                delay(if (hadExpanded) 150 else 90)
                viewModel.expandCourse(newId)
            } else {
                // 添加首门课程：插入顶部并平滑自动展开，引导添加时间段
                val newId = viewModel.addCourseCollapsed(
                    courseName = courseName,
                    teacher = teacher,
                    defaultClassroom = defaultClassroom,
                    credit = credit,
                    courseType = courseType,
                    note = note
                )
                delay(60)
                viewModel.expandCourse(newId)
            }
        }
    }

    fun focusAndScrollToCourse(courseId: Long) {
        addAnimationJob?.cancel()
        viewModel.focusCourse(courseId)
        val idx = courseItems.indexOfFirst { it.id == courseId }
        if (idx >= 0) {
            coroutineScope.launch {
                listState.animateScrollToItem(idx)
            }
        }
    }

    fun requestSaveAll() {
        focusManager.clearFocus()
        // 仅校验基础完整性与批次内部冲突；与现有课表的重叠放行至弹窗，让用户选择「新建课表」或调整后合并
        val failure = viewModel.validateForSave(includeScheduleConflicts = false)
        if (failure != null) {
            haptic.reject()
            failure.targetCourseId?.let { focusAndScrollToCourse(it) }
            coroutineScope.launch {
                snackbarHostState.showSnackbar(failure.message, duration = SnackbarDuration.Short)
            }
        } else {
            haptic.click()
            showSaveConfirmDialog = true
        }
    }

    val isSaving = saveState is BatchSaveState.Saving
    val isSaveComplete = saveState is BatchSaveState.Success
    val canInteract = !isSaving && !isSaveComplete
    val totalSlotsCount = courseItems.sumOf { it.timeSlots.size }
    val expandedCourse = courseItems.firstOrNull { it.isExpanded }
    val incompleteCourses = courseItems.filter { it.timeSlots.isEmpty() }
    val shouldHighlightAddCourse = courseItems.isNotEmpty() &&
        (expandedCourse == null || expandedCourse.timeSlots.isNotEmpty())

    Scaffold(
        modifier = Modifier.imePadding(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = if (immersive || isGlass) Color.Transparent else colors.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = if (courseItems.isEmpty()) Modifier.navigationBarsPadding() else Modifier
            )
        },
        topBar = {
            GlassTopAppBar(
                title = {
                    if (courseItems.isEmpty()) {
                        Text("批量添加课程")
                    } else {
                        val shortDraftStatus = when (draftStatus) {
                            is BatchDraftStatus.Saving -> "保存中…"
                            is BatchDraftStatus.Saved -> "已保存"
                            is BatchDraftStatus.Restored -> "已恢复"
                            BatchDraftStatus.Idle -> "自动保存"
                        }
                        Column {
                            Text(
                                text = "批量添加课程",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${courseItems.size} 门 · ${totalSlotsCount} 时段 · $shortDraftStatus",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            haptic.click()
                            viewModel.flushDraftNow()
                            navController.navigateUp()
                        },
                        enabled = canInteract
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            haptic.click()
                            viewModel.openClipboardImport()
                        },
                        enabled = canInteract
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = "从剪贴板导入",
                            tint = colors.onSurfaceVariant
                        )
                    }
                    if (courseItems.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                haptic.tick()
                                showClearDraftDialog = true
                            },
                            enabled = canInteract
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "清空草稿",
                                tint = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (courseItems.isNotEmpty()) {
                BatchBottomBar(
                    courseCount = courseItems.size,
                    emphasizeAddCourse = shouldHighlightAddCourse,
                    isSaving = isSaving,
                    isSaveComplete = isSaveComplete,
                    onAddCourse = {
                        focusManager.clearFocus()
                        haptic.click()
                        editingCourse = null
                        showCourseDialog = true
                    },
                    onSaveAll = ::requestSaveAll
                )
            }
        }
    ) { paddingValues ->
        if (courseItems.isEmpty()) {
            EmptyBatchGuide(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                onAddFirstCourse = {
                    haptic.click()
                    editingCourse = null
                    showCourseDialog = true
                },
                onImportClipboard = {
                    haptic.click()
                    viewModel.openClipboardImport()
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                BatchFlowStatusStrip(
                    expandedCourse = expandedCourse,
                    incompleteCourses = incompleteCourses,
                    batchConflictCount = batchConflicts.size,
                    scheduleOverlapCount = scheduleConflicts.size,
                    onJumpToIncomplete = { targetId ->
                        haptic.click()
                        focusAndScrollToCourse(targetId)
                    }
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = courseItems,
                        key = { it.id }
                    ) { course ->
                        BatchCourseCard(
                            course = course,
                            courseColorHex = courseColorPreviewMap[course.courseName],
                            classTimeMap = classTimeMap,
                            slotConflicts = slotConflicts,
                            isJustInserted = course.id == animatingCourseId,
                            animatingSlotId = animatingSlotId,
                            haptic = haptic,
                            onToggleExpanded = {
                                addAnimationJob?.cancel()
                                viewModel.toggleCourseExpanded(course.id)
                            },
                            onEditCourse = {
                                editingCourse = course
                                showCourseDialog = true
                            },
                            onDeleteCourse = { pendingDeleteCourse = course },
                            onAddTimeSlot = {
                                timeSlotTarget = TimeSlotEditorTarget(
                                    courseId = course.id,
                                    editingSlot = null
                                )
                            },
                            onEditTimeSlot = { slot ->
                                timeSlotTarget = TimeSlotEditorTarget(
                                    courseId = course.id,
                                    editingSlot = slot
                                )
                            },
                            onDeleteTimeSlot = { slot ->
                                pendingDeleteSlot = course.id to slot
                            },
                            onCourseEntranceFinished = {
                                viewModel.clearAnimatingCourseId(course.id)
                            },
                            onSlotEntranceFinished = { slotId ->
                                viewModel.clearAnimatingSlotId(slotId)
                            },
                            modifier = Modifier.animateItem(
                                fadeInSpec = spring(stiffness = 260f),
                                placementSpec = spring(
                                    dampingRatio = 0.85f,
                                    stiffness = 190f
                                ),
                                fadeOutSpec = tween(durationMillis = 180)
                            )
                        )
                    }
                }
            }
        }
    }

    // 1. 课程基础信息轻量弹窗（新增 / 编辑）
    if (showCourseDialog) {
        val currentEditing = editingCourse
        CourseBasicInfoDialog(
            initialCourse = currentEditing,
            haptic = haptic,
            onDismiss = {
                showCourseDialog = false
                editingCourse = null
            },
            onConfirm = { name, teacher, defaultRoom, credit, courseType, note ->
                showCourseDialog = false
                editingCourse = null
                if (currentEditing == null) {
                    startAddCourseChoreography(
                        courseName = name,
                        teacher = teacher,
                        defaultClassroom = defaultRoom,
                        credit = credit,
                        courseType = courseType,
                        note = note
                    )
                } else {
                    viewModel.updateCourseBasicInfo(
                        courseId = currentEditing.id,
                        courseName = name,
                        teacher = teacher,
                        defaultClassroom = defaultRoom,
                        credit = credit,
                        courseType = courseType,
                        note = note
                    )
                }
            }
        )
    }

    // 2. 添加/编辑时间段底部半屏弹窗
    timeSlotTarget?.let { target ->
        val course = courseItems.find { it.id == target.courseId }
        if (course != null) {
            TimeSlotEditorBottomSheet(
                courseName = course.courseName,
                defaultClassroom = course.defaultClassroom,
                initialSlot = target.editingSlot,
                defaultWeeks = viewModel.defaultWeeksForNewSlot(course.id),
                totalWeeks = totalWeeks,
                maxSectionCount = maxSectionCount,
                classTimeMap = classTimeMap,
                haptic = haptic,
                onCheckConflict = { candidate ->
                    viewModel.checkTimeSlotConflictSync(
                        courseId = course.id,
                        excludeSlotId = target.editingSlot?.id,
                        candidate = candidate
                    )
                },
                onDismiss = { timeSlotTarget = null },
                onConfirm = { savedSlot ->
                    if (target.editingSlot == null) {
                        viewModel.addTimeSlot(course.id, savedSlot)
                    } else {
                        viewModel.updateTimeSlot(course.id, savedSlot)
                    }
                    timeSlotTarget = null
                }
            )
        } else {
            timeSlotTarget = null
        }
    }

    // 3. 删除课程确认弹窗
    pendingDeleteCourse?.let { course ->
        AppGlassAlertDialog(
            onDismissRequest = { pendingDeleteCourse = null },
            title = { Text("移除课程？") },
            text = {
                Text("将移除「${course.courseName.ifBlank { "未命名课程" }}」及其已添加的 ${course.timeSlots.size} 个时间段。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.reject()
                        viewModel.removeCourseItem(course.id)
                        pendingDeleteCourse = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                ) {
                    Text("移除")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteCourse = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                ) {
                    Text("取消")
                }
            }
        )
    }

    // 4. 删除时间段确认弹窗
    pendingDeleteSlot?.let { (courseId, slot) ->
        val label = "${DateUtils.getDayOfWeekName(slot.dayOfWeek)} ${CourseDisplayFormatter.formatSectionRange(slot.startSection, slot.sectionCount)}"
        AppGlassAlertDialog(
            onDismissRequest = { pendingDeleteSlot = null },
            title = { Text("移除时间段？") },
            text = { Text("将移除 $label 的上课安排。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.reject()
                        viewModel.removeTimeSlot(courseId, slot.id)
                        pendingDeleteSlot = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                ) {
                    Text("移除")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteSlot = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                ) {
                    Text("取消")
                }
            }
        )
    }

    // 5. 清空草稿确认弹窗
    if (showClearDraftDialog) {
        AppGlassAlertDialog(
            onDismissRequest = { showClearDraftDialog = false },
            title = { Text("清空当前草稿？") },
            text = { Text("将清除本页尚未保存到课表的 ${courseItems.size} 门课程记录，已保存在课表中的课程不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.reject()
                        addAnimationJob?.cancel()
                        viewModel.clearDraft()
                        showClearDraftDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error)
                ) {
                    Text("清空")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDraftDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                ) {
                    Text("取消")
                }
            }
        )
    }

    // 6. 批量保存与目标课表选择弹窗（已有课程时询问新建课表或添加到当前课表）
    if (showSaveConfirmDialog) {
        BatchSaveConfirmDialog(
            courses = courseItems,
            currentSchedule = currentSchedule,
            existingCourseCount = existingCourseCount,
            scheduleConflicts = scheduleConflicts,
            haptic = haptic,
            onLocateConflict = { courseId ->
                showSaveConfirmDialog = false
                focusAndScrollToCourse(courseId)
            },
            onDismiss = { showSaveConfirmDialog = false },
            onConfirm = { target ->
                showSaveConfirmDialog = false
                haptic.confirm()
                viewModel.saveAll(target)
            }
        )
    }

    // 7. 剪贴板导入弹窗
    if (showClipboardImport) {
        BatchClipboardImportDialog(
            clipboardManager = LocalClipboardManager.current,
            onDismiss = {
                haptic.click()
                viewModel.hideClipboardImport()
            },
            onConfirm = { text ->
                haptic.confirm()
                val result = viewModel.importFromClipboard(text)
                viewModel.hideClipboardImport()
                coroutineScope.launch {
                    if (result.importedCount > 0) {
                        delay(50)
                        listState.animateScrollToItem(0)
                    }
                    snackbarHostState.showSnackbar(result.message, duration = SnackbarDuration.Short)
                }
            }
        )
    }

    // 8. 保存进度弹窗
    (saveState as? BatchSaveState.Saving)?.let { state ->
        BatchSaveProgressDialog(message = state.message)
    }
}

@Composable
private fun EmptyBatchGuide(
    modifier: Modifier = Modifier,
    onAddFirstCourse: () -> Unit,
    onImportClipboard: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val immersive = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassPanelSurface(
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(16.dp),
                tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                tonalFallbackColor = colors.secondaryContainer
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = if (isGlass) colors.primary else colors.onSecondaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "批量添加课程",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface
            )

            Text(
                text = "逐门录入课程与上课时间段，所有更改实时保存草稿，随时退出都不丢失。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onAddFirstCourse,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("添加第一门课程", fontWeight = FontWeight.Medium)
            }

            FilledTonalButton(
                onClick = onImportClipboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.secondaryContainer.copy(alpha = if (immersive || isGlass) 0.84f else 1f),
                    contentColor = colors.onSecondaryContainer
                )
            ) {
                Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("从剪贴板导入")
            }
        }
    }
}

private enum class StatusStripTier { QUIET, SOFT_NOTICE, ERROR }

private data class StatusStripModel(
    val tier: StatusStripTier,
    val text: String,
    val actionLabel: String? = null,
    val targetCourseId: Long? = null
)

/**
 * 与全应用克制信息密度一致的状态提示条：
 * - 常规流程提示采用无底盒的轻文字行 + 细分割线；
 * - 仅在存在真实冲突/缺失时段/旧课表重叠提示时展示柔和胶囊。
 */
@Composable
private fun BatchFlowStatusStrip(
    expandedCourse: BatchCourseItem?,
    incompleteCourses: List<BatchCourseItem>,
    batchConflictCount: Int,
    scheduleOverlapCount: Int,
    onJumpToIncomplete: (Long) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val immersive = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE

    val model = when {
        batchConflictCount > 0 -> StatusStripModel(
            tier = StatusStripTier.ERROR,
            text = "检测到 $batchConflictCount 处待添加课程间冲突，请先调整"
        )
        expandedCourse != null && expandedCourse.timeSlots.isEmpty() -> StatusStripModel(
            tier = StatusStripTier.QUIET,
            text = "为「${expandedCourse.courseName}」添加至少一个上课时间段"
        )
        incompleteCourses.isNotEmpty() -> {
            val firstMissing = incompleteCourses.first()
            StatusStripModel(
                tier = StatusStripTier.SOFT_NOTICE,
                text = "还有 ${incompleteCourses.size} 门课程尚未添加时间段",
                actionLabel = "去设置",
                targetCourseId = firstMissing.id
            )
        }
        scheduleOverlapCount > 0 -> StatusStripModel(
            tier = StatusStripTier.SOFT_NOTICE,
            text = "有 $scheduleOverlapCount 个时段与当前课表重叠，保存时可选择新建课表"
        )
        expandedCourse != null -> StatusStripModel(
            tier = StatusStripTier.QUIET,
            text = "「${expandedCourse.courseName}」已设 ${expandedCourse.timeSlots.size} 个时段，可继续添加课程或保存"
        )
        else -> StatusStripModel(
            tier = StatusStripTier.QUIET,
            text = "所有课程时间段已就绪，可继续添加课程或保存到课表"
        )
    }

    AnimatedContent(
        targetState = model,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "batchStatusStrip"
    ) { strip ->
        when (strip.tier) {
            StatusStripTier.QUIET -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strip.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.outlineVariant.copy(alpha = if (isGlass) 0.28f else 0.45f)
                    )
                }
            }
            StatusStripTier.SOFT_NOTICE, StatusStripTier.ERROR -> {
                val bg = if (strip.tier == StatusStripTier.ERROR) {
                    colors.errorContainer.copy(alpha = if (isGlass) 0.82f else if (immersive) 0.92f else 1f)
                } else {
                    colors.tertiaryContainer.copy(alpha = if (isGlass) 0.82f else if (immersive) 0.92f else 1f)
                }
                val fg = if (strip.tier == StatusStripTier.ERROR) {
                    colors.onErrorContainer
                } else {
                    colors.onTertiaryContainer
                }
                val border = if (isGlass || immersive) {
                    val accent = if (strip.tier == StatusStripTier.ERROR) colors.error else colors.tertiary
                    BorderStroke(0.75.dp, accent.copy(alpha = if (isGlass) 0.35f else 0.22f))
                } else {
                    null
                }
                val icon = if (strip.tier == StatusStripTier.ERROR) {
                    Icons.Outlined.WarningAmber
                } else {
                    Icons.Outlined.Info
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .then(
                            if (strip.targetCourseId != null) {
                                Modifier.clickable { onJumpToIncomplete(strip.targetCourseId) }
                            } else Modifier
                        ),
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = border
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strip.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = fg,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        strip.actionLabel?.let { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = fg
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchBottomBar(
    courseCount: Int,
    emphasizeAddCourse: Boolean,
    isSaving: Boolean,
    isSaveComplete: Boolean,
    onAddCourse: () -> Unit,
    onSaveAll: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val addBorderColor by animateColorAsState(
        targetValue = if (emphasizeAddCourse) colors.onSurfaceVariant.copy(alpha = 0.4f) else Color.Transparent,
        animationSpec = tween(220),
        label = "batchAddBorderColor"
    )

    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RectangleShape,
        tier = GlassPanelTier.REAL_GLASS,
        role = GlassSurfaceRole.BOTTOM_NAV_BAR,
        symmetricLens = false,
        tonalFallbackColor = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            if (!isGlass) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = colors.outlineVariant.copy(alpha = 0.6f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onAddCourse,
                    enabled = !isSaving && !isSaveComplete,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = if (addBorderColor.alpha > 0.01f) BorderStroke(1.dp, addBorderColor) else null,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer
                    )
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("添加课程", fontWeight = FontWeight.Medium, maxLines = 1)
                }

                Button(
                    onClick = onSaveAll,
                    enabled = !isSaving && !isSaveComplete && courseCount > 0,
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    val label = when {
                        isSaving -> "正在保存…"
                        isSaveComplete -> "保存完成"
                        else -> "保存到课表 ($courseCount)"
                    }
                    Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BatchSaveProgressDialog(message: String) {
    AppGlassDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            CircularProgressIndicator()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "正在保存课程",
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
