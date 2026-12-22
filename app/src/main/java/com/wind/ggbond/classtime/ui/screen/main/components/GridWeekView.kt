package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import com.wind.ggbond.classtime.domain.usecase.courseTiming
import com.wind.ggbond.classtime.ui.screen.main.PrecomputedGridSlot
import com.wind.ggbond.classtime.ui.screen.main.ResolvedGridCourse
import com.wind.ggbond.classtime.ui.screen.main.WeekGridLayoutPlan
import com.wind.ggbond.classtime.ui.screen.main.WeekPageModel
import com.wind.ggbond.classtime.ui.screen.main.components.grid.CourseCardCell
import com.wind.ggbond.classtime.ui.screen.main.components.grid.GridLayoutCalculator
import com.wind.ggbond.classtime.ui.screen.main.components.grid.PreparedGridCardStyle
import com.wind.ggbond.classtime.ui.screen.main.components.grid.SectionCellAdaptive
import com.wind.ggbond.classtime.ui.screen.main.components.grid.WeekDayHeaderAdaptive
import com.wind.ggbond.classtime.ui.screen.main.components.grid.rememberGridLayoutCalculator
import com.wind.ggbond.classtime.ui.screen.main.components.grid.rememberPreparedGridCardStyle
import com.wind.ggbond.classtime.ui.theme.LocalScheduleColors
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.LocalBottomBarClearance
import com.wind.ggbond.classtime.ui.theme.wallpaperAwareBackground
import com.wind.ggbond.classtime.util.DateUtils
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private class ActiveEmptyPress(
    val leftPx: Int,
    val topPx: Int,
    val widthPx: Int,
    val heightPx: Int,
    val interactionSource: MutableInteractionSource,
)

