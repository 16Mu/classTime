package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import kotlin.math.roundToInt

@Stable
class GridLayoutCalculator private constructor(
    val dayRange: IntRange,
    val maxSection: Int,
    val sectionsWithCourses: Set<Int>,
    val daysWithCourses: Set<Int>,
) {
    constructor(
        coursesMap: Map<Int, List<Course>>,
        classTimes: List<ClassTime>,
        showWeekend: Boolean,
        compactModeEnabled: Boolean,
        weekNumber: Int
    ) : this(
        dayRange = if (showWeekend) 1..7 else 1..5,
        maxSection = computeMaxSection(coursesMap, classTimes),
        sectionsWithCourses = computeSectionsWithCourses(coursesMap, weekNumber),
        daysWithCourses = computeDaysWithCourses(coursesMap, showWeekend, weekNumber),
    )

    internal companion object {
        fun fromPrecomputed(
            showWeekend: Boolean,
            maxSection: Int,
            sectionsWithCourses: Set<Int>,
            daysWithCourses: Set<Int>,
        ): GridLayoutCalculator = GridLayoutCalculator(
            dayRange = if (showWeekend) 1..7 else 1..5,
            maxSection = maxSection,
            sectionsWithCourses = sectionsWithCourses,
            daysWithCourses = daysWithCourses,
        )

        private fun computeMaxSection(
            coursesMap: Map<Int, List<Course>>,
            classTimes: List<ClassTime>,
        ): Int {
            var maxCourseSection = 0
            for (list in coursesMap.values) {
                for (c in list) {
                    val end = c.startSection + c.sectionCount - 1
                    if (end > maxCourseSection) maxCourseSection = end
                }
            }
            var configuredSections = 0
            for (ct in classTimes) {
                if (ct.sectionNumber > configuredSections) configuredSections = ct.sectionNumber
            }
            return maxOf(configuredSections, maxCourseSection)
        }

        private fun computeSectionsWithCourses(
            coursesMap: Map<Int, List<Course>>,
            weekNumber: Int,
        ): Set<Int> {
            val sections = HashSet<Int>(12)
            for (list in coursesMap.values) {
                for (course in list) {
                    if (weekNumber in course.weeks) {
                        for (section in course.startSection until course.startSection + course.sectionCount) {
                            sections.add(section)
                        }
                    }
                }
            }
            return sections
        }

        private fun computeDaysWithCourses(
            coursesMap: Map<Int, List<Course>>,
            showWeekend: Boolean,
            weekNumber: Int,
        ): Set<Int> {
            val range = if (showWeekend) 1..7 else 1..5
            val days = HashSet<Int>(7)
            for (dayOfWeek in range) {
                val list = coursesMap[dayOfWeek] ?: continue
                if (list.any { weekNumber in it.weeks }) days.add(dayOfWeek)
            }
            return days
        }
    }

    val compactSectionHeight: Dp = 18.dp
    val compactDayWidth: Dp = 18.dp

    /** 表头、课程、分隔线和拖动共用像素边界。左侧只扣一次节次栏，取整误差不累积。 */
    fun dayBoundariesPx(
        width: Int,
        sectionWidth: Int,
        compactWidth: Float,
        compactProgress: Float,
    ): List<Float> {
        val left = sectionWidth.coerceAtMost(width)
        val available = width - left
        val count = dayRange.count()
        val full = available.toFloat() / count
        val occupied = daysWithCourses.size
        val emptyWidth = if (occupied == 0) full else lerpFloat(full, minOf(full, compactWidth), compactProgress)
        val courseWidth = if (occupied == 0) full else (available - (count - occupied) * emptyWidth) / occupied
        var x = left.toFloat()
        return buildList(count + 1) {
            add(x)
            for (day in dayRange) {
                x += if (day in daysWithCourses) courseWidth else emptyWidth
                add(if (day == dayRange.last) width.toFloat() else x.roundToInt().toFloat())
            }
        }
    }

    fun calculateFullHeightPerSection(totalHeight: Dp): Dp {
        val sectionCount = maxSection
        return if (sectionCount > 0) totalHeight.coerceAtLeast(0.dp) / sectionCount else 0.dp
    }

    private fun compactEmptySectionHeight(totalHeight: Dp): Dp =
        minOf(compactSectionHeight, calculateFullHeightPerSection(totalHeight))

    fun calculateCompactNonEmptySectionHeight(totalHeight: Dp): Dp {
        val sectionCount = maxSection
        val sectionsWithCoursesSet = sectionsWithCourses
        val hasAnySectionWithCourse = sectionsWithCoursesSet.isNotEmpty()
        val emptySectionCount = if (hasAnySectionWithCourse) {
            (1..maxSection).count { it !in sectionsWithCoursesSet }
        } else {
            0
        }
        val nonEmptySectionCount = sectionCount - emptySectionCount

        return if (hasAnySectionWithCourse && nonEmptySectionCount > 0) {
            val remainingHeight = (totalHeight - compactEmptySectionHeight(totalHeight) * emptySectionCount).coerceAtLeast(0.dp)
            remainingHeight / nonEmptySectionCount
        } else {
            calculateFullHeightPerSection(totalHeight)
        }
    }

    fun calculateRowHeight(
        totalHeight: Dp,
        section: Int,
        hasClassThisSection: Boolean,
        compactProgress: Float
    ): Dp {
        val fullHeightPerSection = calculateFullHeightPerSection(totalHeight)
        val compactHeight = when {
            sectionsWithCourses.isEmpty() -> fullHeightPerSection
            hasClassThisSection -> calculateCompactNonEmptySectionHeight(totalHeight)
            else -> compactEmptySectionHeight(totalHeight)
        }
        return lerpDp(fullHeightPerSection, compactHeight, compactProgress)
    }

    fun calculateAllRowHeights(
        totalHeight: Dp,
        compactProgress: Float,
        adaptive: Boolean = true,
        scrollingSectionHeight: Dp = 80.dp,
    ): List<Dp> {
        val fullHeightPerSection = if (adaptive) calculateFullHeightPerSection(totalHeight) else scrollingSectionHeight
        val sectionsWithCoursesSet = sectionsWithCourses
        val compactEmptyHeight = if (adaptive) compactEmptySectionHeight(totalHeight) else compactSectionHeight
        val compactOccupiedHeight = if (adaptive) calculateCompactNonEmptySectionHeight(totalHeight) else scrollingSectionHeight
        // 所有行共用聚焦进度，任一动画中间帧的总览总高都保持为可用高度。
        return (1..maxSection).map { section ->
            val compactHeight = when {
                sectionsWithCoursesSet.isEmpty() -> fullHeightPerSection
                section in sectionsWithCoursesSet -> compactOccupiedHeight
                else -> compactEmptyHeight
            }
            lerpDp(fullHeightPerSection, compactHeight, compactProgress)
        }
    }

    private fun lerpDp(start: Dp, stop: Dp, fraction: Float): Dp {
        return start + (stop - start) * fraction
    }
}

@Composable
fun rememberGridLayoutCalculator(
    coursesMap: Map<Int, List<Course>>,
    classTimes: List<ClassTime>,
    showWeekend: Boolean,
    compactModeEnabled: Boolean,
    weekNumber: Int
): GridLayoutCalculator {
    return remember(coursesMap, classTimes, showWeekend, compactModeEnabled, weekNumber) {
        GridLayoutCalculator(
            coursesMap = coursesMap,
            classTimes = classTimes,
            showWeekend = showWeekend,
            compactModeEnabled = compactModeEnabled,
            weekNumber = weekNumber
        )
    }
}
