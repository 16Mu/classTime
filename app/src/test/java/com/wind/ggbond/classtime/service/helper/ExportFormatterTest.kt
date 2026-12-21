package com.wind.ggbond.classtime.service.helper

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ExportFormatterTest {

    private lateinit var formatter: ExportFormatter
    private lateinit var mockCourses: List<Course>
    private lateinit var mockSchedule: Schedule
    private lateinit var mockClassTimes: List<ClassTime>

    @Before
    fun setUp() {
        formatter = ExportFormatter()
        mockSchedule = Schedule(
            name = "测试课表",
            schoolName = "测试大学",
            startDate = LocalDate.of(2024, 9, 2),
            endDate = LocalDate.of(2025, 1, 15),
            totalWeeks = 20,
            isCurrent = true
        )
        mockClassTimes = listOf(
            ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
            ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
            ClassTime(sectionNumber = 3, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(10, 45)),
            ClassTime(sectionNumber = 4, startTime = LocalTime.of(10, 55), endTime = LocalTime.of(11, 40)),
            ClassTime(sectionNumber = 5, startTime = LocalTime.of(14, 0), endTime = LocalTime.of(14, 45))
        )
        mockCourses = listOf(
            Course(courseName = "高等数学", teacher = "张三", classroom = "教A101",
                dayOfWeek = 1, startSection = 1, sectionCount = 2, color = "#F44336",
                weeks = (1..16).toList(), weekExpression = "1-16周", credit = 4f),
            Course(courseName = "大学英语", teacher = "李四", classroom = "教B201",
                dayOfWeek = 2, startSection = 3, sectionCount = 2, color = "#E91E63",
                weeks = (1..16).toList(), weekExpression = "1-16周", credit = 3f)
        )
    }

    @Test
    fun `getDayName - should return correct Chinese day names`() {
        assertEquals("周一", formatter.getDayName(1))
        assertEquals("周二", formatter.getDayName(2))
        assertEquals("周三", formatter.getDayName(3))
        assertEquals("周四", formatter.getDayName(4))
        assertEquals("周五", formatter.getDayName(5))
        assertEquals("周六", formatter.getDayName(6))
        assertEquals("周日", formatter.getDayName(7))
    }

    @Test
    fun `getDayName - should return unknown for invalid input`() {
        assertEquals("未知", formatter.getDayName(0))
        assertEquals("未知", formatter.getDayName(8))
    }

    @Test
    fun `buildIcsContent - should generate valid ICS format`() {
        val icsContent = formatter.buildIcsContent(mockCourses, mockSchedule, mockClassTimes)
        assertTrue(icsContent.startsWith("BEGIN:VCALENDAR"))
        assertTrue(icsContent.trimEnd().endsWith("END:VCALENDAR"))
        assertTrue(icsContent.contains("VERSION:2.0"))
        assertTrue(icsContent.contains("高等数学"))
    }

    @Test
    fun `buildIcsContent - outputs course VEVENTs without VALARM or TRIGGER`() {
        val icsContent = formatter.buildIcsContent(mockCourses, mockSchedule, mockClassTimes)
        assertTrue("应包含课程 VEVENT", icsContent.contains("BEGIN:VEVENT"))
        assertTrue("应包含 VEVENT 结束标记", icsContent.contains("END:VEVENT"))
        assertFalse("课程 ICS 导出不得包含 VALARM", icsContent.contains("VALARM"))
        assertFalse("课程 ICS 导出不得包含 TRIGGER", icsContent.contains("TRIGGER"))
    }

    @Test
    fun `buildIcsContent - should include export version metadata`() {
        val icsContent = formatter.buildIcsContent(mockCourses, mockSchedule, mockClassTimes)
        assertTrue(icsContent.contains("X-EXPORT-VERSION:"))
        assertTrue(icsContent.contains("X-APP-VERSION:"))
        assertTrue(icsContent.contains("X-EXPORT-TIME:"))
    }

    @Test
    fun `buildHtmlContent - should include version metadata in meta tags`() {
        val htmlContent = formatter.buildHtmlContent(mockCourses, mockSchedule, mockClassTimes)
        assertTrue(htmlContent.contains("name='generator'"))
        assertTrue(htmlContent.contains("name='export-version'"))
        assertTrue(htmlContent.contains("name='export-time'"))
    }

    @Test
    fun `buildHtmlContent - should include version in footer`() {
        val htmlContent = formatter.buildHtmlContent(mockCourses, mockSchedule, mockClassTimes)
        assertTrue(htmlContent.contains("应用版本"))
        assertTrue(htmlContent.contains("导出格式版本"))
    }

    @Test
    fun `buildTextContent - should include version info`() {
        val textContent = formatter.buildTextContent(mockCourses, mockSchedule, mockClassTimes)
        assertTrue(textContent.contains("应用版本"))
        assertTrue(textContent.contains("格式版本"))
    }

    @Test
    fun `buildIcsReport - 使用自定义时间导出而不是跳过课程`() {
        val course = mockCourses.first().copy(
            customStartTime = LocalTime.of(18, 0), customEndTime = LocalTime.of(19, 30)
        )
        val report = formatter.buildIcsReport(listOf(course), mockSchedule, mockClassTimes)
        assertTrue(report.skippedCourses.isEmpty())
        assertTrue(report.content.contains("DTSTART:"))
        // 18:00 北京时间 => 10:00Z
        assertTrue(report.content.contains("DTSTART:20240902T100000Z"))
        assertTrue(report.content.contains("DTEND:20240902T113000Z"))
    }

    @Test
    fun `buildIcsReport - 缺少作息的课程被记录而不是静默丢弃`() {
        val orphan = mockCourses.first().copy(startSection = 9, sectionCount = 1)
        val report = formatter.buildIcsReport(listOf(orphan), mockSchedule, mockClassTimes)
        assertEquals(listOf(orphan.courseName), report.skippedCourses)
        assertFalse(report.content.contains("BEGIN:VEVENT"))
    }

    @Test
    fun `buildIcsReport - 分日期作息覆盖基础作息`() {
        val schedule = mockSchedule.copy(datedTimeSlotsJson = """
            [{"startDate":"2024-09-02","endDate":"2024-09-08","timeSlots":[{"number":1,"startTime":"10:00","endTime":"10:45"},{"number":2,"startTime":"10:55","endTime":"11:40"}]}]
        """.trimIndent())
        val report = formatter.buildIcsReport(mockCourses.take(1), schedule, mockClassTimes)
        assertTrue(report.skippedCourses.isEmpty())
        assertTrue(report.content.contains("DTSTART:20240902T020000Z"))
    }

    @Test
    fun `escapeIcs - 转义逗号分号反斜杠与换行`() {
        assertEquals("a\\,b\\;c\\\\d\\ne", formatter.escapeIcs("a,b;c\\d\ne"))
    }

    @Test
    fun `foldIcsLine - 超长行按 75 字节折行且不切断多字节字符`() {
        val line = "DESCRIPTION:" + "课程表".repeat(60)
        val folded = formatter.foldIcsLine(line)
        // 折行使用 LF，整份文档在 buildIcsReport 末尾统一转换为 CRLF。
        val physical = folded.split("\n")
        assertTrue(physical.first().toByteArray(Charsets.UTF_8).size <= 75)
        physical.drop(1).forEach {
            assertTrue(it.startsWith(" "))
            assertTrue(it.toByteArray(Charsets.UTF_8).size <= 75)
        }
        assertEquals(line, physical.first() + physical.drop(1).joinToString("") { it.removePrefix(" ") })
    }

    @Test
    fun `htmlEncode - 转义标签与引号`() {
        assertEquals("&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;&amp;&#39;",
            formatter.htmlEncode("<script>alert(\"x\")</script>&'"))
    }

    @Test
    fun `buildHtmlContent - 课程名中的标签被转义`() {
        val evil = mockCourses.first().copy(courseName = "<script>alert(1)</script>", teacher = "a<b", classroom = "c&d")
        val html = formatter.buildHtmlContent(listOf(evil), mockSchedule, mockClassTimes)
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("a&lt;b"))
        assertTrue(html.contains("c&amp;d"))
    }
}