@Composable
internal fun GridWeekView(
    weekNumber: Int,
    coursesMap: Map<Int, List<Course>>,
    classTimes: List<ClassTime>,
    compactModeEnabled: Boolean = false,
    showWeekend: Boolean = true,
    onCourseClick: (Course) -> Unit,
    onCourseLongClick: ((Course) -> Unit)? = null,
    onEmptyCellClick: ((dayOfWeek: Int, section: Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    semesterStartDate: java.time.LocalDate? = null,
    exams: List<Exam> = emptyList(),
    onExamClick: (Exam) -> Unit = {},
    onSlotActionAdd: ((dayOfWeek: Int, section: Int, weekNumber: Int) -> Unit)? = null,
    onSlotActionAdjust: ((Course) -> Unit)? = null,
    onSlotActionCopy: ((Course, Int) -> Unit)? = null,
    onSlotActionPaste: ((Int, Int) -> Unit)? = null,
    hasClipboard: Boolean = false,
    currentWeekNumber: Int = weekNumber,
    getAdjustmentInfo: ((Long, Int, Int, Int) -> CourseAdjustment?)? = null,
    courseColorMap: Map<String, String> = emptyMap(),
    isWallpaperEnabled: Boolean = false,
    displayMode: Boolean = true,
    courseDrag: CourseDragState? = null,
    timesByDay: Map<Int, List<ClassTime>> = emptyMap(),
    cardStyle: CourseCardStyle = CourseCardStyleDefaults.forMode(CourseCardMode.GRID),
    courseWidths: Map<Long, CourseCardWidth> = emptyMap(),
    onSlotActionDelete: (Course) -> Unit = {},
    preview: Boolean = false,
    precomputedPage: WeekPageModel? = null,
    preparedStyle: PreparedGridCardStyle? = null,
) {
    val effectivePreparedStyle = preparedStyle ?: rememberPreparedGridCardStyle(
        rawStyle = cardStyle,
        isWallpaperEnabled = isWallpaperEnabled,
        surfaceColor = MaterialTheme.colorScheme.surface,
        courseColorMap = courseColorMap,
    )
    val effectiveCardStyle = effectivePreparedStyle.normalizedStyle
    val sectionColumnWidth = effectiveCardStyle.sidebarDp.dp

    val dragGrid = remember(weekNumber) { CourseDragGrid() }
    DisposableEffect(courseDrag, weekNumber) {
        if (courseDrag != null) courseDrag.grids[weekNumber] = dragGrid
        onDispose { if (courseDrag?.grids?.get(weekNumber) === dragGrid) courseDrag.grids.remove(weekNumber) }
    }

    var selectedSlotForAction by remember { mutableStateOf<Triple<Int, Int, List<Course>>?>(null) }
    // 普通引用保存根节点坐标，避免水平滑动每帧写入 MutableState。
    val rootCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val layoutCalculator = if (precomputedPage != null) {
        remember(precomputedPage, showWeekend) {
            GridLayoutCalculator.fromPrecomputed(
                showWeekend = showWeekend,
                maxSection = precomputedPage.maxSection,
                sectionsWithCourses = precomputedPage.sectionsWithCourses,
                daysWithCourses = if (showWeekend) precomputedPage.daysWithCourses7 else precomputedPage.daysWithCourses5,
            )
        }
    } else {
        rememberGridLayoutCalculator(
            coursesMap = coursesMap,
            classTimes = classTimes,
            showWeekend = showWeekend,
            compactModeEnabled = compactModeEnabled,
            weekNumber = weekNumber
        )
    }

    val maxSection = layoutCalculator.maxSection
    val sectionsWithCourses = layoutCalculator.sectionsWithCourses
    val dayRange = layoutCalculator.dayRange
    val daysWithCourses = layoutCalculator.daysWithCourses
    val hasAnyCourseInWeek = daysWithCourses.isNotEmpty()

    val compactAnimatable = remember { Animatable(if (compactModeEnabled) 1f else 0f) }
    LaunchedEffect(compactModeEnabled) {
        val target = if (compactModeEnabled) 1f else 0f
        val distance = kotlin.math.abs(target - compactAnimatable.value)
        if (distance == 0f) return@LaunchedEffect
        val duration = if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            (240 * distance).toInt().coerceAtLeast(50)
        } else 0
        compactAnimatable.animateTo(
            targetValue = target,
            animationSpec = tween(durationMillis = duration, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        )
    }
    val compactProgressState = compactAnimatable.asState()

    val effectiveTimesByDay = precomputedPage?.timesByDay ?: timesByDay
    val effectiveExams = precomputedPage?.exams ?: exams
    val weekDates = precomputedPage?.weekDates ?: remember(semesterStartDate, weekNumber) {
        if (semesterStartDate != null) {
            val weekStartDate = DateUtils.getMondayOfWeek(semesterStartDate, weekNumber)
            (0..6).map { dayOffset -> weekStartDate.plusDays(dayOffset.toLong()) }
        } else {
            emptyList()
        }
    }
    val classTimeBySection = remember(classTimes) { classTimes.associateBy { it.sectionNumber } }
    val sectionTimeLabels = precomputedPage?.sectionTimeLabels ?: remember(classTimes) {
        HashMap<Int, String>(classTimes.size * 2).apply {
            for (ct in classTimes) put(ct.sectionNumber, "${ct.startTime}\n${ct.endTime}")
        }
    }

    val layoutPlan: WeekGridLayoutPlan = if (precomputedPage != null) {
        precomputedPage.layoutPlan(showWeekend)
    } else {
        remember(maxSection, showWeekend, coursesMap, effectiveExams, semesterStartDate, effectiveTimesByDay, classTimes, weekNumber) {
            val dayCount = if (showWeekend) 7 else 5
            val sortedByDay = coursesMap.mapValues { (_, list) -> list.sortedBy { it.startSection } }
            val resolvedMap = HashMap<Long, ResolvedGridCourse>(24)
            for (day in 1..dayCount) {
                val dayCourses = sortedByDay[day] ?: continue
                val dayTimes = effectiveTimesByDay[day] ?: classTimes
                for (course in dayCourses) {
                    val key = WeekPageModel.packSlot(day, course.startSection)
                    if (key !in resolvedMap) {
                        val adj = getAdjustmentInfo?.invoke(course.id, weekNumber, day, course.startSection)
                        val timing = courseTiming(course, weekNumber, semesterStartDate, dayTimes)
                        resolvedMap[key] = ResolvedGridCourse(
                            course = course,
                            timing = timing,
                            startLabel = timing.start?.toString()?.take(5),
                            adjustment = adj,
                            shouldShowThisWeek = adj != null || weekNumber in course.weeks,
                        )
                    }
                }
            }
            WeekPageModel.buildLayoutPlan(
                maxSection = maxSection,
                dayCount = dayCount,
                coursesByDay = sortedByDay,
                resolvedBySlot = resolvedMap,
                exams = effectiveExams,
            )
        }
    }

    val today = LocalTimetableNow.current.toLocalDate()
    val scheduleColors = LocalScheduleColors.current
    val sectionBackground = scheduleColors.sectionBackground
    val textSecondary = effectiveCardStyle.pageInk?.let { Color(it) } ?: scheduleColors.textSecondary
    val gridLine = scheduleColors.gridLine

    val hasNoCourseThisWeek = daysWithCourses.isEmpty() && effectiveExams.isEmpty()
    val columnDividerColor = if (isWallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val rowDividerColor = if (isWallpaperEnabled) Color.Transparent else gridLine.copy(alpha = 0.3f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("timetable-week-$weekNumber")
            .onPlaced { rootCoordsRef[0] = it }
            .then(
                if (isWallpaperEnabled) {
                    Modifier
                } else {
                    Modifier.wallpaperAwareBackground(MaterialTheme.colorScheme.background)
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (effectiveExams.isNotEmpty()) {
                ExamBanner(
                    exams = effectiveExams,
                    currentWeek = weekNumber,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    onExamClick = onExamClick
                )
            }

            Layout(modifier = Modifier.fillMaxWidth().height(effectiveCardStyle.headerDp.dp), content = {
                Box(Modifier.fillMaxSize().wallpaperAwareBackground(sectionBackground), contentAlignment = Alignment.Center) {
                    Text("节次", style = MaterialTheme.typography.labelSmall, color = textSecondary, fontSize = 10.sp)
                }
                dayRange.forEach { day ->
                    WeekDayHeaderAdaptive(
                        dayOfWeek = day,
                        date = weekDates.getOrNull(day - 1),
                        ink = effectiveCardStyle.pageInk,
                        hideDates = effectiveCardStyle.hideDates,
                        compactProgress = if (compactModeEnabled && hasAnyCourseInWeek && day !in daysWithCourses) 1f else 0f,
                        today = today,
                    )
                }
            }) { children, constraints ->
                val boundaries = layoutCalculator.dayBoundariesPx(
                    constraints.maxWidth,
                    sectionColumnWidth.roundToPx(),
                    layoutCalculator.compactDayWidth.toPx(),
                    compactProgressState.value,
                )
                val gutter = boundaries.first().toInt()
                val places = children.mapIndexed { index, child ->
                    val width = if (index == 0) gutter else (boundaries[index].toInt() - boundaries[index - 1].toInt())
                    child.measure(Constraints.fixed(width.coerceAtLeast(0), constraints.maxHeight))
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    places.forEachIndexed { index, place ->
                        place.place(if (index == 0) 0 else boundaries[index - 1].toInt(), 0)
                    }
                }
            }

            val density = LocalDensity.current
            val haptic = LocalHapticFeedback.current
            val dividerThicknessPx = with(density) { 0.5.dp.toPx() }
            // 总览始终按实际视口分配；历史样式、预览和聚焦均不能启用手动行高。
            val manualSizing = !displayMode && !compactModeEnabled
            val fixedCell = manualSizing && effectiveCardStyle.cellDp > 0f
            val timeline = manualSizing && effectiveCardStyle.timeline

            val contentSlots = layoutPlan.contentSlots
            val emptySlots = layoutPlan.emptySlots
            val dragCards = layoutPlan.dragCards

            val bottomClearance = if (preview) 0.dp else LocalBottomBarClearance.current
            val scrollModifier = if (displayMode) Modifier else Modifier.verticalScroll(rememberScrollState())
            val currentOnEmptyClick by rememberUpdatedState(onEmptyCellClick)
            val currentLayoutPlan by rememberUpdatedState(layoutPlan)
            var activeEmptyPress by remember { mutableStateOf<ActiveEmptyPress?>(null) }

            val dragActive = courseDrag != null && (courseDrag.lifted || courseDrag.resize != null)
            val liftedSource = if (dragActive && courseDrag?.lifted == true) courseDrag.source else null
            val resizingSource = if (dragActive) courseDrag?.resize?.source else null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .drawBehind {
                        if (!displayMode || bottomClearance <= 0.dp || isWallpaperEnabled) return@drawBehind
                        val rowOffsets = dragGrid.rows
                        val dayBoundaries = dragGrid.columns
                        if (rowOffsets.size < 2 || dayBoundaries.isEmpty()) return@drawBehind
                        val gridBottomY = rowOffsets.last()
                        if (gridBottomY >= size.height) return@drawBehind
                        val sectionW = dayBoundaries.first()
                        // 无壁纸总览模式：延续节次列微弱渐变与列分隔线至底部安全区，平滑衔接悬浮底栏避免突兀暗带截断
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(sectionBackground.copy(alpha = 0.65f), Color.Transparent),
                                startY = gridBottomY,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, gridBottomY),
                            size = Size(sectionW, size.height - gridBottomY),
                        )
                        if (!effectiveCardStyle.hideLines) {
                            drawLine(
                                color = rowDividerColor,
                                start = Offset(0f, gridBottomY),
                                end = Offset(size.width, gridBottomY),
                                strokeWidth = dividerThicknessPx,
                            )
                            val dividerFadeBrush = Brush.verticalGradient(
                                colors = listOf(columnDividerColor, Color.Transparent),
                                startY = gridBottomY,
                                endY = size.height,
                            )
                            drawLine(
                                brush = dividerFadeBrush,
                                start = Offset(sectionW, gridBottomY),
                                end = Offset(sectionW, size.height),
                                strokeWidth = dividerThicknessPx,
                            )
                            for (i in 1 until dayBoundaries.lastIndex) {
                                val xOffset = dayBoundaries[i]
                                drawLine(
                                    brush = dividerFadeBrush,
                                    start = Offset(xOffset, gridBottomY),
                                    end = Offset(xOffset, size.height),
                                    strokeWidth = dividerThicknessPx,
                                )
                            }
                        }
                    }
                    .then(
                        if (displayMode && bottomClearance > 0.dp) {
                            Modifier.padding(bottom = bottomClearance)
                        } else {
                            Modifier
                        }
                    )
                    .testTag("timetable-grid-viewport")
                    .then(scrollModifier)
            ) {
                Layout(
                    modifier = (if (displayMode) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                        .then(
                            if (!displayMode && bottomClearance > 0.dp) {
                                Modifier.padding(bottom = bottomClearance + 12.dp)
                            } else {
                                Modifier
                            }
                        )
                        .onPlaced { dragGrid.coordinates = it }
                        .drawBehind {
                            val rowOffsets = dragGrid.rows
                            val dayBoundaries = dragGrid.columns
                            if (effectiveCardStyle.hideLines || isWallpaperEnabled || rowOffsets.size < 2 || dayBoundaries.isEmpty()) {
                                return@drawBehind
                            }
                            val sectionW = dayBoundaries.first()
                            for (i in 1 until rowOffsets.lastIndex) {
                                val y = rowOffsets[i]
                                drawLine(
                                    color = rowDividerColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = dividerThicknessPx,
                                )
                            }
                            drawLine(
                                color = columnDividerColor,
                                start = Offset(sectionW, 0f),
                                end = Offset(sectionW, size.height),
                                strokeWidth = dividerThicknessPx,
                            )
                            for (i in 1 until dayBoundaries.lastIndex) {
                                val xOffset = dayBoundaries[i]
                                drawLine(
                                    color = columnDividerColor,
                                    start = Offset(xOffset, 0f),
                                    end = Offset(xOffset, size.height),
                                    strokeWidth = dividerThicknessPx,
                                )
                            }
                        }
                        .pointerInput(dragGrid, preview) {
                            detectTapGestures(
                                onPress = { localOffset ->
                                    val hit = resolveEmptySlotAt(dragGrid, currentLayoutPlan, localOffset)
                                        ?: return@detectTapGestures
                                    val cols = dragGrid.columns
                                    val rows = dragGrid.rows
                                    val left = cols[hit.dayIndex]
                                    val right = cols[hit.dayIndex + 1]
                                    val top = rows[hit.section - 1]
                                    val bottom = rows[hit.section]
                                    val interaction = MutableInteractionSource()
                                    val pressState = ActiveEmptyPress(
                                        leftPx = left.toInt(),
                                        topPx = top.toInt(),
                                        widthPx = (right - left).toInt().coerceAtLeast(1),
                                        heightPx = (bottom - top).toInt().coerceAtLeast(1),
                                        interactionSource = interaction,
                                    )
                                    activeEmptyPress = pressState
                                    val press = PressInteraction.Press(Offset(localOffset.x - left, localOffset.y - top))
                                    interaction.emit(press)
                                    val released = tryAwaitRelease()
                                    interaction.emit(
                                        if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press)
                                    )
                                    if (released) delay(120)
                                    if (activeEmptyPress === pressState) activeEmptyPress = null
                                },
                                onTap = { localOffset ->
                                    val hit = resolveEmptySlotAt(dragGrid, currentLayoutPlan, localOffset)
                                        ?: return@detectTapGestures
                                    currentOnEmptyClick?.invoke(hit.dayOfWeek, hit.section)
                                },
                                onLongPress = if (preview) null else { localOffset ->
                                    val hit = resolveEmptySlotAt(dragGrid, currentLayoutPlan, localOffset)
                                        ?: return@detectTapGestures
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedSlotForAction = Triple(hit.dayOfWeek, hit.section, emptyList())
                                },
                            )
                        },
                    content = {
                        (1..maxSection).forEach { section ->
                            key("section_$section") {
                                val hasClassThisSection = section in sectionsWithCourses
                                val sectionCompactProgress = if (compactModeEnabled) 1f else 0f
                                SectionCellAdaptive(
                                    section = section,
                                    classTime = classTimeBySection[section].takeUnless { effectiveCardStyle.hideTimes },
                                    ink = effectiveCardStyle.pageInk,
                                    isCompact = compactModeEnabled && !hasClassThisSection,
                                    compactProgress = if (!hasClassThisSection) sectionCompactProgress else 0f,
                                    preformattedTime = if (effectiveCardStyle.hideTimes) null else sectionTimeLabels[section],
                                    modifier = Modifier.width(sectionColumnWidth)
                                )
                            }
                        }

                        // 空格子仅保留轻量语义节点，手势与按需涟漪由网格容器单点分派，
                        // 彻底消除 44-84 个 RenderNode / onGloballyPositioned / Ripple 节点开销。
                        emptySlots.forEach { slot ->
                            key("empty_${slot.section}_${slot.dayOfWeek}") {
                                val date = weekDates.getOrNull(slot.dayIndex)
                                val isToday = date != null && date == today
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .semantics {
                                            contentDescription = "${DateUtils.getDayOfWeekName(slot.dayOfWeek)}，第${slot.section}节，空闲" +
                                                if (isToday) "，今天" else ""
                                            onClick(label = "添加课程") {
                                                currentOnEmptyClick?.invoke(slot.dayOfWeek, slot.section)
                                                true
                                            }
                                            if (!preview) {
                                                onLongClick(label = "快捷操作") {
                                                    selectedSlotForAction = Triple(slot.dayOfWeek, slot.section, emptyList())
                                                    true
                                                }
                                            }
                                        }
                                )
                            }
                        }

                        contentSlots.forEach { slot ->
                            key("slot_${slot.dayOfWeek}_${slot.section}") {
                                val resolved = slot.resolvedCourse
                                val exam = slot.exam
                                if (exam != null && resolved != null) {
                                    Box(Modifier.fillMaxSize()) {
                                        ExamCardCell(exam = exam, onExamClick = onExamClick)
                                        GridCourseCardSlot(
                                            weekNumber = weekNumber,
                                            slot = slot,
                                            resolved = resolved,
                                            effectiveTimesByDay = effectiveTimesByDay,
                                            classTimes = classTimes,
                                            compactModeEnabled = compactModeEnabled,
                                            showWeekend = showWeekend,
                                            semesterStartDate = semesterStartDate,
                                            courseColorMap = courseColorMap,
                                            effectiveCardStyle = effectiveCardStyle,
                                            preparedStyle = effectivePreparedStyle,
                                            preview = preview,
                                            courseDrag = courseDrag,
                                            dragGrid = dragGrid,
                                            liftedSource = liftedSource,
                                            resizingSource = resizingSource,
                                            onCourseClick = onCourseClick,
                                            onCourseLongClick = onCourseLongClick,
                                            onSelectSlot = { day, sec, course ->
                                                selectedSlotForAction = Triple(day, sec, listOf(course))
                                            },
                                        )
                                    }
                                } else if (resolved != null) {
                                    GridCourseCardSlot(
                                        weekNumber = weekNumber,
                                        slot = slot,
                                        resolved = resolved,
                                        effectiveTimesByDay = effectiveTimesByDay,
                                        classTimes = classTimes,
                                        compactModeEnabled = compactModeEnabled,
                                        showWeekend = showWeekend,
                                        semesterStartDate = semesterStartDate,
                                        courseColorMap = courseColorMap,
                                        effectiveCardStyle = effectiveCardStyle,
                                        preparedStyle = effectivePreparedStyle,
                                        preview = preview,
                                        courseDrag = courseDrag,
                                        dragGrid = dragGrid,
                                        liftedSource = liftedSource,
                                        resizingSource = resizingSource,
                                        onCourseClick = onCourseClick,
                                        onCourseLongClick = onCourseLongClick,
                                        onSelectSlot = { day, sec, course ->
                                            selectedSlotForAction = Triple(day, sec, listOf(course))
                                        },
                                    )
                                } else if (exam != null) {
                                    ExamCardCell(exam = exam, onExamClick = onExamClick)
                                }
                            }
                        }
                    },
                    measurePolicy = { measurables, constraints ->
                        // 动画只触发测量与摆放，课程文字和点击逻辑不再逐帧重组。
                        val compactLinearProgress = compactProgressState.value
                        val availableHeightDp = if (displayMode && constraints.hasBoundedHeight) {
                            constraints.maxHeight.toDp()
                        } else {
                            0.dp
                        }
                        val rowHeightsPx = layoutCalculator.calculateAllRowHeights(
                            totalHeight = availableHeightDp,
                            compactProgress = compactLinearProgress,
                            adaptive = displayMode,
                            scrollingSectionHeight = if (fixedCell) effectiveCardStyle.cellDp.dp else 80.dp,
                        ).map { it.toPx() }.toMutableList()
                        if (timeline) {
                            val hour = (effectiveCardStyle.cellDp.takeIf { it > 0 } ?: 70f).dp.toPx()
                            val starts = (1..maxSection).map { classTimeBySection[it]?.startTime?.toSecondOfDay() }
                            rowHeightsPx.indices.forEach { i ->
                                val from = starts[i]
                                val to = starts.getOrNull(i + 1) ?: classTimeBySection[i + 1]?.endTime?.toSecondOfDay()
                                if (from != null && to != null && to > from) rowHeightsPx[i] = hour * (to - from) / 3600f
                            }
                        }
                        val dayBoundaries = layoutCalculator.dayBoundariesPx(
                            constraints.maxWidth,
                            sectionColumnWidth.roundToPx(),
                            layoutCalculator.compactDayWidth.toPx(),
                            compactLinearProgress,
                        )
                        fun columnWidth(index: Int): Int = (dayBoundaries[index + 1] - dayBoundaries[index]).toInt()

                        val sectionEnd = maxSection
                        val emptyEnd = sectionEnd + emptySlots.size
                        val sectionWidthPx = dayBoundaries.first().toInt()

                        // 滚动模式按内容扩高；总览的课程文字在系统分配的跨节高度内排版。
                        if (!displayMode && !fixedCell && !timeline) {
                            for (index in contentSlots.indices) {
                                val slot = contentSlots[index]
                                val course = slot.resolvedCourse?.course ?: continue
                                val spanCount = course.sectionCount
                                if (spanCount <= 0 || slot.section !in 1..maxSection ||
                                    slot.section + spanCount - 1 > maxSection
                                ) continue

                                val width = CourseCardWidth.Full
                                val dayWidth = (columnWidth(slot.dayIndex) * width.fraction).roundToInt()
                                var currentSpanHeight = 0f
                                for (s in slot.section until slot.section + spanCount) {
                                    currentSpanHeight += rowHeightsPx.getOrElse(s - 1) { 0f }
                                }
                                val contentHeight = measurables[emptyEnd + index].minIntrinsicHeight(dayWidth)
                                val remainingHeight = (contentHeight - currentSpanHeight).coerceAtLeast(0f)
                                if (remainingHeight > 0f) {
                                    val rowShare = remainingHeight / spanCount
                                    for (s in slot.section until slot.section + spanCount) {
                                        rowHeightsPx[s - 1] += rowShare
                                    }
                                }
                            }
                        }

                        // 先确定并统一取整边界，再测量；节次、卡片、网格线和拖动坐标共用这些边界。
                        val finalRowYOffsetsPx = ArrayList<Float>(maxSection + 1)
                        var accY = 0f
                        finalRowYOffsetsPx.add(0f)
                        for (h in rowHeightsPx) {
                            accY += h
                            finalRowYOffsetsPx.add(accY.roundToInt().toFloat())
                        }
                        fun rowHeightAt(rowIndex: Int): Int =
                            (finalRowYOffsetsPx[rowIndex + 1] - finalRowYOffsetsPx[rowIndex]).toInt().coerceAtLeast(0)
                        fun spanHeight(section: Int, count: Int): Int =
                            (finalRowYOffsetsPx[(section + count - 1).coerceAtMost(maxSection)] -
                                finalRowYOffsetsPx[section - 1]).toInt().coerceAtLeast(0)

                        val sectionCellPlaceables = Array(maxSection) { index ->
                            measurables[index].measure(Constraints.fixed(sectionWidthPx, rowHeightAt(index)))
                        }
                        val emptyCellPlaceables = Array(emptySlots.size) { index ->
                            val slot = emptySlots[index]
                            measurables[sectionEnd + index].measure(
                                Constraints.fixed(columnWidth(slot.dayIndex), rowHeightAt(slot.section - 1))
                            )
                        }
                        val contentCellPlaceables = Array(contentSlots.size) { index ->
                            val slot = contentSlots[index]
                            val spanCount = slot.resolvedCourse?.course?.sectionCount ?: slot.exam?.sectionCount ?: 1
                            val width = CourseCardWidth.Full
                            val dayWidthPx = (columnWidth(slot.dayIndex) * width.fraction).roundToInt()
                            measurables[emptyEnd + index].measure(
                                Constraints.fixed(dayWidthPx, spanHeight(slot.section, spanCount))
                            )
                        }

                        val totalGridHeightPx = finalRowYOffsetsPx.last()
                        val totalGridWidthPx = dayBoundaries.last()

                        dragGrid.rows = finalRowYOffsetsPx
                        dragGrid.columns = dayBoundaries
                        dragGrid.days = dayRange.toList()
                        dragGrid.cards = dragCards
                        dragGrid.widths = emptyMap()
                        dragGrid.compactProgress = compactLinearProgress

                        layout(totalGridWidthPx.toInt(), totalGridHeightPx.toInt()) {
                            for (index in sectionCellPlaceables.indices) {
                                sectionCellPlaceables[index].place(
                                    x = 0,
                                    y = finalRowYOffsetsPx[index].toInt(),
                                )
                            }
                            for (index in emptyCellPlaceables.indices) {
                                val slot = emptySlots[index]
                                emptyCellPlaceables[index].place(
                                    x = dayBoundaries[slot.dayIndex].toInt(),
                                    y = finalRowYOffsetsPx[slot.section - 1].toInt(),
                                )
                            }
                            for (index in contentCellPlaceables.indices) {
                                val slot = contentSlots[index]
                                val width = CourseCardWidth.Full
                                val xOffset = dayBoundaries[slot.dayIndex] + columnWidth(slot.dayIndex) * width.start
                                contentCellPlaceables[index].place(
                                    x = xOffset.roundToInt(),
                                    y = finalRowYOffsetsPx[slot.section - 1].toInt(),
                                )
                            }
                        }
                    }
                )

                // 按需渲染单个空格触摸涟漪：静止和滑动期间 0 节点开销，点击/长按空格时体验与原生完全一致。
                activeEmptyPress?.let { press ->
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(press.leftPx, press.topPx) }
                            .size(
                                width = with(density) { press.widthPx.toDp() },
                                height = with(density) { press.heightPx.toDp() },
                            )
                            .indication(press.interactionSource, androidx.compose.material3.ripple())
                    )
                }
            }
        }

        if (hasNoCourseThisWeek) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 48.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                // 空课表提示使用统一真玻璃悬浮容器，并允许触摸穿透到底层空白课格（确保可点击/长按添加或粘贴课程）
                GlassPanelSurface(
                    modifier = Modifier
                        .padding(horizontal = 48.dp)
                        .padding(top = 80.dp),
                    shape = RoundedCornerShape(16.dp),
                    tier = GlassPanelTier.REAL_GLASS,
                    role = GlassSurfaceRole.FLOATING_PILL,
                    tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    passThroughTouch = true,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = if (weekNumber == currentWeekNumber) "本周暂无课程" else "第${weekNumber}周暂无课程",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                        Text(
                            text = "左右滑动切换周次",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }

        val selectedSlot = selectedSlotForAction
        if (selectedSlot != null) {
            val (dayOfWeek, section, courses) = selectedSlot
            val course = courses.firstOrNull()
            val bounds = dragGrid.rectangle(dayOfWeek, section, course?.sectionCount ?: 1)
            val rootOrigin = rootCoordsRef[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
            if (bounds != null) {
                CourseSlotActionPopup(
                    anchor = bounds.translate(-rootOrigin),
                    course = course,
                    hasClipboard = hasClipboard,
                    onAdd = { onSlotActionAdd?.invoke(dayOfWeek, section, weekNumber) },
                    onAdjust = { onSlotActionAdjust?.invoke(it) },
                    onCopy = { onSlotActionCopy?.invoke(it, weekNumber) },
                    onDelete = onSlotActionDelete,
                    onPaste = { onSlotActionPaste?.invoke(dayOfWeek, section) },
                    onDismiss = { selectedSlotForAction = null }
                )
            }
        }
    }
}

