package com.wind.ggbond.classtime.domain.usecase

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.ParsedCourse
import com.wind.ggbond.classtime.service.helper.FormatDetector
import com.wind.ggbond.classtime.service.helper.ImportParser
import com.wind.ggbond.classtime.service.helper.ImportValidator
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.CourseColorPalette
import com.wind.ggbond.classtime.util.WeekParser
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportUseCase @Inject constructor(
    private val formatDetector: FormatDetector,
    private val importParser: ImportParser,
    private val importValidator: ImportValidator
) {

    companion object {
        private const val TAG = "ImportUseCase"
    }

    data class FormatDetectionResult(
        val format: FormatDetector.DetectedFormat,
        val confidence: Float,
        val version: String?,
        val isExternalSource: Boolean
    )

    data class ParsedCourseResult(
        val courses: List<ParsedCourse>,
        val errors: List<String> = emptyList()
    )

    data class CourseConversionResult(
        val courses: List<Course>,
        val validCount: Int,
        val skippedCount: Int,
        val warnings: List<String>,
        val errors: List<String>
    )

    fun detectFormat(content: String, fileName: String? = null): FormatDetectionResult {
        val result = formatDetector.detectFormat(content, fileName)
        return FormatDetectionResult(
            format = result.format,
            confidence = result.confidence,
            version = result.version,
            isExternalSource = result.isExternalSource
        )
    }

    fun parseJsonToParsedCourses(jsonContent: String): ParsedCourseResult {
        return try {
            val root = JsonParser.parseString(jsonContent)
            val array = when {
                root.isJsonArray -> root.asJsonArray
                root.isJsonObject && root.asJsonObject.has("courses") -> root.asJsonObject.getAsJsonArray("courses")
                else -> error("课表 JSON 须为课程数组或包含 courses 的对象")
            }
            val courses = array.map { parseCourse(it.asJsonObject) }

            val normalizedCourses = courses.map { course ->
                if (course.weeks.isNotEmpty() || course.weekExpression.isBlank()) {
                    course
                } else {
                    course.copy(weeks = WeekParser.parseWeekExpression(course.weekExpression))
                }
            }

            val validCourses = normalizedCourses.filter { course ->
                course.courseName.isNotBlank() &&
                course.dayOfWeek in 1..7 &&
                course.startSection > 0 &&
                course.sectionCount > 0 &&
                course.weeks.isNotEmpty()
            }

            AppLogger.d(TAG, "JSON解析结果：总数${courses.size}，有效${validCourses.size}")
            ParsedCourseResult(courses = validCourses)
        } catch (e: Exception) {
            AppLogger.e(TAG, "JSON解析失败", e)
            ParsedCourseResult(courses = emptyList(), errors = listOf("JSON解析失败：${e.message}"))
        }
    }

    private fun parseCourse(json: JsonObject): ParsedCourse {
        fun text(name: String) = json.get(name)?.takeUnless { it.isJsonNull }?.asString.orEmpty()
        fun number(name: String, default: Int = 0) = json.get(name)?.takeUnless { it.isJsonNull }?.asInt ?: default
        return ParsedCourse(
            courseName = text("courseName"),
            teacher = text("teacher"),
            classroom = text("classroom"),
            dayOfWeek = number("dayOfWeek"),
            startSection = number("startSection"),
            sectionCount = number("sectionCount", 1),
            weekExpression = text("weekExpression"),
            weeks = json.get("weeks")?.takeUnless { it.isJsonNull }?.asJsonArray?.map { it.asInt } ?: emptyList(),
            credit = json.get("credit")?.takeUnless { it.isJsonNull }?.asFloat ?: 0f,
            courseCode = text("courseCode"),
            className = text("className"),
            courseNature = text("courseNature"),
            studentCount = number("studentCount"),
            selectedCount = number("selectedCount"),
            courseHours = text("courseHours")
        )
    }

    fun convertParsedCoursesToCourses(
        parsedCourses: List<ParsedCourse>,
        scheduleId: Long,
        existingColors: MutableList<String> = mutableListOf()
    ): CourseConversionResult {
        val courseNames = parsedCourses.map { it.courseName }.distinct()
        val colorMapping = CourseColorPalette.assignColorsForCourses(courseNames)

        val courses = parsedCourses.map { parsed ->
            val weeks = if (parsed.weeks.isNotEmpty()) {
                parsed.weeks
            } else {
                WeekParser.parseWeekExpression(parsed.weekExpression)
            }

            val color = colorMapping[parsed.courseName]
                ?: CourseColorPalette.getColorForCourse(parsed.courseName, existingColors)
                    .also { existingColors.add(it) }

            Course(
                courseName = parsed.courseName,
                teacher = parsed.teacher,
                classroom = parsed.classroom,
                dayOfWeek = parsed.dayOfWeek,
                startSection = parsed.startSection,
                sectionCount = parsed.sectionCount,
                weeks = weeks,
                weekExpression = if (parsed.weekExpression.isNotEmpty()) {
                    parsed.weekExpression
                } else {
                    WeekParser.formatWeekList(weeks)
                },
                color = color,
                scheduleId = scheduleId,
                credit = parsed.credit,
                courseCode = parsed.courseCode,
                reminderEnabled = false
            )
        }

        val validation = importValidator.validateCourses(courses)

        return CourseConversionResult(
            courses = validation.validCourses,
            validCount = validation.validCourses.size,
            skippedCount = validation.skippedCourses.size,
            warnings = validation.warnings,
            errors = validation.errors
        )
    }

    fun parseWeekExpression(expression: String): List<Int> {
        return if (expression.isNotEmpty()) {
            WeekParser.parseWeekExpression(expression)
        } else {
            emptyList()
        }
    }

    fun resolveWeeksForCourse(parsed: ParsedCourse): Pair<List<Int>, String> {
        val weeks = if (parsed.weeks.isNotEmpty()) {
            parsed.weeks
        } else if (parsed.weekExpression.isBlank()) {
            emptyList()
        } else {
            importParser.parseWeeks(parsed.weekExpression).takeIf { it.isNotEmpty() }
                ?: WeekParser.parseWeekExpression(parsed.weekExpression)
        }
        val finalWeeks = weeks
        val weekExpr = parsed.weekExpression.takeIf { it.isNotEmpty() }
            ?: if (finalWeeks.isNotEmpty()) WeekParser.formatWeekList(finalWeeks) else ""
        return Pair(finalWeeks, weekExpr)
    }
}
