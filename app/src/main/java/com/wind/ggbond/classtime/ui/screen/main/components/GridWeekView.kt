package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.ui.theme.LocalScheduleColors
import com.wind.ggbond.classtime.ui.theme.wallpaperAwareBackground
import com.wind.ggbond.classtime.ui.screen.main.components.grid.CourseCardCell
import com.wind.ggbond.classtime.ui.screen.main.components.grid.EmptyCell
import com.wind.ggbond.classtime.ui.screen.main.components.grid.SectionCellAdaptive
import com.wind.ggbond.classtime.ui.screen.main.components.grid.WeekDayHeaderAdaptive
import com.wind.ggbond.classtime.ui.screen.main.components.grid.rememberGridLayoutCalculator
import kotlin.math.roundToInt

private data class GridSlot(
    val section: Int,
    val dayOfWeek: Int,
    val dayIndex: Int,
    val course: Course? = null,
    val exam: Exam? = null,
    val isCovered: Boolean = false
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
) {
    val sectionColumnWidth = cardStyle.sidebarDp.dp
    val dragGrid = remember(weekNumber) { CourseDragGrid() }
    DisposableEffect(courseDrag, weekNumber) {
        if (courseDrag != null) courseDrag.grids[weekNumber] = dragGrid
        onDispose { if (courseDrag?.grids?.get(weekNumber) === dragGrid) courseDrag.grids.remove(weekNumber) }
    }
    var selectedSlotForAction by remember { mutableStateOf<Triple<Int, Int, List<Course>>?>(null) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    val layoutCalculator = rememberGridLayoutCalculator(
        coursesMap = coursesMap,
        classTimes = classTimes,
        showWeekend = showWeekend,
        compactModeEnabled = compactModeEnabled,
        weekNumber = weekNumber
    )

    val maxSection = layoutCalculator.maxSection
    val sectionsWithCourses = layoutCalculator.sectionsWithCourses
    val dayRange = layoutCalculator.dayRange
    val daysWithCourses = layoutCalculator.daysWithCourses
    val hasAnyCourseInWeek = daysWithCourses.isNotEmpty()
    val compactAnimatable = remember { Animatable(if (compactModeEnabled) 1f else 0f) }
    LaunchedEffect(compactModeEnabled) {
        val target = if (compactModeEnabled) 1f else 0f
        val distance = kotlin.math.abs(target - compactAnimatable.value)
        val duration = if (android.animation.ValueAnimator.areAnimatorsEnabled()) (240 * distance).toInt().coerceAtLeast(50) else 0
        compactAnimatable.animateTo(
            targetValue = target,
            animationSpec = tween(durationMillis = duration, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        )
    }
    val compactProgressState = compactAnimatable.asState()

    val sortedCoursesByDay by remember(coursesMap) {
        derivedStateOf {
            coursesMap.mapValues { entry ->
                entry.value.sortedBy { it.startSection }
            }
        }
    }

    val examsByKey by remember(exams) {
        derivedStateOf {
            exams.associateBy { it.dayOfWeek to it.startSection }
        }
    }

    val today = java.time.LocalDate.now()

    val scheduleColors = LocalScheduleColors.current
    val sectionBackground = scheduleColors.sectionBackground
    val textSecondary = cardStyle.pageInk?.let { androidx.compose.ui.graphics.Color(it) } ?: scheduleColors.textSecondary
    val gridLine = scheduleColors.gridLine

    val weekDates = remember(semesterStartDate, weekNumber) {
        if (semesterStartDate != null) {
            val weekStartDate = com.wind.ggbond.classtime.util.DateUtils.getMondayOfWeek(semesterStartDate, weekNumber)
            (0..6).map { dayOffset ->
                weekStartDate.plusDays(dayOffset.toLong())
            }
        } else {
            emptyList()
        }
    }

    val hasNoCourseThisWeek = daysWithCourses.isEmpty() && exams.isEmpty()
    val columnDividerColor = if (isWallpaperEnabled) Color.Transparent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val rowDividerColor = if (isWallpaperEnabled) Color.Transparent else gridLine.copy(alpha = 0.3f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("timetable-week-$weekNumber")
            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
            .then(
                if (isWallpaperEnabled) {
                    Modifier
                } else {
                    Modifier.wallpaperAwareBackground(MaterialTheme.colorScheme.background)
                }
            )
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        if (exams.isNotEmpty()) {
            ExamBanner(
                exams = exams,
                currentWeek = weekNumber,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                onExamClick = onExamClick
            )
        }

        Layout(modifier = Modifier.fillMaxWidth().height(cardStyle.headerDp.dp), content = {
            Box(Modifier.fillMaxSize().wallpaperAwareBackground(sectionBackground), contentAlignment = Alignment.Center) {
                Text("节次", style = MaterialTheme.typography.labelSmall, color = textSecondary, fontSize = 10.sp)
            }
            dayRange.forEach { day ->
                WeekDayHeaderAdaptive(day, weekDates.getOrNull(day - 1), ink = cardStyle.pageInk, hideDates = cardStyle.hideDates,
                    compactProgress = if (compactModeEnabled && hasAnyCourseInWeek && day !in daysWithCourses) 1f else 0f)
            }
        }) { children, constraints ->
            val boundaries = layoutCalculator.dayBoundariesPx(constraints.maxWidth, sectionColumnWidth.roundToPx(),
                layoutCalculator.compactDayWidth.toPx(), compactProgressState.value).map { it.toInt() }
            val gutter = boundaries.first()
            val places = children.mapIndexed { index, child ->
                val width = if (index == 0) gutter else boundaries[index] - boundaries[index - 1]
                child.measure(Constraints.fixed(width.coerceAtLeast(0), constraints.maxHeight))
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                places.forEachIndexed { index, place -> place.place(if (index == 0) 0 else boundaries[index - 1], 0) }
            }
        }

        val gridScrollState = rememberScrollState()
        val density = LocalDensity.current

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // 总览始终按实际视口分配；历史样式、预览和聚焦均不能启用手动行高。
            val manualSizing = !displayMode && !compactModeEnabled
            val fixedCell = manualSizing && cardStyle.cellDp > 0f
            val timeline = manualSizing && cardStyle.timeline
            val availableHeight = maxHeight
            val slots = remember(maxSection, dayRange, sortedCoursesByDay, examsByKey) {
                val result = mutableListOf<GridSlot>()
                for (section in 1..maxSection) {
                    for ((dayIndex, dayOfWeek) in dayRange.withIndex()) {
                        val examAtSection = examsByKey[dayOfWeek to section]
                        val dayCourses = sortedCoursesByDay[dayOfWeek] ?: emptyList()
                        val courseStartingHere = dayCourses.find { it.startSection == section }
                        val isCoveredByCourse = dayCourses.any {
                            it.startSection < section && it.startSection + it.sectionCount > section
                        }
                        val isCoveredByExam = (1 until section).any { s ->
                            val ex = examsByKey[dayOfWeek to s]
                            ex != null && s + ex.sectionCount > section
                        }

                        result.add(GridSlot(
                            section = section,
                            dayOfWeek = dayOfWeek,
                            dayIndex = dayIndex,
                            course = courseStartingHere,
                            exam = examAtSection,
                            isCovered = isCoveredByCourse || isCoveredByExam
                        ))
                    }
                }
                result
            }

            val (contentSlots, emptySlots) = remember(slots) {
                slots.filterNot { it.isCovered }.partition { it.course != null || it.exam != null }
            }
            val classTimeBySection = remember(classTimes) { classTimes.associateBy { it.sectionNumber } }
            val dragCards = remember(contentSlots) { contentSlots.mapNotNull { it.course } }

            val dividerThicknessPx = with(density) { 0.5.dp.toPx() }
            val rowDivColor = rowDividerColor
            val colDivColor = columnDividerColor

            val measuredRowHeights = remember { mutableStateOf<List<Float>>(emptyList()) }
            val measuredColumns = remember { mutableStateOf<List<Float>>(emptyList()) }

            val scrollModifier = if (displayMode) Modifier else Modifier.verticalScroll(gridScrollState)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("timetable-grid-viewport")
                    .then(scrollModifier)
            ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { dragGrid.coordinates = it }
                    .drawBehind {
                        val rowH = measuredRowHeights.value
                        if (cardStyle.hideLines || rowH.isEmpty()) return@drawBehind

                        val sectionW = measuredColumns.value.firstOrNull() ?: return@drawBehind
                        var y = 0f
                        for (i in 1 until rowH.size) {
                            y += rowH[i - 1]
                            drawLine(
                                brush = SolidColor(rowDivColor),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = dividerThicknessPx
                            )
                        }

                        drawLine(
                            brush = SolidColor(colDivColor),
                            start = Offset(sectionW, 0f),
                            end = Offset(sectionW, size.height),
                            strokeWidth = dividerThicknessPx
                        )

                        val dayBoundaries = measuredColumns.value
                        for (i in 1 until dayBoundaries.lastIndex) {
                            val xOffset = dayBoundaries[i]
                            drawLine(
                                brush = SolidColor(colDivColor),
                                start = Offset(xOffset, 0f),
                                end = Offset(xOffset, size.height),
                                strokeWidth = dividerThicknessPx
                            )
                        }
                    }
            ) {
            Layout(
                content = {
                    (1..maxSection).forEach { section ->
                        key("section_$section") {
                            val hasClassThisSection = section in sectionsWithCourses
                            val sectionCompactProgress = if (compactModeEnabled) 1f else 0f
                            SectionCellAdaptive(
                                section = section,
                                classTime = classTimeBySection[section].takeUnless { cardStyle.hideTimes },
                                ink = cardStyle.pageInk,
                                isCompact = compactModeEnabled && !hasClassThisSection,
                                compactProgress = if (!hasClassThisSection) sectionCompactProgress else 0f,
                                modifier = Modifier.width(sectionColumnWidth)
                            )
                        }
                    }

                    emptySlots.forEach { slot ->
                        key("empty_${slot.section}_${slot.dayOfWeek}") {
                            val isEmptySection = compactModeEnabled && slot.section !in sectionsWithCourses
                            EmptyCell(
                                dayOfWeek = slot.dayOfWeek,
                                section = slot.section,
                                isSelected = false,
                                isCompact = isEmptySection,
                                onEmptyCellClick = { day, sec ->
                                    onEmptyCellClick?.invoke(day, sec)
                                },
                                onEmptyCellLongClick = if (preview) null else { day, sec, _, _ ->
                                    selectedSlotForAction = Triple(day, sec, emptyList())
                                },
                                date = if (weekDates.isNotEmpty() && slot.dayIndex < weekDates.size) {
                                    weekDates[slot.dayIndex]
                                } else {
                                    null
                                }
                            )
                        }
                    }

                    contentSlots.forEach { slot ->
                        // 每个 slot 只发射一个布局节点：考试与课程在容器内叠放，
                        // 保证测量、放置与 contentSlots 一一对应。
                        key("slot_${slot.dayOfWeek}_${slot.section}") {
                            Box(Modifier.fillMaxSize()) {
                                slot.exam?.let { exam ->
                                    key("exam_${exam.id}_${slot.section}") {
                                        ExamCardCell(
                                            exam = exam,
                                            onExamClick = onExamClick
                                        )
                                    }
                                }
                                slot.course?.let { course ->
                                    key("course_${course.id}_${slot.section}") {
                                        val adjustmentInfoForCourse = getAdjustmentInfo?.invoke(
                                            course.id,
                                            weekNumber,
                                            slot.dayOfWeek,
                                            course.startSection
                                        )
                                        CourseCardCell(
                                            weekNumber = weekNumber,
                                            course = course,
                                            classTimes = timesByDay[slot.dayOfWeek] ?: classTimes,
                                            compactModeEnabled = compactModeEnabled,
                                            showWeekend = showWeekend,
                                            onCourseClick = onCourseClick,
                                            onCourseLongClick = if (preview || courseDrag != null) null else { c, _, _ ->
                                                onCourseLongClick?.invoke(c)
                                                selectedSlotForAction = Triple(slot.dayOfWeek, course.startSection, listOf(c))
                                            },
                                            compactProgress = if (compactModeEnabled) 1f else 0f,
                                            semesterStartDate = semesterStartDate,
                                            adjustmentInfo = adjustmentInfoForCourse,
                                            courseColorMap = courseColorMap,
                                            cardStyle = cardStyle,
                                            modifier = Modifier.semantics {
                                                if (courseDrag != null) onLongClick("课程操作") {
                                                    dragGrid.cardRectangle(course)?.let { bounds ->
                                                        courseDrag.actions = CourseActionTarget(CourseDragSource(weekNumber, course, 0), bounds)
                                                    }
                                                    true
                                                }
                                            }.graphicsLayer {
                                                val source = courseDrag?.source
                                                val resizing = courseDrag?.resize?.source
                                                alpha = if (courseDrag?.lifted == true &&
                                                    source?.week == weekNumber && source.course == course ||
                                                    resizing?.week == weekNumber && resizing.course == course) 0f else 1f
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                measurePolicy = { measurables, constraints ->
                    // 动画只触发测量与摆放，课程文字和点击逻辑不再逐帧重组。
                    val compactLinearProgress = compactProgressState.value
                    val rowHeightsPx = layoutCalculator.calculateAllRowHeights(
                        totalHeight = availableHeight,
                        compactProgress = compactLinearProgress,
                        adaptive = displayMode,
                        scrollingSectionHeight = if (fixedCell) cardStyle.cellDp.dp else 80.dp,
                    ).map { it.toPx() }.toMutableList()
                    if (timeline) {
                        val hour = (cardStyle.cellDp.takeIf { it > 0 } ?: 70f).dp.toPx()
                        val starts = (1..maxSection).map { classTimeBySection[it]?.startTime?.toSecondOfDay() }
                        rowHeightsPx.indices.forEach { i ->
                            val from = starts[i]
                            val to = starts.getOrNull(i + 1) ?: classTimeBySection[i+1]?.endTime?.toSecondOfDay()
                            if (from != null && to != null && to > from) rowHeightsPx[i] = hour * (to - from) / 3600f
                        }
                    }
                    val dayBoundaries = layoutCalculator.dayBoundariesPx(constraints.maxWidth, sectionColumnWidth.roundToPx(),
                        layoutCalculator.compactDayWidth.toPx(), compactLinearProgress)
                    fun columnWidth(index: Int): Int = (dayBoundaries[index + 1] - dayBoundaries[index]).toInt()
                    val sectionCellMeasurables = measurables.take(maxSection)
                    val emptyCellMeasurables = measurables.drop(maxSection).take(emptySlots.size)
                    val contentCellMeasurables = measurables.drop(maxSection + emptySlots.size)

                    val sectionWidthPx = dayBoundaries.first().toInt()

                    // 滚动模式按内容扩高；总览的课程文字在系统分配的跨节高度内排版。
                    if (!displayMode && !fixedCell && !timeline) contentCellMeasurables.forEachIndexed { index, measurable ->
                        val slot = contentSlots[index]
                        if (slot.course != null) {
                            val spanCount = slot.course.sectionCount
                            if (spanCount <= 0 || slot.section !in 1..maxSection ||
                                slot.section + spanCount - 1 > maxSection
                            ) return@forEachIndexed

                            val width = CourseCardWidth.Full
                            val dayWidth = (columnWidth(slot.dayIndex) * width.fraction).roundToInt()
                            val currentSpanHeight = (slot.section until slot.section + spanCount)
                                .sumOf { rowHeightsPx.getOrElse(it - 1) { 0f }.toDouble() }
                                .toFloat()
                            val contentHeight = measurable.minIntrinsicHeight(dayWidth)
                            val remainingHeight = (contentHeight - currentSpanHeight).coerceAtLeast(0f)
                            if (remainingHeight > 0) {
                                val rowShare = remainingHeight.toFloat() / spanCount
                                for (section in slot.section until slot.section + spanCount) {
                                    rowHeightsPx[section - 1] += rowShare
                                }
                            }
                        }
                    }

                    // 先确定并统一取整边界，再测量；节次、卡片、网格线和拖动坐标共用这些边界。
                    val finalRowYOffsetsPx = rowHeightsPx.runningFold(0f, Float::plus)
                        .map { it.roundToInt().toFloat() }
                    val finalRowHeightsPx = finalRowYOffsetsPx.zipWithNext { start, end -> end - start }
                    fun spanHeight(section: Int, count: Int): Int =
                        (finalRowYOffsetsPx[(section + count - 1).coerceAtMost(maxSection)] -
                            finalRowYOffsetsPx[section - 1]).toInt()

                    val sectionCellPlaceables = sectionCellMeasurables.mapIndexed { index, measurable ->
                        measurable.measure(Constraints.fixed(sectionWidthPx, finalRowHeightsPx[index].toInt()))
                    }

                    val emptyCellPlaceables = emptyCellMeasurables.mapIndexed { index, measurable ->
                        val slot = emptySlots[index]
                        measurable.measure(Constraints.fixed(
                            columnWidth(slot.dayIndex),
                            finalRowHeightsPx[slot.section - 1].toInt(),
                        ))
                    }

                    // 按最终行高测量，确保卡片、拖拽边界与可读内容使用同一套几何数据。
                    val contentCellPlaceables = contentCellMeasurables.mapIndexed { index, measurable ->
                        val slot = contentSlots[index]
                        val spanCount = slot.course?.sectionCount ?: slot.exam?.sectionCount ?: 1
                        val width = CourseCardWidth.Full
                        val dayWidthPx = (columnWidth(slot.dayIndex) * width.fraction).roundToInt()
                        measurable.measure(Constraints.fixed(dayWidthPx, spanHeight(slot.section, spanCount)))
                    }
                    val totalGridHeightPx = finalRowYOffsetsPx.last()
                    val totalGridWidthPx = dayBoundaries.last()

                    measuredRowHeights.value = finalRowHeightsPx
                    measuredColumns.value = dayBoundaries
                    dragGrid.rows = finalRowYOffsetsPx
                    dragGrid.columns = dayBoundaries
                    dragGrid.days = dayRange.toList()
                    dragGrid.cards = dragCards
                    dragGrid.widths = emptyMap()
                    dragGrid.compactProgress = compactLinearProgress

                    layout(totalGridWidthPx.toInt(), totalGridHeightPx.toInt()) {
                        sectionCellPlaceables.forEachIndexed { index, placeable ->
                            placeable.place(
                                x = 0,
                                y = finalRowYOffsetsPx.getOrElse(index) { 0f }.toInt()
                            )
                        }

                        emptyCellPlaceables.forEachIndexed { index, placeable ->
                            val slot = emptySlots[index]
                            val xOffset = dayBoundaries[slot.dayIndex]
                            placeable.place(
                                x = xOffset.toInt(),
                                y = finalRowYOffsetsPx.getOrElse(slot.section - 1) { 0f }.toInt()
                            )
                        }

                        contentCellPlaceables.forEachIndexed { index, placeable ->
                            val slot = contentSlots[index]
                            val width = CourseCardWidth.Full
                            val xOffset = dayBoundaries[slot.dayIndex] + columnWidth(slot.dayIndex) * width.start
                            val yOffset = finalRowYOffsetsPx.getOrElse(slot.section - 1) { 0f }
                            placeable.place(
                                x = xOffset.roundToInt(),
                                y = yOffset.toInt()
                            )
                        }
                    }
                }
            )
            }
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
            // 空课表提示只是装饰；Surface 会挡住下面空白格的长按和粘贴。
            Box(
                modifier = Modifier
                    .padding(horizontal = 48.dp)
                    .padding(top = 80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .wallpaperAwareBackground(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    Text(
                        text = "左右滑动切换周次",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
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
