package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.main.MainViewModel
import com.wind.ggbond.classtime.ui.screen.main.components.grid.CourseCardCell
import kotlinx.coroutines.launch

/**
 * 周视图容器组件
 * 
 * 职责：
 * - 管理横向滑动周次切换（HorizontalPager）
 * - 处理视图模式切换动画（网格/列表）
 * - 显示"回到本周"悬浮按钮
 * - 协调课程点击、长按、空单元格点击等事件
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WeekViewContainer(
    pagerState: androidx.compose.foundation.pager.PagerState,
    currentSchedule: Schedule?,
    currentWeekNumber: Int,
    actualWeekNumber: Int,
    viewMode: Int,
    classTimes: List<ClassTime>,
    compactModeEnabled: Boolean,
    showWeekendEnabled: Boolean,
    allCourses: List<Course>,
    adjustments: List<CourseAdjustment>,
    clipboard: Pair<Course, Int>?,
    viewModel: MainViewModel,
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    isDataReady: Boolean,
    onCourseSelected: (Long) -> Unit,
    onAdjustmentRequest: (Long) -> Unit,
    isWallpaperEnabled: Boolean = false,
    courseColorMap: Map<String, String> = emptyMap(),
    displayMode: Boolean = true,
    cardStyles: TimetableCardStyles = TimetableCardStyles.Default,
    modifier: Modifier = Modifier
) {
    val gridStyle = cardStyles.forMode(com.wind.ggbond.classtime.data.model.CourseCardMode.gridMode(displayMode, compactModeEnabled))
    val haptic = LocalHapticFeedback.current
    val totalWeeks = currentSchedule?.totalWeeks ?: 20
    val drag = remember(currentSchedule?.id, viewMode) { CourseDragState() }
    val source = drag.source
    val edge = with(LocalDensity.current) { 26.dp.toPx() }
    val page = pagerState.currentPage
    val examsByWeek by viewModel.examsByWeek.collectAsState()
    val weeks by viewModel.weekCourses.collectAsState()
    val courseWidths by viewModel.courseWidths.collectAsState()
    var deletingCourse by remember(currentSchedule?.id) { mutableStateOf<Course?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val resolver by viewModel.timetable.collectAsState()
    val today = LocalTimetableNow.current.toLocalDate()
    val todayTimes = remember(resolver, today) { resolver?.times(today) ?: classTimes }
    val direction by remember(drag, edge) {
        derivedStateOf {
            val parent = drag.parent
            if (!drag.moved || parent == null || !parent.isAttached) 0 else {
                val x = drag.pointer.x - parent.positionInRoot().x
                when { x <= edge -> -1; x >= parent.size.width - edge -> 1; else -> 0 }
            }
        }
    }
    LaunchedEffect(drag, direction, source, totalWeeks) {
        if (source != null && direction != 0) {
            delay(460)
            while (drag.source != null) {
                val target = pagerState.currentPage + direction
                if (target !in 0 until totalWeeks) break
                pagerState.scrollToPage(target)
                delay(690)
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize().onGloballyPositioned { drag.parent = it }
            .then(if (viewMode != 0) Modifier else Modifier.courseDragInput(drag,
                currentWeek = { pagerState.currentPage + 1 },
                onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                onReady = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                onDrop = { from, to ->
                    if (from.week != to.week || from.course.dayOfWeek != to.day || from.course.startSection != to.startSection) {
                        coroutineScope.launch {
                            try { viewModel.moveCourseOccurrence(from, to) }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { snackbarHostState.showSnackbar(e.message ?: "无法移动课次") }
                        }
                    }
                }
            ))
    ) {
        if (viewMode == 2 && currentSchedule != null) {
            TodayCourses(actualWeekNumber, weeks[actualWeekNumber]?.get(today.dayOfWeek.value).orEmpty(),
                todayTimes, currentSchedule.startDate, courseColorMap,
                { onCourseSelected(it.id) }, { onAdjustmentRequest(it.id) }, cardStyle = cardStyles.scroll)
        } else HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = source == null && drag.actions == null,
            key = { it }
        ) { page ->
            val weekNumber = page + 1
            
            val coursesForWeek = weeks[weekNumber].orEmpty()
            val timesByDay = remember(resolver, classTimes, currentSchedule?.startDate, weekNumber) {
                val monday = currentSchedule?.let { com.wind.ggbond.classtime.util.DateUtils.getMondayOfWeek(it.startDate, weekNumber) }
                (1..7).associateWith { day ->
                    if (monday == null) classTimes else resolver?.times(monday.plusDays(day - 1L)) ?: classTimes
                }
            }
                when (viewMode) {
                    0 -> {
                        GridWeekView(
                            weekNumber = weekNumber,
                            coursesMap = coursesForWeek,
                            classTimes = classTimes,
                            timesByDay = timesByDay,
                            compactModeEnabled = compactModeEnabled,
                            showWeekend = showWeekendEnabled,
                            onCourseClick = { course ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCourseSelected(course.id)
                            },
                            onCourseLongClick = { course ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onEmptyCellClick = { dayOfWeek, section ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navController.navigate(
                                    Screen.CourseEdit.createRoute(
                                        courseId = null,
                                        dayOfWeek = dayOfWeek,
                                        startSection = section,
                                        sectionCount = 1,
                                        weekNumber = weekNumber
                                    )
                                )
                            },
                            semesterStartDate = currentSchedule?.startDate,
                            exams = examsByWeek[weekNumber].orEmpty(),
                            onExamClick = { exam ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCourseSelected(exam.courseId)
                            },
                            onSlotActionAdd = { dayOfWeek, section, weekNum ->
                                navController.navigate(
                                    Screen.CourseEdit.createRoute(
                                        courseId = null,
                                        dayOfWeek = dayOfWeek,
                                        startSection = section,
                                        sectionCount = 1,
                                        weekNumber = weekNum
                                    )
                                )
                            },
                            onSlotActionAdjust = { course ->
                                onAdjustmentRequest(course.id)
                            },
                            onSlotActionCopy = { course, weekNum ->
                                viewModel.copyCourseToClipboard(course, weekNum)
                            },
                            onSlotActionPaste = { dayOfWeek, section ->
                                coroutineScope.launch {
                                    val pasted = viewModel.pasteCourseFromClipboard(weekNumber, dayOfWeek, section)
                                    snackbarHostState.showSnackbar(if (pasted) "已粘贴课程" else "无法粘贴，请检查目标时间是否有课程冲突")
                                }
                            },
                            hasClipboard = clipboard != null,
                            currentWeekNumber = currentWeekNumber,
                            getAdjustmentInfo = { courseId, week, day, section ->
                                viewModel.isAdjustedCourse(courseId, week, day, section)
                            },
                            courseColorMap = courseColorMap,
                            isWallpaperEnabled = isWallpaperEnabled,
                            displayMode = displayMode,
                            courseDrag = drag,
                            cardStyle = gridStyle,
                            courseWidths = courseWidths,
                            onSlotActionDelete = { deletingCourse = it },
                        )
                    }
                    1 -> {
                        WeekView(
                            weekNumber = weekNumber,
                            coursesMap = coursesForWeek,
                            showWeekend = showWeekendEnabled,
                            onCourseClick = { course ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCourseSelected(course.id)
                            },
                            onCourseLongClick = { course ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAdjustmentRequest(course.id)
                            },
                            getAdjustmentInfo = { courseId, week, day, section ->
                                viewModel.isAdjustedCourse(courseId, week, day, section)
                            },
                            semesterStartDate = currentSchedule?.startDate,
                            courseColorMap = courseColorMap,
                            isWallpaperEnabled = isWallpaperEnabled,
                            classTimes = classTimes, timesByDay = timesByDay,
                            cardStyle = cardStyles.scroll,
                        )
                    }
                }
        }
        
        if (source != null) {
            CourseDragOverlay(drag, page + 1) { cardModifier ->
                CourseCardCell(
                    weekNumber = source.week,
                    course = source.course,
                    classTimes = classTimes,
                    compactModeEnabled = compactModeEnabled,
                    showWeekend = showWeekendEnabled,
                    onCourseClick = {},
                    modifier = cardModifier.clearAndSetSemantics {},
                    compactProgress = drag.compactProgress,
                    semesterStartDate = currentSchedule?.startDate,
                    adjustmentInfo = viewModel.isAdjustedCourse(source.course.id, source.week,
                        source.course.dayOfWeek, source.course.startSection),
                    courseColorMap = courseColorMap,
                    cardStyle = gridStyle
                )
            }
        }
        CourseDragActions(drag,
            onAdjust = { onAdjustmentRequest(it.id) },
            onCopy = { course, week ->
                viewModel.copyCourseToClipboard(course, week)
                coroutineScope.launch { snackbarHostState.showSnackbar("已复制课程") }
            },
            onDelete = { deletingCourse = it },
            onResize = viewModel::resizeCourseOccurrence,
            onError = { message -> coroutineScope.launch { snackbarHostState.showSnackbar(message) } },
            preview = { selected, result, cardModifier ->
                val timingChanged = result.startSection != selected.course.startSection || result.sectionCount != selected.course.sectionCount
                val date = currentSchedule?.let { com.wind.ggbond.classtime.util.DateUtils.getMondayOfWeek(it.startDate, selected.week)
                    .plusDays(selected.course.dayOfWeek - 1L) }
                val times = date?.let { resolver?.times(it) } ?: classTimes
                CourseCardCell(selected.week, selected.course.copy(startSection = result.startSection,
                    sectionCount = result.sectionCount,
                    customStartTime = if (timingChanged) null else selected.course.customStartTime,
                    customEndTime = if (timingChanged) null else selected.course.customEndTime), times, onCourseClick = {},
                    modifier = cardModifier.clearAndSetSemantics {}, semesterStartDate = currentSchedule?.startDate,
                    courseColorMap = courseColorMap, cardStyle = gridStyle)
            }, cornerRadiusDp = gridStyle.cornerRadiusDp)
        val isNotCurrentWeek = viewMode != 2 && actualWeekNumber in 1..totalWeeks && source == null && drag.actions == null && isDataReady && (pagerState.currentPage + 1) != actualWeekNumber
        AnimatedVisibility(
            visible = isNotCurrentWeek,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(actualWeekNumber - 1)
                    }
                },
                shape = RoundedCornerShape(24.dp),
                color = com.wind.ggbond.classtime.ui.theme.wallpaperActionColor(),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                contentColor = com.wind.ggbond.classtime.ui.theme.wallpaperActionContentColor(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Today, contentDescription = "回到本周", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("回到第${actualWeekNumber}周", style = MaterialTheme.typography.labelLarge, color = com.wind.ggbond.classtime.ui.theme.wallpaperActionContentColor())
                }
            }
        }
    }
    deletingCourse?.let { course ->
        AlertDialog(onDismissRequest = { if (!deleting) deletingCourse = null },
            title = { Text("删除课程") },
            text = { Text("删除「${course.courseName}」的全部周次安排及关联提醒？此操作无法撤销。") },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    coroutineScope.launch {
                        try {
                            viewModel.deleteCourseFromTimetable(course)
                            deletingCourse = null
                            snackbarHostState.showSnackbar("已删除课程")
                        } catch (error: CancellationException) { throw error }
                        catch (error: Exception) { snackbarHostState.showSnackbar(error.message ?: "无法删除课程") }
                        finally { deleting = false }
                    }
                }) { Text(if (deleting) "删除中…" else "删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !deleting, onClick = { deletingCourse = null }) { Text("取消") } })
    }
}
