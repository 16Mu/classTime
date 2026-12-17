package com.wind.ggbond.classtime.util

/** 导入和批量创建时的持久化原色；界面颜色由 WallpaperCoursePalette 统一派生。 */
object CourseColorProvider {
    suspend fun getColorForCourse(courseName: String, existingColors: List<String> = emptyList()): String =
        CourseColorPalette.getColorForCourse(courseName, existingColors)

    suspend fun assignColorsForCourses(courseNames: List<String>): Map<String, String> =
        CourseColorPalette.assignColorsForCourses(courseNames)
}
