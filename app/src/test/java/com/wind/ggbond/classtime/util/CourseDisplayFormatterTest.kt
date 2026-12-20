package com.wind.ggbond.classtime.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class CourseDisplayFormatterTest {

    @Test
    fun `formatSectionRange handles single and multi section courses`() {
        assertEquals("第1节", CourseDisplayFormatter.formatSectionRange(1, 1))
        assertEquals("第3节", CourseDisplayFormatter.formatSectionRange(3, 0))
        assertEquals("第1–2节", CourseDisplayFormatter.formatSectionRange(1, 2))
        assertEquals("第5-7节", CourseDisplayFormatter.formatSectionRange(5, 3, dash = "-"))
    }

    @Test
    fun `formatCourseWeeks prefers canonical DP formatting from weeks over raw fallback`() {
        assertEquals(
            "2-10(双)周",
            CourseDisplayFormatter.formatCourseWeeks(
                weeks = listOf(2, 4, 6, 8, 10),
                fallbackExpression = "2,4,6,8,10周"
            )
        )
        assertEquals(
            "1-9,11-15(单),16-17,18-22(双)周",
            CourseDisplayFormatter.formatCourseWeeks(
                weeks = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 13, 15, 16, 17, 18, 20, 22),
                fallbackExpression = "旧缓存"
            )
        )
        assertEquals(
            "1-16周",
            CourseDisplayFormatter.formatCourseWeeks(emptyList(), fallbackExpression = " 1-16周 ")
        )
        assertEquals("", CourseDisplayFormatter.formatCourseWeeks(emptyList()))
    }

    @Test
    fun `formatClockRange formats HHmm and returns null when incomplete`() {
        assertEquals(
            "08:30–10:05",
            CourseDisplayFormatter.formatClockRange(LocalTime.of(8, 30), LocalTime.of(10, 5))
        )
        assertNull(CourseDisplayFormatter.formatClockRange(LocalTime.of(8, 30), null))
        assertNull(CourseDisplayFormatter.formatClockRange(null, LocalTime.of(10, 5)))
    }

    @Test
    fun `formatCredit strips trailing zero and handles non-positive values`() {
        assertEquals("", CourseDisplayFormatter.formatCredit(0f))
        assertEquals("", CourseDisplayFormatter.formatCredit(-1f))
        assertEquals("3学分", CourseDisplayFormatter.formatCredit(3.0f))
        assertEquals("3", CourseDisplayFormatter.formatCredit(3.0f, withUnit = false))
        assertEquals("2.5学分", CourseDisplayFormatter.formatCredit(2.5f))
        assertEquals("1.25", CourseDisplayFormatter.formatCredit(1.25f, withUnit = false))
    }
}
