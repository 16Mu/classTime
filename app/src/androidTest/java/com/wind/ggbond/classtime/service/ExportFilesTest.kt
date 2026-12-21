package com.wind.ggbond.classtime.service

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.service.contract.IDataExporter.ExportFormat
import com.wind.ggbond.classtime.service.contract.IDataExporter.ExportResult
import com.wind.ggbond.classtime.service.helper.ExportDirectoryManager
import com.wind.ggbond.classtime.service.helper.ExportFormatter
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import com.wind.ggbond.classtime.ui.screen.settings.ExportResultDialog
import java.io.File
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExportFilesTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 日历和课表文件真实写入下载目录且内容可读(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val published = mutableListOf<Uri>()
        val evidence = File(context.filesDir, "tools-review").apply { mkdirs() }
        val displayed = mutableStateOf<ExportResult?>(null)
        compose.setContent {
            CourseScheduleTheme {
                displayed.value?.let { result ->
                    ExportResultDialog(result, onDismiss = { displayed.value = null }, onShare = {})
                }
            }
        }
        // 导出只读取课表；若意外安排提醒，立即使测试失败。
        val reminders = Proxy.newProxyInstance(IAlarmScheduler::class.java.classLoader,
            arrayOf(IAlarmScheduler::class.java)) { _, method, _ ->
            error("导出不应调用提醒：${method.name}")
        } as IAlarmScheduler
        try {
            val start = LocalDate.of(2026, 12, 7)
            val id = db.scheduleDao().insertSchedule(Schedule(id = 800001, name = "工具导出验收",
                startDate = start, endDate = start.plusWeeks(8), totalWeeks = 8, isCurrent = true))
            db.classTimeDao().insertClassTimes(listOf(
                ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
                ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
            ))
            db.courseDao().insertCourse(Course(scheduleId = id, courseName = "导出验收课程",
                teacher = "示例教师", classroom = "教学楼 101", weeks = listOf(1, 3), dayOfWeek = 1,
                startSection = 1, sectionCount = 2, note = "导出文件验证"))
            val schedules = ScheduleRepository(db.scheduleDao())
            val store = TimetableTransferStore(context, db, reminders, BackgroundThemeManager(context))
            val service = ExportService(context, CourseRepository(context, db.courseDao()), schedules,
                ClassTimeRepository(db.classTimeDao(), schedules), ExportFormatter(), ExportDirectoryManager(context), store)

            for (format in listOf(ExportFormat.ICS, ExportFormat.JSON)) {
                val result = service.export(id, format, toDownloads = true)
                assertTrue(result.errorMessage, result.success)
                val uri = requireNotNull(result.fileUri)
                published += uri
                assertTrue("应保存到下载目录", result.filePath!!.startsWith("Download/时课/"))
                val content = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                File(evidence, "export-review.${format.name.lowercase()}").writeText(content)
                compose.runOnIdle { displayed.value = result }
                compose.onNodeWithText("导出成功").assertIsDisplayed()
                compose.onNodeWithText(result.filePath!!).assertIsDisplayed()
                val image = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
                File(evidence, "export-result-${format.name.lowercase()}.png").outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                compose.onNodeWithText("完成").performClick()
                compose.onNodeWithText("导出成功").assertDoesNotExist()
                if (format == ExportFormat.ICS) {
                    assertEquals("text/calendar", context.contentResolver.getType(uri))
                    assertTrue(content.startsWith("BEGIN:VCALENDAR"))
                    assertTrue(content.trimEnd().endsWith("END:VCALENDAR"))
                    val events = content.split("BEGIN:VEVENT").drop(1)
                    assertEquals("只导出第 1、3 周的两次课", 2, events.size)
                    assertFalse("ICS 课程导出不应包含 VALARM", content.contains("VALARM"))
                    assertFalse("ICS 课程导出不应包含 TRIGGER:", content.contains("TRIGGER:"))
                    listOf(start, start.plusWeeks(2)).forEachIndexed { index, date ->
                        fun utc(time: LocalTime) = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
                            .withZone(ZoneId.of("UTC"))
                            .format(LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant())
                        assertTrue(events[index].contains("DTSTART:${utc(LocalTime.of(8, 0))}"))
                        assertTrue(events[index].contains("DTEND:${utc(LocalTime.of(9, 40))}"))
                        assertTrue(events[index].contains("SUMMARY:导出验收课程"))
                        assertTrue(events[index].contains("LOCATION:教学楼 101"))
                    }
                } else {
                    assertEquals("application/json", context.contentResolver.getType(uri))
                    assertEquals(TimetableTransfer.CURRENT_FORMAT, JsonParser.parseString(content).asJsonObject.get("format").asString)
                    assertEquals("classtime-2", JsonParser.parseString(content).asJsonObject.get("format").asString)
                    assertFalse("JSON 导出不应包含课程级 reminderEnabled 字段", content.contains("\"reminderEnabled\""))
                    assertFalse("JSON 导出不应包含课程级 reminderMinutes 字段", content.contains("\"reminderMinutes\""))
                    val timetable = TimetableJson.decode(content)
                    assertEquals("工具导出验收", timetable.schedule?.name)
                    assertEquals("2026-12-07", timetable.schedule?.startDate)
                    assertEquals(2, timetable.classTimes.size)
                    assertEquals("09:40", timetable.classTimes.last().endTime)
                    val course = timetable.courses.single()
                    assertEquals("导出验收课程", course.name)
                    assertEquals(listOf(1, 3), course.weeks)
                    assertEquals("示例教师", course.details?.teacher)
                    assertEquals("教学楼 101", course.details?.location)
                    assertEquals("导出文件验证", course.extras?.note)
                }
            }
            val share = service.export(id, ExportFormat.JSON, toDownloads = false)
            assertTrue(share.errorMessage, share.success)
            val shareUri = requireNotNull(share.fileUri)
            assertEquals("content", shareUri.scheme)
            assertEquals("application/json", context.contentResolver.getType(shareUri))
            val shared = context.contentResolver.openInputStream(shareUri)!!.bufferedReader().use { it.readText() }
            assertEquals(TimetableJson.decode(File(evidence, "export-review.json").readText()), TimetableJson.decode(shared))
            File(requireNotNull(share.filePath)).delete()
        } finally {
            published.forEach { context.contentResolver.delete(it, null, null) }
            db.close()
        }
    }
}
