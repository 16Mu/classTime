package com.wind.ggbond.classtime.ui.screen.main

import androidx.compose.runtime.Immutable
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.domain.usecase.CourseTiming
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import java.time.LocalDate

@Immutable
internal data class ResolvedGridCourse(
    val course: Course,
    val timing: CourseTiming,
    val startLabel: String?,
    val adjustment: CourseAdjustment?,
    val shouldShowThisWeek: Boolean,
)

@Immutable
internal data class PrecomputedGridSlot(
    val section: Int,
    val dayOfWeek: Int,
    val dayIndex: Int,
    val resolvedCourse: ResolvedGridCourse? = null,
    val exam: Exam? = null,
)

@Immutable
internal data class WeekGridLayoutPlan(
    val contentSlots: List<PrecomputedGridSlot>,
    val emptySlots: List<PrecomputedGridSlot>,
    val dragCards: List<Course>,
    val emptyLookup: BooleanArray, // size = 8 * (maxSection + 1), index = day * (maxSection + 1) + section
    val maxSection: Int,
) {
    fun isEmptySlot(dayOfWeek: Int, section: Int): Boolean {
        if (dayOfWeek !in 1..7 || section !in 1..maxSection) return false
        val idx = dayOfWeek * (maxSection + 1) + section
        return idx in emptyLookup.indices && emptyLookup[idx]
    }
}

/**
 * 在 Dispatchers.Default 上按周一次性预构建的不可变渲染模型：
 * 复用 TimetableResolver 已经解析好的课次、调课信息、起止时间与节次作息，
 * 避免水平滑动进页帧在主线程重复排序、过滤、分配 Pair 与解析作息。
 */
