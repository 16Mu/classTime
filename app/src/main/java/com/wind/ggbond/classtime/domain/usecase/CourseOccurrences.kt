package com.wind.ggbond.classtime.domain.usecase

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment

/** 某一周实际出现的课程。调课记录保留原课次的身份。 */
object CourseOccurrences {
    data class Occurrence(val course: Course, val adjustment: CourseAdjustment? = null)

    fun inWeek(courses: List<Course>, adjustments: List<CourseAdjustment>, week: Int): List<Occurrence> {
        val byId = courses.associateBy(Course::id)
        val changes = adjustments.filter { it.originalWeekNumber == week || it.newWeekNumber == week }
        val movedOut = changes.filter { it.originalWeekNumber == week }
            .mapTo(hashSetOf()) { it.originalCourseId }
        val regular = courses.asSequence().filter { week in it.weeks && it.id !in movedOut }.map { Occurrence(it) }
        val movedIn = changes.asSequence().filter { it.newWeekNumber == week }.mapNotNull { change ->
            byId[change.originalCourseId]?.let { original ->
                Occurrence(original.copy(
                    dayOfWeek = change.newDayOfWeek,
                    startSection = change.newStartSection,
                    sectionCount = change.newSectionCount,
                    weeks = if (week in original.weeks) original.weeks else original.weeks + week,
                    classroom = change.newClassroom.ifBlank { original.classroom },
                    customStartTime = null,
                    customEndTime = null
                ), change)
            }
        }
        return (regular + movedIn).sortedWith(compareBy({ it.course.dayOfWeek }, { it.course.startSection }, { it.course.id })).toList()
    }
}
