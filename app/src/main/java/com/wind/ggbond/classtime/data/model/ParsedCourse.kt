package com.wind.ggbond.classtime.data.model

/**
 * 解析后的课程数据
 */
data class ParsedCourse(
    val courseName: String,
    val teacher: String = "",
    val classroom: String = "",
    val dayOfWeek: Int,
    val startSection: Int,
    val sectionCount: Int = 1,
    val weekExpression: String = "",
    val weeks: List<Int> = emptyList(),
    val credit: Float = 0f,
    val courseCode: String = "",
    val className: String = "",
    val courseNature: String = "",
    val studentCount: Int = 0,
    val selectedCount: Int = 0,
    val courseHours: String = ""
)
