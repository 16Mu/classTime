package com.wind.ggbond.classtime.service.shiguang

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.domain.transfer.TransferCourse
import java.util.Locale

internal object ShiguangCourseMatcher {
    fun match(
        candidate: Course,
        existing: List<Course>,
        incoming: List<Course>,
        sourceCourseId: Long?,
        allowExactFallback: Boolean,
        alreadyMatchedIds: Set<Long>
    ): Course? {
        val available = existing.filterNot { it.id in alreadyMatchedIds }
        if (sourceCourseId != null) {
            return available.singleOrNull { it.id == sourceCourseId }
        }
        if (!allowExactFallback) return null
        val exactMatches = available.filter { it.sameTimeAndPlace(candidate) }
        if (exactMatches.size == 1 && incoming.count { it.sameTimeAndPlace(candidate) } == 1) {
            return exactMatches.single()
        }
        return null
    }

    fun sourceKey(course: TransferCourse, allCourses: List<TransferCourse>): String? {
        val code = course.extras?.courseCode.orEmpty().normalized()
        if (code.isNotEmpty() && allCourses.count { it.extras?.courseCode.orEmpty().normalized() == code } == 1) {
            return "code:$code"
        }
        val name = course.name.normalized()
        if (name.isEmpty()) return null
        if (allCourses.count { it.name.normalized() == name } == 1) return "name:$name"

        val identity = SourceIdentity(
            name,
            course.details?.teacher.orEmpty().normalized(),
            course.details?.type.orEmpty().normalized()
        )
        if (identity.teacher.isEmpty() && identity.type.isEmpty()) return null
        return identity.takeIf { key ->
            allCourses.count {
                SourceIdentity(it.name.normalized(), it.details?.teacher.orEmpty().normalized(), it.details?.type.orEmpty().normalized()) == key
            } == 1
        }?.let { "identity:${it.name.part()}${it.teacher.part()}${it.type.part()}" }
    }

    private fun String.part(): String = "$length:$this"

    private fun Course.sameTimeAndPlace(other: Course): Boolean =
        courseName.normalized() == other.courseName.normalized() &&
            dayOfWeek == other.dayOfWeek && startSection == other.startSection &&
            sectionCount == other.sectionCount && weeks.sorted() == other.weeks.sorted() &&
            customStartTime == other.customStartTime && customEndTime == other.customEndTime &&
            classroom.normalized() == other.classroom.normalized()

    private fun String.normalized(): String = trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

    private data class SourceIdentity(val name: String, val teacher: String, val type: String)

    private val WHITESPACE = Regex("\\s+")
}