@Composable
private fun GridCourseCardSlot(
    weekNumber: Int,
    slot: PrecomputedGridSlot,
    resolved: ResolvedGridCourse,
    effectiveTimesByDay: Map<Int, List<ClassTime>>,
    classTimes: List<ClassTime>,
    compactModeEnabled: Boolean,
    showWeekend: Boolean,
    semesterStartDate: java.time.LocalDate?,
    courseColorMap: Map<String, String>,
    effectiveCardStyle: CourseCardStyle,
    preparedStyle: PreparedGridCardStyle,
    preview: Boolean,
    courseDrag: CourseDragState?,
    dragGrid: CourseDragGrid,
    liftedSource: CourseDragSource?,
    resizingSource: CourseDragSource?,
    onCourseClick: (Course) -> Unit,
    onCourseLongClick: ((Course) -> Unit)?,
    onSelectSlot: (Int, Int, Course) -> Unit,
) {
    val course = resolved.course
    val hideOriginal = (liftedSource != null && liftedSource.week == weekNumber && liftedSource.course == course) ||
        (resizingSource != null && resizingSource.week == weekNumber && resizingSource.course == course)

    val slotModifier = Modifier
        .semantics {
            if (courseDrag != null) onLongClick("课程操作") {
                dragGrid.cardRectangle(course)?.let { bounds ->
                    courseDrag.actions = CourseActionTarget(CourseDragSource(weekNumber, course, 0), bounds)
                }
                true
            }
        }
        .then(if (hideOriginal) Modifier.graphicsLayer { alpha = 0f } else Modifier)

    CourseCardCell(
        weekNumber = weekNumber,
        course = course,
        classTimes = effectiveTimesByDay[slot.dayOfWeek] ?: classTimes,
        compactModeEnabled = compactModeEnabled,
        showWeekend = showWeekend,
        onCourseClick = onCourseClick,
        onCourseLongClick = if (preview || courseDrag != null) null else { c, _, _ ->
            onCourseLongClick?.invoke(c)
            onSelectSlot(slot.dayOfWeek, course.startSection, c)
        },
        compactProgress = if (compactModeEnabled) 1f else 0f,
        semesterStartDate = semesterStartDate,
        adjustmentInfo = resolved.adjustment,
        courseColorMap = courseColorMap,
        cardStyle = effectiveCardStyle,
        preparedStyle = preparedStyle,
        precomputedTiming = resolved.timing,
        precomputedStartLabel = resolved.startLabel,
        precomputedShouldShowThisWeek = resolved.shouldShowThisWeek,
        modifier = slotModifier,
    )
}

