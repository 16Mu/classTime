package com.wind.ggbond.classtime.service.shiguang

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.domain.transfer.TransferCourse
import com.wind.ggbond.classtime.domain.transfer.TransferDetails
import com.wind.ggbond.classtime.domain.transfer.TransferExtras
import com.wind.ggbond.classtime.domain.transfer.TransferSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShiguangCourseMatcherTest {
    @Test
    fun uniqueCourseCodeTracksAClassWhenItsTimeMoves() {
        val saved = course(id = 7, code = "MATH-101", day = 1, start = 1)
        val changed = course(code = "MATH-101", day = 3, start = 5)

        val result = ShiguangCourseMatcher.match(
            changed, listOf(saved), listOf(changed), saved.id,
            allowExactFallback = false, alreadyMatchedIds = emptySet()
        )

        assertEquals(saved.id, result?.id)
    }

    @Test
    fun uniqueNameAndTeacherGetsAStableBindingKey() {
        val row = transferCourse("高等数学", "老师")

        val key = ShiguangCourseMatcher.sourceKey(row, listOf(row))

        assertEquals("name:高等数学", key)
    }

    @Test
    fun exactScheduleCanBeMatchedWithoutSourceId() {
        val saved = course(id = 4, day = 1, start = 2)
        val unchanged = course(day = 1, start = 2)

        val result = ShiguangCourseMatcher.match(
            unchanged, listOf(saved), listOf(unchanged), null,
            allowExactFallback = true, alreadyMatchedIds = emptySet()
        )

        assertEquals(saved.id, result?.id)
    }

    @Test
    fun ambiguousRepeatedClassesAreNotGuessed() {
        val savedMorning = course(id = 4, day = 1, start = 1)
        val savedAfternoon = course(id = 5, day = 3, start = 5)
        val incoming = course(day = 2, start = 7)

        val result = ShiguangCourseMatcher.match(
            incoming,
            listOf(savedMorning, savedAfternoon),
            listOf(incoming),
            null,
            allowExactFallback = false,
            alreadyMatchedIds = emptySet()
        )

        assertNull(result)
    }

    private fun course(
        id: Long = 0,
        code: String = "",
        day: Int = 1,
        start: Int = 1
    ) = Course(
        id = id,
        courseName = "高等数学",
        teacher = "老师",
        courseCode = code,
        dayOfWeek = day,
        startSection = start,
        sectionCount = 2,
        weeks = (1..16).toList()
    )

    private fun transferCourse(name: String, teacher: String) = TransferCourse(
        name = name,
        weeks = (1..16).toList(),
        slot = TransferSlot(day = 1, startSection = 1, endSection = 2),
        details = TransferDetails(teacher = teacher),
        extras = TransferExtras()
    )
}
