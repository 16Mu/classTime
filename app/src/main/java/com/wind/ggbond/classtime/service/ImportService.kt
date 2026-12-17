package com.wind.ggbond.classtime.service

import android.content.Context
import android.net.Uri
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.usecase.ImportUseCase
import com.wind.ggbond.classtime.service.helper.FormatDetector.DetectedFormat
import com.wind.ggbond.classtime.service.helper.ImportParser
import com.wind.ggbond.classtime.service.helper.ImportValidator
import com.wind.ggbond.classtime.service.helper.VersionMigrator
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.CourseColorPalette
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ImportService"
private const val MAX_IMPORT_FILE_BYTES = 16L * 1024 * 1024

@Singleton
class ImportService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val courseRepository: CourseRepository,
    private val classTimeRepository: ClassTimeRepository,
    private val scheduleRepository: ScheduleRepository,
    private val importParser: ImportParser,
    private val versionMigrator: VersionMigrator,
    private val importValidator: ImportValidator,
    private val importUseCase: ImportUseCase
) {
    private val gson = Gson()

    data class ImportResult(
        val success: Boolean,
        val importedCount: Int = 0,
        val errorMessage: String? = null,
        val duplicateCount: Int = 0,
        val skippedCount: Int = 0,
        val warnings: List<String> = emptyList(),
        val detectedFormat: String? = null,
        val detectedVersion: String? = null,
        val isExternalSource: Boolean = false
    )

    suspend fun importFromUri(uri: Uri, scheduleId: Long): ImportResult = withContext(Dispatchers.IO) {
        try {
            val content = readFileContent(uri)
            val fileName = getFileName(uri)
            val detection = importUseCase.detectFormat(content, fileName)

            AppLogger.d(TAG, "格式检测: ${detection.format}, 版本: ${detection.version}, 外部来源: ${detection.isExternalSource}")

            when (detection.format) {
                DetectedFormat.JSON -> importFromJson(content, scheduleId, detection.version, detection.isExternalSource)
                DetectedFormat.ICS -> importFromIcs(content, scheduleId, detection.isExternalSource)
                DetectedFormat.HTML -> ImportResult(success = false, errorMessage = "HTML格式仅支持导出，不支持导入")
                DetectedFormat.UNKNOWN -> ImportResult(success = false, errorMessage = "无法识别的文件格式，请选择 JSON 或 ICS 文件")
            }.copy(detectedFormat = detection.format.name, detectedVersion = detection.version, isExternalSource = detection.isExternalSource)
        } catch (e: Exception) {
            AppLogger.e(TAG, "导入失败", e)
            ImportResult(success = false, errorMessage = "导入失败: ${e.message}")
        }
    }

    private suspend fun importFromJson(content: String, scheduleId: Long, detectedVersion: String?, isExternal: Boolean): ImportResult {
        return try {
            AppLogger.d(TAG, "开始导入JSON，scheduleId: $scheduleId, 版本: $detectedVersion, 外部: $isExternal")

            val migrationResult = versionMigrator.migrateJson(content, detectedVersion)
            if (!migrationResult.success) {
                return ImportResult(
                    success = false,
                    errorMessage = "版本迁移失败: ${migrationResult.warnings.joinToString("; ")}",
                    warnings = migrationResult.warnings
                )
            }

            val migratedContent = migrationResult.migratedData ?: content
            val courses = parseJsonCourses(migratedContent)
            if (courses.isEmpty()) {
                return ImportResult(success = false, errorMessage = "JSON文件中没有课程数据")
            }

            val validation = importValidator.validateCourses(courses)
            if (!validation.isValid) {
                return ImportResult(
                    success = false,
                    errorMessage = "数据验证失败: ${validation.errors.joinToString("; ")}",
                    warnings = validation.warnings
                )
            }

            val existingCourses = courseRepository.getAllCoursesBySchedule(scheduleId).first()

            val preparedCourses = validation.validCourses.map { prepareCourseWithDefaults(it, scheduleId) }
            val dedupResult = deduplicateAndPrepare(existingCourses, preparedCourses, checkWeeksOverlap = false)

            if (dedupResult.toInsert.isNotEmpty()) courseRepository.insertCourses(dedupResult.toInsert)

            ImportResult(
                success = true,
                importedCount = dedupResult.importedCount,
                duplicateCount = dedupResult.duplicateCount,
                skippedCount = validation.skippedCourses.size,
                warnings = validation.warnings + migrationResult.warnings +
                    migrationResult.incompatibleFields.map { "不兼容字段: $it" }
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "JSON导入失败", e)
            ImportResult(success = false, errorMessage = "JSON解析失败: ${e.message}")
        }
    }

    private suspend fun importFromIcs(content: String, scheduleId: Long, isExternal: Boolean): ImportResult {
        return try {
            AppLogger.d(TAG, "开始导入ICS文件，scheduleId: $scheduleId, 外部: $isExternal")
            val schedule = scheduleRepository.getScheduleById(scheduleId)
                ?: return ImportResult(success = false, errorMessage = "未找到课表信息，请先创建课表")

            val classTimes = classTimeRepository.getClassTimesByConfigSync(schedule.classTimeConfigName)
            val existingCourses = courseRepository.getAllCoursesBySchedule(scheduleId).first()
            val existingColors = existingCourses.map { it.color }.toMutableList()
            val parseResult = importParser.parseIcsContentResult(
                content, scheduleId, schedule.startDate, classTimes, existingColors, schedule.totalWeeks
            )
            val validation = importValidator.validateCourses(parseResult.courses)
            val skipped = parseResult.warnings + validation.skippedCourses.map { (course, reason) ->
                "已跳过“${course.courseName.take(100)}”：$reason"
            }
            if (validation.validCourses.isEmpty()) {
                return ImportResult(
                    success = false,
                    errorMessage = skipped.firstOrNull() ?: "未能从 ICS 文件中解析出本学期的课程信息",
                    skippedCount = skipped.size,
                    warnings = skipped
                )
            }

            val dedupResult = deduplicateAndPrepare(existingCourses, validation.validCourses, checkWeeksOverlap = true)

            if (dedupResult.toInsert.isNotEmpty()) courseRepository.insertCourses(dedupResult.toInsert)

            ImportResult(
                success = true,
                importedCount = dedupResult.importedCount,
                duplicateCount = dedupResult.duplicateCount,
                skippedCount = skipped.size,
                warnings = skipped + validation.warnings
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "ICS导入失败", e)
            ImportResult(success = false, errorMessage = "ICS解析失败: ${e.message}")
        }
    }

    private fun parseJsonCourses(content: String): List<Course> {
        val result = importUseCase.parseJsonToParsedCourses(content)
        return result.courses.map { parsed ->
            val (weeks, weekExpr) = importUseCase.resolveWeeksForCourse(parsed)
            Course(
                courseName = parsed.courseName,
                teacher = parsed.teacher,
                classroom = parsed.classroom,
                dayOfWeek = parsed.dayOfWeek,
                startSection = parsed.startSection,
                sectionCount = parsed.sectionCount,
                weekExpression = weekExpr,
                weeks = weeks,
                credit = parsed.credit,
                courseCode = parsed.courseCode,
                scheduleId = 0,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    private fun readFileContent(uri: Uri): String = context.contentResolver.openInputStream(uri)?.use { inputStream ->
        String(readStreamWithLimit(inputStream, MAX_IMPORT_FILE_BYTES), Charsets.UTF_8)
    } ?: throw Exception("无法打开文件")

    private fun readStreamWithLimit(inputStream: InputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val len = inputStream.read(buffer)
            if (len < 0) break
            total += len
            if (total > maxBytes) throw Exception("文件过大，最大支持 ${MAX_IMPORT_FILE_BYTES / (1024 * 1024)}MB")
            output.write(buffer, 0, len)
        }
        return output.toByteArray()
    }

    private fun getFileName(uri: Uri): String? {
        var fileName: String? = null
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) {
                    fileName = cursor.getString(nameIndex)
                }
            }
        }
        return fileName ?: uri.lastPathSegment
    }

    private data class DeduplicateResult(
        val toInsert: List<Course>,
        val importedCount: Int,
        val duplicateCount: Int
    )

    private fun deduplicateAndPrepare(
        existingCourses: List<Course>,
        validCourses: List<Course>,
        checkWeeksOverlap: Boolean = true
    ): DeduplicateResult {
        val existingColors = existingCourses.map { it.color }.toMutableList()
        var importedCount = 0
        var duplicateCount = 0
        val toInsert = mutableListOf<Course>()
        validCourses.forEach { course ->
            val matches = (existingCourses.asSequence() + toInsert.asSequence()).filter {
                it.courseName == course.courseName &&
                it.dayOfWeek == course.dayOfWeek &&
                it.startSection == course.startSection
            }
            // ICS 按课次去重。旧版若只导入了第一周，重导时仍要补上后续周次。
            val pending = if (checkWeeksOverlap) {
                val covered = matches.flatMap { it.weeks.asSequence() }.toSet()
                val weeks = course.weeks.filterNot { it in covered }
                when {
                    weeks.isEmpty() -> null
                    weeks == course.weeks -> course
                    else -> course.copy(weeks = weeks, weekExpression = importParser.formatWeekExpression(weeks))
                }
            } else course.takeUnless { matches.any() }
            if (pending == null) {
                duplicateCount++
            } else {
                val color = CourseColorPalette.getColorForCourse(course.courseName, existingColors)
                    .also { existingColors.add(it) }
                toInsert.add(pending.copy(color = color))
                importedCount++
            }
        }
        return DeduplicateResult(toInsert, importedCount, duplicateCount)
    }

    private fun prepareCourseWithDefaults(course: Course, scheduleId: Long): Course {
        val weeks = course.weeks.takeIf { it.isNotEmpty() } ?: run {
            if (course.weekExpression.isNotEmpty()) importParser.parseWeeks(course.weekExpression) else emptyList()
        }
        val weekExpr = course.weekExpression.takeIf { it.isNotEmpty() } ?: run {
            if (course.weeks.isNotEmpty()) "${course.weeks.first()}-${course.weeks.last()}周" else ""
        }
        return course.copy(
            id = 0,
            scheduleId = scheduleId,
            weeks = weeks,
            weekExpression = weekExpr,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