@Immutable
internal data class WeekPageModel(
    val weekNumber: Int,
    val weekDates: List<LocalDate>,
    val timesByDay: Map<Int, List<ClassTime>>,
    val coursesByDay: Map<Int, List<Course>>,
    val resolvedBySlot: Map<Long, ResolvedGridCourse>,
    val exams: List<Exam>,
    val sectionTimeLabels: Map<Int, String>,
    val maxSection: Int,
    val sectionsWithCourses: Set<Int>,
    val daysWithCourses7: Set<Int>,
    val daysWithCourses5: Set<Int>,
    val layoutPlan7: WeekGridLayoutPlan,
    val layoutPlan5: WeekGridLayoutPlan,
) {
    fun layoutPlan(showWeekend: Boolean): WeekGridLayoutPlan = if (showWeekend) layoutPlan7 else layoutPlan5

    companion object {
        fun packSlot(dayOfWeek: Int, section: Int): Long =
            (dayOfWeek.toLong() shl 32) or (section.toLong() and 0xFFFFFFFFL)

        fun build(
            weekNumber: Int,
            resolver: TimetableResolver,
            classTimes: List<ClassTime>,
            exams: List<Exam>,
        ): WeekPageModel {
            val resolvedWeek = resolver.weekWithTimes(weekNumber)
            val resolvedCourses = resolvedWeek.courses
            val byDay = HashMap<Int, MutableList<Course>>(7)
            val resolvedBySlot = HashMap<Long, ResolvedGridCourse>(resolvedCourses.size * 2)
            val sectionsWithCourses = HashSet<Int>(12)
            val daysWithCourses7 = HashSet<Int>(7)
            val daysWithCourses5 = HashSet<Int>(5)

            var maxCourseSection = 0
            for (rc in resolvedCourses) {
                val c = rc.course
                byDay.getOrPut(c.dayOfWeek) { ArrayList(4) }.add(c)
                val endSec = c.startSection + c.sectionCount - 1
                if (endSec > maxCourseSection) maxCourseSection = endSec
                val showThisWeek = rc.occurrence.adjustment != null || weekNumber in c.weeks
                val gridCourse = ResolvedGridCourse(
                    course = c,
                    timing = rc.timing,
                    startLabel = rc.timing.start?.toString()?.take(5),
                    adjustment = rc.occurrence.adjustment,
                    shouldShowThisWeek = showThisWeek,
                )
                val slotKey = packSlot(c.dayOfWeek, c.startSection)
                if (slotKey !in resolvedBySlot) {
                    resolvedBySlot[slotKey] = gridCourse
                }
                if (weekNumber in c.weeks) {
                    for (s in c.startSection..endSec) sectionsWithCourses.add(s)
                    if (c.dayOfWeek in 1..7) daysWithCourses7.add(c.dayOfWeek)
                    if (c.dayOfWeek in 1..5) daysWithCourses5.add(c.dayOfWeek)
                }
            }
            byDay.values.forEach { list -> list.sortBy { it.startSection } }

            var configuredMaxSection = 0
            val sectionLabels = HashMap<Int, String>(classTimes.size * 2)
            for (ct in classTimes) {
                if (ct.sectionNumber > configuredMaxSection) configuredMaxSection = ct.sectionNumber
                sectionLabels[ct.sectionNumber] = "${ct.startTime}\n${ct.endTime}"
            }
            val maxSection = maxOf(configuredMaxSection, maxCourseSection)

            val plan7 = buildLayoutPlan(
                maxSection = maxSection,
                dayCount = 7,
                coursesByDay = byDay,
                resolvedBySlot = resolvedBySlot,
                exams = exams,
            )
            val plan5 = buildLayoutPlan(
                maxSection = maxSection,
                dayCount = 5,
                coursesByDay = byDay,
                resolvedBySlot = resolvedBySlot,
                exams = exams,
            )

            return WeekPageModel(
                weekNumber = weekNumber,
                weekDates = resolvedWeek.weekDates,
                timesByDay = resolvedWeek.timesByDay,
                coursesByDay = byDay,
                resolvedBySlot = resolvedBySlot,
                exams = exams,
                sectionTimeLabels = sectionLabels,
                maxSection = maxSection,
                sectionsWithCourses = sectionsWithCourses,
                daysWithCourses7 = daysWithCourses7,
                daysWithCourses5 = daysWithCourses5,
                layoutPlan7 = plan7,
                layoutPlan5 = plan5,
            )
        }

        fun buildLayoutPlan(
            maxSection: Int,
            dayCount: Int,
            coursesByDay: Map<Int, List<Course>>,
            resolvedBySlot: Map<Long, ResolvedGridCourse>,
            exams: List<Exam>,
        ): WeekGridLayoutPlan {
            val stride = maxSection + 1
            val covered = BooleanArray(8 * stride)
            val examStartMap: Map<Long, Exam> = if (exams.isEmpty()) {
                emptyMap()
            } else {
                HashMap<Long, Exam>(exams.size * 2).also { map ->
                    for (ex in exams) {
                        val day = ex.dayOfWeek ?: continue
                        val start = ex.startSection ?: continue
                        if (day !in 1..dayCount || start !in 1..maxSection) continue
                        map[packSlot(day, start)] = ex
                        val end = (start + ex.sectionCount - 1).coerceAtMost(maxSection)
                        for (s in (start + 1)..end) {
                            covered[day * stride + s] = true
                        }
                    }
                }
            }

            for (day in 1..dayCount) {
                val list = coursesByDay[day] ?: continue
                for (c in list) {
                    val start = c.startSection
                    val end = (start + c.sectionCount - 1).coerceAtMost(maxSection)
                    for (s in (start + 1)..end) {
                        if (s in 1..maxSection) covered[day * stride + s] = true
                    }
                }
            }

            val contentSlots = ArrayList<PrecomputedGridSlot>(24)
            val emptySlots = ArrayList<PrecomputedGridSlot>(maxSection * dayCount)
            val dragCards = ArrayList<Course>(24)
            val emptyLookup = BooleanArray(8 * stride)

            for (section in 1..maxSection) {
                for (dayIndex in 0 until dayCount) {
                    val dayOfWeek = dayIndex + 1
                    if (covered[dayOfWeek * stride + section]) continue
                    val key = packSlot(dayOfWeek, section)
                    val resolvedCourse = resolvedBySlot[key]
                    val exam = examStartMap[key]
                    if (resolvedCourse != null || exam != null) {
                        contentSlots.add(
                            PrecomputedGridSlot(
                                section = section,
                                dayOfWeek = dayOfWeek,
                                dayIndex = dayIndex,
                                resolvedCourse = resolvedCourse,
                                exam = exam,
                            )
                        )
                        if (resolvedCourse != null) dragCards.add(resolvedCourse.course)
                    } else {
                        emptyLookup[dayOfWeek * stride + section] = true
                        emptySlots.add(
                            PrecomputedGridSlot(
                                section = section,
                                dayOfWeek = dayOfWeek,
                                dayIndex = dayIndex,
                            )
                        )
                    }
                }
            }

            return WeekGridLayoutPlan(
                contentSlots = contentSlots,
                emptySlots = emptySlots,
                dragCards = dragCards,
                emptyLookup = emptyLookup,
                maxSection = maxSection,
            )
        }
    }
}