private data class EmptySlotHit(val dayOfWeek: Int, val section: Int, val dayIndex: Int)

private fun resolveEmptySlotAt(
    dragGrid: CourseDragGrid,
    layoutPlan: WeekGridLayoutPlan,
    localOffset: Offset,
): EmptySlotHit? {
    val cols = dragGrid.columns
    val rows = dragGrid.rows
    val days = dragGrid.days
    if (cols.size < 2 || rows.size < 2 || days.isEmpty()) return null
    val colFirst = cols.first()
    val colLast = cols.last()
    val rowFirst = rows.first()
    val rowLast = rows.last()
    if (localOffset.x < colFirst || localOffset.x > colLast || localOffset.y < rowFirst || localOffset.y > rowLast) {
        return null
    }
    val x = if (localOffset.x >= colLast) (colLast - 0.01f).coerceAtLeast(colFirst) else localOffset.x
    val y = if (localOffset.y >= rowLast) (rowLast - 0.01f).coerceAtLeast(rowFirst) else localOffset.y
    val dayIndex = findBoundaryInterval(cols, x)
    val sectionIndex = findBoundaryInterval(rows, y)
    if (dayIndex !in days.indices || sectionIndex < 0) return null
    val dayOfWeek = days[dayIndex]
    val section = sectionIndex + 1
    if (!layoutPlan.isEmptySlot(dayOfWeek, section)) return null
    return EmptySlotHit(dayOfWeek, section, dayIndex)
}

private fun findBoundaryInterval(boundaries: List<Float>, position: Float): Int {
    if (boundaries.isEmpty() || position < boundaries.first() || position >= boundaries.last()) return -1
    val idx = boundaries.binarySearch(position)
    return if (idx >= 0) idx else -idx - 2
}
