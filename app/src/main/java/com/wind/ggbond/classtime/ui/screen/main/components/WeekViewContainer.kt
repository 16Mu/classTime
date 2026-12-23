package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.kyant.shapes.Capsule
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.main.MainViewModel
import com.wind.ggbond.classtime.ui.screen.main.components.grid.CourseCardCell
import com.wind.ggbond.classtime.ui.screen.main.components.grid.PreparedGridCardStyle
import com.wind.ggbond.classtime.ui.screen.main.components.grid.rememberPreparedGridCardStyle
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalBottomBarClearance
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassBackdropHost
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassChromeSurface
import com.wind.ggbond.classtime.ui.theme.glass.glassScrollableContentSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ReturnToCurrentWeekCapsuleShape = Capsule()

/**
 * 周视图容器组件
 *
 * 职责：
 * - 管理横向滑动周次切换（HorizontalPager）
 * - 处理视图模式切换（网格/列表/今日）
 * - 独立叶组件显示「回到本周」悬浮按钮，避免切周导致整容器重组
 * - 协调课程点击、长按、拖拽调课与空单元格操作
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WeekViewContainer(
    pagerState: PagerState,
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
    coroutineScope: CoroutineScope,
    isDataReady: Boolean,
    onCourseSelected: (Long) -> Unit,
    onAdjustmentRequest: (Long) -> Unit,
    onScheduleQuickEditRequest: (() -> Unit)? = null,
    isWallpaperEnabled: Boolean = false,
    courseColorMap: Map<String, String> = emptyMap(),
    displayMode: Boolean = true,
    cardStyles: TimetableCardStyles = TimetableCardStyles.Default,
    modifier: Modifier = Modifier
) {
    val gridStyle = cardStyles.forMode(CourseCardMode.gridMode(displayMode, compactModeEnabled))
    val preparedGridStyle = rememberPreparedGridCardStyle(
        rawStyle = gridStyle,
        isWallpaperEnabled = isWallpaperEnabled,
        surfaceColor = MaterialTheme.colorScheme.surface,
        courseColorMap = courseColorMap,
    )
    val haptic = LocalHapticFeedback.current
    val glassMaterial = LocalGlassMaterial.current
    val backdropHost = LocalGlassBackdropHost.current
    val totalWeeks = currentSchedule?.totalWeeks ?: 20
    val parentCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val drag = remember(currentSchedule?.id, viewMode) {
        CourseDragState().also { it.parent = parentCoordsRef[0] }
    }
    val source = drag.source
    val edge = with(LocalDensity.current) { 26.dp.toPx() }
    val weekPages by viewModel.weekPages.collectAsState()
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
            if (!drag.lifted || !drag.moved || parent == null || !parent.isAttached) 0 else {
                val x = drag.pointer.x - parent.positionInRoot().x
                when {
                    x <= edge -> -1
                    x >= parent.size.width - edge -> 1
                    else -> 0
                }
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
        modifier = modifier
            .fillMaxSize()
            .onPlaced {
                parentCoordsRef[0] = it
                drag.parent = it
            }
            .then(
                if (viewMode != 0) Modifier else Modifier.courseDragInput(
                    drag,
                    currentWeek = { pagerState.currentPage + 1 },
                    onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onReady = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDrop = { from, to ->
                        if (from.week != to.week || from.course.dayOfWeek != to.day || from.course.startSection != to.startSection) {
                            coroutineScope.launch {
                                try {
                                    viewModel.moveCourseOccurrence(from, to)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    snackbarHostState.showSnackbar(e.message ?: "无法移动课次")
                                }
                            }
                        }
                    }
                )
            )
    ) {
        if (viewMode == 2 && currentSchedule != null) {
            val todayCourses = remember(resolver, today, weeks, actualWeekNumber) {
                resolver?.day(today)?.map { it.course }
                    ?: weeks[actualWeekNumber]?.get(today.dayOfWeek.value).orEmpty()
            }
            TodayCourses(
                weekNumber = actualWeekNumber,
                courses = todayCourses,
                classTimes = todayTimes,
                semesterStartDate = currentSchedule.startDate,
                courseColorMap = courseColorMap,
                onCourseClick = { onCourseSelected(it.id) },
                onCourseLongClick = { onAdjustmentRequest(it.id) },
                modifier = Modifier
                    .fillMaxSize()
                    .glassScrollableContentSource(
                        host = backdropHost,
                        material = glassMaterial,
                        enabled = true,
                    ),
                cardStyle = cardStyles.scroll,
                totalWeeks = totalWeeks,
                onEditSchedule = onScheduleQuickEditRequest,
            )
        } else HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .glassScrollableContentSource(
                    host = backdropHost,
                    material = glassMaterial,
                    enabled = true,
                ),
            beyondViewportPageCount = 0,
            userScrollEnabled = source == null && drag.actions == null,
            key = { it }
        ) { page ->
            val weekNumber = page + 1
            val pageModel = weekPages[weekNumber]
            val coursesForWeek = pageModel?.coursesByDay ?: weeks[weekNumber].orEmpty()
            val timesByDay = pageModel?.timesByDay ?: remember(resolver, classTimes, currentSchedule?.startDate, weekNumber) {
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
                        onCourseLongClick = { _ ->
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
                        exams = pageModel?.exams ?: examsByWeek[weekNumber].orEmpty(),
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
                        currentWeekNumber = actualWeekNumber,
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
                        precomputedPage = pageModel,
                        preparedStyle = preparedGridStyle,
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
                        classTimes = classTimes,
                        timesByDay = timesByDay,
                        cardStyle = cardStyles.scroll,
                    )
                }
            }
        }

        // 仅在真正按住/拖拽课程时才订阅 pagerState.currentPage 与 drag.grids，
        // 彻底避免正常左右切周滑动时触发 WeekViewContainer 重组。
        if (source != null) {
            ActiveCourseDragOverlays(
                drag = drag,
                source = source,
                pagerState = pagerState,
                direction = direction,
                totalWeeks = totalWeeks,
                classTimes = classTimes,
                compactModeEnabled = compactModeEnabled,
                showWeekendEnabled = showWeekendEnabled,
                currentSchedule = currentSchedule,
                courseColorMap = courseColorMap,
                gridStyle = gridStyle,
                preparedGridStyle = preparedGridStyle,
                viewModel = viewModel,
            )
        }

        CourseDragActions(
            drag,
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
                val date = currentSchedule?.let {
                    com.wind.ggbond.classtime.util.DateUtils.getMondayOfWeek(it.startDate, selected.week)
                        .plusDays(selected.course.dayOfWeek - 1L)
                }
                val times = date?.let { resolver?.times(it) } ?: classTimes
                CourseCardCell(
                    selected.week,
                    selected.course.copy(
                        startSection = result.startSection,
                        sectionCount = result.sectionCount,
                        customStartTime = if (timingChanged) null else selected.course.customStartTime,
                        customEndTime = if (timingChanged) null else selected.course.customEndTime
                    ),
                    times,
                    onCourseClick = {},
                    modifier = cardModifier.clearAndSetSemantics {},
                    semesterStartDate = currentSchedule?.startDate,
                    courseColorMap = courseColorMap,
                    cardStyle = gridStyle,
                    preparedStyle = preparedGridStyle,
                )
            },
            cornerRadiusDp = gridStyle.cornerRadiusDp
        )

        ReturnToCurrentWeekButton(
            pagerState = pagerState,
            actualWeekNumber = actualWeekNumber,
            totalWeeks = totalWeeks,
            viewMode = viewMode,
            drag = drag,
            isDataReady = isDataReady,
            coroutineScope = coroutineScope,
        )
    }

    deletingCourse?.let { course ->
        AppGlassAlertDialog(
            onDismissRequest = { if (!deleting) deletingCourse = null },
            title = { Text("删除课程") },
            text = { Text("删除「${course.courseName}」的全部周次安排？此操作无法撤销。") },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    coroutineScope.launch {
                        try {
                            viewModel.deleteCourseFromTimetable(course)
                            deletingCourse = null
                            snackbarHostState.showSnackbar("已删除课程")
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            snackbarHostState.showSnackbar(error.message ?: "无法删除课程")
                        } finally {
                            deleting = false
                        }
                    }
                }) { Text(if (deleting) "删除中…" else "删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !deleting, onClick = { deletingCourse = null }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.ActiveCourseDragOverlays(
    drag: CourseDragState,
    source: CourseDragSource,
    pagerState: PagerState,
    direction: Int,
    totalWeeks: Int,
    classTimes: List<ClassTime>,
    compactModeEnabled: Boolean,
    showWeekendEnabled: Boolean,
    currentSchedule: Schedule?,
    courseColorMap: Map<String, String>,
    gridStyle: CourseCardStyle,
    preparedGridStyle: PreparedGridCardStyle,
    viewModel: MainViewModel,
) {
    val page = pagerState.currentPage
    val activeWeek = page + 1
    val isGlassEnabled = LocalGlassMaterial.current != GlassMaterial.NONE
    CourseDragOverlay(drag, activeWeek) { cardModifier ->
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
            adjustmentInfo = viewModel.isAdjustedCourse(
                source.course.id,
                source.week,
                source.course.dayOfWeek,
                source.course.startSection
            ),
            courseColorMap = courseColorMap,
            cardStyle = gridStyle,
            preparedStyle = preparedGridStyle,
        )
    }

    val activeGrid = drag.grids[activeWeek]
    val dragTarget = if (drag.lifted) {
        activeGrid?.targetAt(activeWeek, drag.pointer, source.course.sectionCount, source.grabbedSection)
    } else null
    val dragConflict = if (drag.lifted && dragTarget != null) {
        activeGrid?.findConflict(source, dragTarget)
    } else null

    AnimatedVisibility(
        visible = drag.lifted,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(100)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = (gridStyle.headerDp + 8).dp, start = 12.dp, end = 12.dp)
    ) {
        val isConflict = dragConflict != null
        val bannerText = when {
            dragConflict != null -> "与「${dragConflict.courseName}」时间冲突"
            dragTarget != null -> {
                val dayText = dragDayLabel(dragTarget.day)
                val sectionText = dragSectionRangeLabel(dragTarget.startSection, source.course.sectionCount)
                if (dragTarget.week != source.week) {
                    "拖动到第${dragTarget.week}周 $dayText ${sectionText}松手 · 靠边缘换周"
                } else {
                    "拖动到$dayText ${sectionText}松手 · 靠边缘换周"
                }
            }
            else -> "拖动到目标节次松手 · 靠边缘换周"
        }
        val colors = MaterialTheme.colorScheme
        val bannerShape = if (isGlassEnabled) ReturnToCurrentWeekCapsuleShape else RoundedCornerShape(16.dp)
        val bannerContainerColor = if (isGlassEnabled) {
            if (isConflict) colors.errorContainer.copy(alpha = 0.58f) else Color.Transparent
        } else {
            if (isConflict) colors.errorContainer else colors.inverseSurface
        }
        val bannerContentColor = if (isGlassEnabled) {
            if (isConflict) colors.onErrorContainer else colors.onSurface
        } else {
            if (isConflict) colors.onErrorContainer else colors.inverseOnSurface
        }
        Surface(
            modifier = if (isGlassEnabled) {
                Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.FLOATING_PILL,
                    shape = bannerShape,
                    useDynamicContent = true,
                    symmetricLens = true,
                )
            } else {
                Modifier
            },
            shape = bannerShape,
            color = bannerContainerColor,
            contentColor = bannerContentColor,
            shadowElevation = if (isGlassEnabled) 0.dp else 4.dp,
            border = if (isConflict) BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)) else null
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isConflict) Icons.Default.Warning else Icons.Default.OpenWith,
                    contentDescription = null,
                    tint = if (isConflict) colors.error else if (isGlassEnabled) colors.primary else colors.inverseOnSurface,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelMedium,
                    color = bannerContentColor,
                    maxLines = 1
                )
            }
        }
    }

    AnimatedVisibility(
        visible = drag.lifted && direction < 0 && page > 0,
        enter = fadeIn(tween(120)) + slideInHorizontally(initialOffsetX = { -it / 2 }),
        exit = fadeOut(tween(100)),
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 8.dp)
    ) {
        val navPillShape = if (isGlassEnabled) ReturnToCurrentWeekCapsuleShape else RoundedCornerShape(16.dp)
        val navPillContentColor = if (isGlassEnabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }
        Surface(
            modifier = if (isGlassEnabled) {
                Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.FLOATING_PILL,
                    shape = navPillShape,
                    useDynamicContent = true,
                    symmetricLens = true,
                )
            } else {
                Modifier
            },
            shape = navPillShape,
            color = if (isGlassEnabled) Color.Transparent else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
            contentColor = navPillContentColor,
            shadowElevation = if (isGlassEnabled) 0.dp else 4.dp,
            border = if (isGlassEnabled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Text(
                text = "← 上一周",
                style = MaterialTheme.typography.labelMedium,
                color = navPillContentColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                maxLines = 1
            )
        }
    }

    AnimatedVisibility(
        visible = drag.lifted && direction > 0 && page < totalWeeks - 1,
        enter = fadeIn(tween(120)) + slideInHorizontally(initialOffsetX = { it / 2 }),
        exit = fadeOut(tween(100)),
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 8.dp)
    ) {
        val navPillShape = if (isGlassEnabled) ReturnToCurrentWeekCapsuleShape else RoundedCornerShape(16.dp)
        val navPillContentColor = if (isGlassEnabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }
        Surface(
            modifier = if (isGlassEnabled) {
                Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.FLOATING_PILL,
                    shape = navPillShape,
                    useDynamicContent = true,
                    symmetricLens = true,
                )
            } else {
                Modifier
            },
            shape = navPillShape,
            color = if (isGlassEnabled) Color.Transparent else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
            contentColor = navPillContentColor,
            shadowElevation = if (isGlassEnabled) 0.dp else 4.dp,
            border = if (isGlassEnabled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        ) {
            Text(
                text = "下一周 →",
                style = MaterialTheme.typography.labelMedium,
                color = navPillContentColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.ReturnToCurrentWeekButton(
    pagerState: PagerState,
    actualWeekNumber: Int,
    totalWeeks: Int,
    viewMode: Int,
    drag: CourseDragState,
    isDataReady: Boolean,
    coroutineScope: CoroutineScope,
) {
    val haptic = LocalHapticFeedback.current
    val glassMaterial = LocalGlassMaterial.current
    val bottomClearance = LocalBottomBarClearance.current
    val isGlassEnabled = glassMaterial != GlassMaterial.NONE
    val isNotCurrentWeek by remember(pagerState, actualWeekNumber, totalWeeks, viewMode, drag, isDataReady) {
        derivedStateOf {
            viewMode != 2 &&
                actualWeekNumber in 1..totalWeeks &&
                drag.source == null &&
                drag.actions == null &&
                isDataReady &&
                (pagerState.currentPage + 1) != actualWeekNumber
        }
    }
    AnimatedVisibility(
        visible = isNotCurrentWeek,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottomClearance + 12.dp)
    ) {
        val pillShape = if (isGlassEnabled) ReturnToCurrentWeekCapsuleShape else RoundedCornerShape(24.dp)
        val pillContentColor = if (isGlassEnabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                coroutineScope.launch {
                    pagerState.animateScrollToPage(actualWeekNumber - 1)
                }
            },
            modifier = if (isGlassEnabled) {
                Modifier.glassChromeSurface(
                    role = GlassSurfaceRole.FLOATING_PILL,
                    shape = pillShape,
                    useDynamicContent = true,
                    symmetricLens = true,
                )
            } else {
                Modifier
            },
            shape = pillShape,
            color = if (isGlassEnabled) Color.Transparent else MaterialTheme.colorScheme.primaryContainer,
            contentColor = pillContentColor,
            shadowElevation = if (isGlassEnabled) 0.dp else 4.dp,
            border = if (isGlassEnabled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Today,
                    contentDescription = "回到本周",
                    tint = pillContentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "回到第${actualWeekNumber}周",
                    style = MaterialTheme.typography.labelLarge,
                    color = pillContentColor
                )
            }
        }
    }
}

private fun dragDayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    7 -> "周日"
    else -> "周$dayOfWeek"
}

private fun dragSectionRangeLabel(startSection: Int, sectionCount: Int): String =
    if (sectionCount <= 1) "第${startSection}节"
    else "第${startSection}–${startSection + sectionCount - 1}节"
