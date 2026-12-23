package com.wind.ggbond.classtime.domain

import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableQr
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.domain.transfer.TransferCourse
import com.wind.ggbond.classtime.domain.transfer.TransferExam
import com.wind.ggbond.classtime.domain.transfer.TransferExtras
import com.wind.ggbond.classtime.domain.transfer.TransferSlot
import com.wind.ggbond.classtime.service.shiguang.WarehouseIndex
import com.wind.ggbond.classtime.ui.theme.WallpaperCourseTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Base64
import java.util.zip.GZIPInputStream

class TimetableTransferContractTest {
    @Test
    fun `直接读取随 APK 打包的拾光索引`() {
        val assets = File("src/main/assets/shiguang")
        val index = WarehouseIndex.decode(assets.resolve("school_index.pb").readBytes())
        assertTrue(index.version.startsWith("TIME_"))
        assertTrue(index.schools.size > 200)
        val adapter = index.schools.single { it.id == "BJTU" }.adapters.first()
        assertTrue(adapter.loginUrl.startsWith("https://") || adapter.loginUrl.startsWith("http://"))
        assertTrue(adapter.scriptPath.startsWith("resources/BJTU/"))
        assertTrue(assets.resolve("bridge.js").readText().contains("saveImportedCourses"))
    }

    @Test
    fun `AI 结果只写名称周次和节次也能导入`() {
        val result = TimetableJson.decode("""
            ```json
            {"courses":[{"name":"算法","weeks":[3,1,3],"slot":{"day":2,"startSection":3,"endSection":4}}]}
            ```
        """.trimIndent()).courses.single()
        assertEquals("算法", result.name)
        assertEquals(listOf(1, 3), result.weeks)
        assertEquals(2, result.slot.day)
        assertEquals(4, result.slot.endSection)
        assertNull(result.details)
        assertNull(result.color)
        assertNull(result.extras)
    }

    @Test
    fun `旧版导出的扁平课程与扩展字段仍能导入`() {
        val result = TimetableJson.decode("""
            {"meta":{"exportVersion":"3.0"},"courses":[
            {"courseName":"线性代数","dayOfWeek":1,"startSection":3,"sectionCount":2,
             "weeks":[1,2],"teacher":"李老师","classroom":"图书馆","credit":2.5,"color":"#1A2B3C","note":"自带教材"}]}
        """.trimIndent()).courses.single()
        assertEquals(4, result.slot.endSection)
        assertEquals("李老师", result.details?.teacher)
        assertEquals("图书馆", result.details?.location)
        assertEquals(2.5f, result.details?.credit)
        assertEquals("#1A2B3C", result.color)
        assertEquals("自带教材", result.extras?.note)
    }

    @Test
    fun `classtime-2 导出不写出课程级提醒字段并保留考试提醒`() {
        val transfer = TimetableTransfer(
            courses = listOf(
                TransferCourse(
                    name = "高等数学",
                    weeks = listOf(1, 2),
                    slot = TransferSlot(day = 1, startSection = 1, endSection = 2),
                    extras = TransferExtras(
                        note = "带计算器",
                        exams = listOf(
                            TransferExam(
                                week = 16,
                                location = "教A101",
                                reminderEnabled = true,
                                reminderDays = 5
                            )
                        )
                    )
                )
            )
        )
        assertEquals("classtime-2", transfer.format)

        val encoded = TimetableJson.encode(transfer)
        assertTrue(encoded.contains("\"format\": \"classtime-2\""))
        assertFalse("课程导出不得包含 reminderMinutes", encoded.contains("\"reminderMinutes\""))
        // 考试仍保留自身提醒字段，而课程 extras 本身不再包含课程级 reminderEnabled
        val courseWithoutExams = TimetableTransfer(
            courses = listOf(
                TransferCourse(
                    name = "线性代数",
                    weeks = listOf(1, 2),
                    slot = TransferSlot(day = 2, startSection = 3, endSection = 4),
                    extras = TransferExtras(note = "备注")
                )
            )
        )
        val encodedNoExam = TimetableJson.encode(courseWithoutExams)
        assertFalse("无考试的课程导出不得包含 reminderEnabled", encodedNoExam.contains("\"reminderEnabled\""))
        assertFalse("无考试的课程导出不得包含 reminderMinutes", encodedNoExam.contains("\"reminderMinutes\""))

        val decoded = TimetableJson.decode(encoded)
        assertEquals("classtime-2", decoded.format)
        val exam = decoded.courses.single().extras?.exams?.single()
        assertNotNull(exam)
        assertEquals(true, exam?.reminderEnabled)
        assertEquals(5, exam?.reminderDays)
    }

