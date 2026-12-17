package com.wind.ggbond.classtime.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseNameRouteTest {
    @Test
    fun courseNameArgumentsAreEncodedForNavigationUriDecoding() {
        val namesAndEncodedValues = listOf(
            "C++" to "C%2B%2B",
            "线性代数 空间" to "%E7%BA%BF%E6%80%A7%E4%BB%A3%E6%95%B0%20%E7%A9%BA%E9%97%B4",
            "百分比 50%" to "%E7%99%BE%E5%88%86%E6%AF%94%2050%25",
            "统计&概率" to "%E7%BB%9F%E8%AE%A1%26%E6%A6%82%E7%8E%87",
            "数据/结构" to "%E6%95%B0%E6%8D%AE%2F%E7%BB%93%E6%9E%84",
            "字面 %2B" to "%E5%AD%97%E9%9D%A2%20%252B",
        )

        namesAndEncodedValues.forEach { (name, encoded) ->
            assertEquals("course_edit?courseName=$encoded", Screen.CourseEdit.createRoute(courseName = name))
            assertEquals("course_color_picker/$encoded", Screen.CourseColorPicker.createRoute(name))
        }
    }

    @Test
    fun courseEditRouteKeepsExistingOptionalArgumentBehavior() {
        assertEquals("course_edit", Screen.CourseEdit.createRoute())
        assertEquals("course_edit?courseId=12", Screen.CourseEdit.createRoute(courseId = 12L))
        assertEquals(
            "course_edit?courseId=12&dayOfWeek=3&courseName=C%2B%2B",
            Screen.CourseEdit.createRoute(courseId = 12L, dayOfWeek = 3, courseName = "C++"),
        )
    }
}