    @Test
    fun `旧版 classtime-1 与 v3_0 课程提醒字段被忽略且考试提醒完好保留`() {
        val legacyV1 = TimetableJson.decode(
            """
            {
              "format": "classtime-1",
              "courses": [
                {
                  "name": "操作系统",
                  "weeks": [1, 2, 3],
                  "slot": {"day": 3, "startSection": 1, "endSection": 2},
                  "extras": {
                    "note": "实验课",
                    "reminderEnabled": true,
                    "reminderMinutes": 25,
                    "exams": [
                      {
                        "week": 18,
                        "type": "期末考试",
                        "location": "主楼201",
                        "reminderEnabled": false,
                        "reminderDays": 7
                      }
                    ]
                  }
                }
              ]
            }
            """.trimIndent()
        )
        assertEquals("classtime-2", legacyV1.format)
        val courseV1 = legacyV1.courses.single()
        assertEquals("操作系统", courseV1.name)
        assertEquals("实验课", courseV1.extras?.note)
        val examV1 = courseV1.extras?.exams?.single()
        assertEquals(18, examV1?.week)
        assertEquals(false, examV1?.reminderEnabled)
        assertEquals(7, examV1?.reminderDays)

        val legacyV3 = TimetableJson.decode(
            """
            {
              "meta": {"exportVersion": "3.0"},
              "courses": [
                {
                  "courseName": "计算机网络",
                  "dayOfWeek": 4,
                  "startSection": 5,
                  "sectionCount": 2,
                  "weeks": [1, 2],
                  "reminderEnabled": true,
                  "reminderMinutes": 30,
                  "note": "带网线"
                }
              ]
            }
            """.trimIndent()
        )
        val courseV3 = legacyV3.courses.single()
        assertEquals("计算机网络", courseV3.name)
        assertEquals(6, courseV3.slot.endSection)
        assertEquals("带网线", courseV3.extras?.note)

        val reEncodedV3 = TimetableJson.encode(legacyV3)
        assertTrue(reEncodedV3.contains("\"format\": \"classtime-2\""))
        assertFalse(reEncodedV3.contains("\"reminderEnabled\""))
        assertFalse(reEncodedV3.contains("\"reminderMinutes\""))

        assertTrue(
            runCatching {
                TimetableJson.decode("""{"format":"classtime-99","courses":[{"name":"未知","weeks":[1],"slot":{"day":1,"startSection":1}}]}""")
            }.isFailure
        )
    }

    @Test
    fun `面对面二维码分片还原课表以及调课考试信息`() {
        val transfer = TimetableJson.decode("""
            {"courses":[{"name":"大学物理","weeks":[1,2],"slot":{"day":2,"startSection":3},
              "details":{"type":"选修"},"extras":{"adjustments":[{"fromWeek":1,"toWeek":2,"slot":{"day":4,"startSection":5}}],
              "exams":[{"week":2,"location":"实验楼"}]}}]}
        """.trimIndent())
        val frames = TimetableQr.frames(transfer)
        assertEquals("CT1", frames.first().substringBefore(':'))
        val compressed = Base64.getUrlDecoder().decode(frames.joinToString("") { it.substringAfterLast(':') })
        val json = GZIPInputStream(compressed.inputStream()).bufferedReader().use { it.readText() }
        assertEquals(transfer, TimetableJson.decode(json))
    }

    @Test
    fun `调课原周次不在课程周次内时仍可导入`() {
        // 课程周次被编辑后，历史调课记录的 fromWeek 可能已不在 weeks 内；
        // 这种课表此前会整包解码失败，现在应保留调课并正常导入。
        val transfer = TimetableJson.decode("""
            {"courses":[{"name":"数据结构","weeks":[2,3],"slot":{"day":1,"startSection":1},
              "extras":{"adjustments":[{"fromWeek":1,"toWeek":5,"slot":{"day":3,"startSection":5}}]}}]}
        """.trimIndent())
        val course = transfer.courses.single()
        assertEquals(listOf(2, 3), course.weeks)
        assertEquals(1, course.extras?.adjustments?.single()?.fromWeek)
    }

    @Test
    fun `手动颜色优先于导入颜色并为其他课程派生不同颜色`() {
        val imported = Course(courseName = "A", dayOfWeek = 1, startSection = 1, importedColor = "#2273B9")
        val manual = Course(courseName = "B", dayOfWeek = 2, startSection = 1)
        val third = Course(courseName = "C", dayOfWeek = 3, startSection = 1)
        val colors = WallpaperCoursePalette.colors(listOf(imported, manual, third), WallpaperCourseTheme(0xFF2B9E82.toInt(),
            mapOf("B" to "#2273B9"), false))
        assertEquals("#2273B9", colors["B"])
        assertEquals(3, colors.values.toSet().size)
        assertFalse(WallpaperCoursePalette.tooClose(colors.getValue("A"), colors.getValue("B")))
        assertTrue(WallpaperCoursePalette.tooClose("#2273B9", "#2274B9"))
    }

    @Test
    fun `JSON根级学期日期和单数字月份日期均正确解析`() {
        val rootLevel = TimetableJson.decode(
            """
            {
              "name": "秋季课表",
              "startDate": "2026-9-1",
              "totalWeeks": 18,
              "courses": [
                {"name": "离散数学", "weeks": [1, 2], "slot": {"day": 3, "startSection": 1, "endSection": 2}}
              ]
            }
            """.trimIndent()
        )
        assertEquals("秋季课表", rootLevel.schedule?.name)
        assertEquals("2026-09-01", rootLevel.schedule?.startDate)
        assertEquals(18, rootLevel.schedule?.totalWeeks)

        val slashDate = TimetableJson.decode(
            """
            {
              "schedule": {"startDate": "2026/12/7", "totalWeeks": 16},
              "courses": [
                {"name": "高等数学", "weeks": [1], "slot": {"day": 1, "startSection": 1, "endSection": 2}}
              ]
            }
            """.trimIndent()
        )
        assertEquals("2026-12-07", slashDate.schedule?.startDate)
    }
}
