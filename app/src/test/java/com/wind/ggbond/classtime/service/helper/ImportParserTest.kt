package com.wind.ggbond.classtime.service.helper

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.util.MockDataFactory
import io.mockk.every
import io.mockk.mockkStatic
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ImportParserTest {

    private lateinit var parser: ImportParser

    @Before
    fun setUp() {
        parser = ImportParser()
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any<String>(), any<String>()) } returns 0
        every { android.util.Log.w(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>()) } returns 0
    }

    @Test
    fun `extractIcsField - should extract simple field value`() {
        val event = """
            BEGIN:VEVENT
            SUMMARY:高等数学
            LOCATION:教A101
            END:VEVENT
        """.trimIndent()

        assertEquals("高等数学", parser.extractIcsField(event, "SUMMARY"))
        assertEquals("教A101", parser.extractIcsField(event, "LOCATION"))
    }

    @Test
    fun `extractIcsField - should return empty for missing field`() {
        val event = """
            BEGIN:VEVENT
            SUMMARY:测试课程
            END:VEVENT
        """.trimIndent()

        assertEquals("", parser.extractIcsField(event, "NONEXISTENT"))
    }

    @Test
    fun `parseIcsDateTime - should parse valid datetime string`() {
        val result = parser.parseIcsDateTime("20240902T080000")

        assertNotNull("应成功解析有效的日期时间字符串", result)
        if (result != null) {
            assertEquals(2024, result.year)
            assertEquals(9, result.monthValue)
            assertEquals(2, result.dayOfMonth)
            assertEquals(8, result.hour)
            assertEquals(0, result.minute)
        }
    }

    @Test
    fun `parseIcsDateTime - should handle UTC timezone suffix`() {
        val result = parser.parseIcsDateTime("20240902T080000Z")

        assertNotNull("应能处理UTC时间戳", result)
        assertEquals(
            LocalDateTime.of(2024, 9, 2, 8, 0).atZone(ZoneId.of("UTC"))
                .withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime(),
            result
        )
    }

    @Test
    fun `parseIcsDateTime - should return null for invalid format`() {
        val result = parser.parseIcsDateTime("invalid-date")

        assertNull("无效格式应返回null", result)
    }

    private fun parseIcs(
        content: String,
        semesterStartDate: LocalDate = LocalDate.of(2024, 9, 2),
        totalWeeks: Int = 16,
        classTimes: List<ClassTime> = emptyList()
    ) = parser.parseIcsContentResult(
        content, 1L, semesterStartDate, classTimes, mutableListOf(), totalWeeks, ZoneId.of("Asia/Shanghai")
    )

    private fun series(rule: String, start: String = "DTSTART:20240902T080000", extra: String = "") =
        "BEGIN:VEVENT\r\nSUMMARY:数学\r\n$start\r\nRRULE:$rule\r\n$extra\r\nEND:VEVENT"

    @Test
    fun `源时区的周日跨到课表周一且按换算后的起止时间匹配节次`() {
        val result = parseIcs(series(
            rule = "FREQ=WEEKLY;BYDAY=SU;UNTIL=20240915T000000Z",
            start = "DTSTART;VALUE=DATE-TIME;TZID=\"America/Los_Angeles\":20240901T170000",
            extra = "DTEND;TZID=America/Los_Angeles:20240901T174500"
        ), classTimes = listOf(
            ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
            ClassTime(sectionNumber = 6, startTime = LocalTime.of(17, 0), endTime = LocalTime.of(17, 45))
        ))
        assertTrue(result.warnings.toString(), result.warnings.isEmpty())
        val course = result.courses.single()
        assertEquals(1, course.dayOfWeek)
        assertEquals(listOf(1, 2), course.weeks)
        assertEquals(2, course.startSection)
        assertEquals(1, course.sectionCount)
    }

    @Test
    fun `纽约夏令时结束后按源时区重复并包含恰好等于 UTC 截止时刻的课程`() {
        val result = parseIcs(series(
            rule = "FREQ=WEEKLY;UNTIL=20241110T163000Z",
            start = "DTSTART;TZID=America/New_York:20241027T113000"
        ), semesterStartDate = LocalDate.of(2024, 10, 21))
        // 纽约 11:30 在上海先是周日 23:30，冬令时变为周一 00:30。
        assertEquals(listOf(1), result.courses.single { it.dayOfWeek == 7 }.weeks)
        assertEquals(listOf(3, 4), result.courses.single { it.dayOfWeek == 1 }.weeks)
    }

    @Test
    fun `仅在重复范围内遇到夏令时缺失时刻时拒绝整个系列`() {
        val start = "DTSTART;TZID=America/New_York:20240303T023000"
        val semester = LocalDate.of(2024, 2, 26)
        val ended = parseIcs(series("FREQ=WEEKLY;UNTIL=20240304", start), semester)
        assertEquals(listOf(1), ended.courses.single().weeks)
        val gap = parseIcs(series("FREQ=WEEKLY;COUNT=2", start), semester)
        assertTrue(gap.courses.isEmpty())
        assertTrue(gap.warnings.single().contains("时间不存在"))
    }

    @Test
    fun `学期前的课次计入 COUNT 且只保留学期范围内的周次`() {
        val start = "DTSTART:20240819T080000"
        val result = parseIcs(series("FREQ=WEEKLY;COUNT=4", start))
        assertEquals(listOf(1, 2), result.courses.single().weeks)
        val longSeries = parseIcs(series("FREQ=WEEKLY;COUNT=2147483647", start), totalWeeks = 3)
        assertEquals(listOf(1, 2, 3), longSeries.courses.single().weeks)
    }

    @Test
    fun `折行的隔周规则以实际日期为准并包含截止日`() {
        for (until in listOf("20240930", "20240930T080000")) {
            val result = parseIcs(series("FREQ=WEEKLY;INTERVAL=2;\r\n UNTIL=$until", extra = "DESCRIPTION:周次：1-16周"))
            assertEquals(listOf(1, 3, 5), result.courses.single().weeks)
            assertEquals("1-5(单)周", result.courses.single().weekExpression)
        }
    }

    @Test
    fun `一周多日按 WKST 和 INTERVAL 排序并从 DTSTART 开始计数`() {
        val result = parseIcs(series("FREQ=WEEKLY;WKST=SU;INTERVAL=2;BYDAY=MO,SU;COUNT=4"))
        assertEquals(listOf(1, 3), result.courses.single { it.dayOfWeek == 1 }.weeks)
        assertEquals(listOf(2, 4), result.courses.single { it.dayOfWeek == 7 }.weeks)
    }

    @Test
    fun `逐周导出的 UTC 事件由原入口还原到本地并合并周次`() {
        val schedule = Schedule(name = "秋季", startDate = LocalDate.of(2024, 9, 2))
        val times = listOf(ClassTime(sectionNumber = 3, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(10, 45)))
        val course = Course(courseName = "数学,实验;" + "进阶".repeat(14), teacher = "李明", classroom = "教 A101",
            dayOfWeek = 1, startSection = 3, weeks = listOf(1, 3, 4))
        val content = ExportFormatter().buildIcsContent(listOf(course), schedule, times)
        // 导入端没有作息表，节次必须来自导出器写入的“第3-3 节”。
        val actual = parser.parseIcsContentFull(content, 7L, schedule.startDate, emptyList(), mutableListOf()).single()

        assertEquals(course.courseName, actual.courseName)
        assertEquals(course.teacher, actual.teacher)
        assertEquals(course.classroom, actual.classroom)
        assertEquals(1, actual.dayOfWeek)
        assertEquals(3, actual.startSection)
        assertEquals(1, actual.sectionCount)
        assertEquals(course.weeks, actual.weeks)
    }

    @Test
    fun `非法或不支持的规则不会退化成首节`() {
        val invalid = listOf(
            "FREQ=WEEKLY", "FREQ=DAILY;COUNT=2", "FREQ=WEEKLY;COUNT=0", "FREQ=WEEKLY;COUNT=2;COUNT=3",
            "FREQ=WEEKLY;COUNT=3;UNTIL=20241001", "FREQ=WEEKLY;UNTIL=20240931", "FREQ=WEEKLY;COUNT=2;INTERVAL=0",
            "FREQ=WEEKLY;COUNT=2;BYDAY=WE", "FREQ=WEEKLY;COUNT=2;BYSETPOS=1", "FREQ=WEEKLY;COUNT=2;INTERVAL=x"
        )
        for (rule in invalid) {
            val result = parseIcs(series(rule))
            assertTrue(rule, result.courses.isEmpty())
            assertTrue(rule, result.warnings.single().contains("RRULE"))
        }
    }

    @Test
    fun `未知时区和重复例外只影响所属系列`() {
        val valid = "BEGIN:VEVENT\nSUMMARY:历史\nDTSTART:20240904T090000\nEND:VEVENT"
        val original = series("FREQ=WEEKLY;COUNT=5", extra = "UID:series")
        val cancellation = "BEGIN:VEVENT\nUID:series\nRECURRENCE-ID:20240909T080000\nSTATUS:CANCELLED\nEND:VEVENT"
        val zone = series("FREQ=WEEKLY;COUNT=2", start = "DTSTART;TZID=Unknown/City:20240902T080000")
        val exception = series("FREQ=WEEKLY;COUNT=2", extra = "EXDATE:20240909T080000")
        val result = parseIcs(listOf(original, valid, cancellation, zone, exception).joinToString("\n"))

        assertEquals("历史", result.courses.single().courseName)
        assertEquals(4, result.warnings.size)
        assertTrue(result.warnings.any { it.contains("TZID") })
        assertTrue(result.warnings.any { it.contains("EXDATE") })
        assertTrue(result.warnings.any { it.contains("RECURRENCE-ID") })
    }

    @Test
    fun `extractTeacherFromDescription - should extract teacher name`() {
        val description = "教师：张三\\n教室：教A101"

        assertEquals("张三", parser.extractTeacherFromDescription(description))
    }

    @Test
    fun `extractTeacherFromDescription - should support English format`() {
        val description = "Teacher:John Smith\\nRoom:A101"

        assertEquals("John Smith", parser.extractTeacherFromDescription(description))
    }

    @Test
    fun `extractSectionFromDescription - should parse section range`() {
        val description = "节次：1-2节\\n学分：4"

        val result = parser.extractSectionFromDescription(description)

        assertNotNull("应解析出节次信息", result)
        if (result != null) {
            assertEquals(1, result.first)
            assertEquals(2, result.second)
        }
    }

    @Test
    fun `extractWeekFromDescription - should parse week range`() {
        val description = "周次：1-16周"

        val weeks = parser.extractWeekFromDescription(description)

        assertNotNull("应解析出周次列表", weeks)
        if (weeks != null) {
            assertEquals(16, weeks.size)
            assertEquals(1, weeks.first())
            assertEquals(16, weeks.last())
        }
    }

    @Test
    fun `extractWeekFromDescription - should handle odd weeks only`() {
        val description = "周次：1-16周(单)"

        val weeks = parser.extractWeekFromDescription(description)

        assertNotNull("应处理单双周标记", weeks)
        if (weeks != null) {
            assertTrue("所有周次应为奇数", weeks.all { it % 2 == 1 })
        }
    }

    @Test
    fun `matchSectionByTime - should match correct section by time`() {
        val classTimes = MockDataFactory.createMockClassTimes()
        val startTime = LocalTime.of(8, 0)
        val endTime = LocalTime.of(8, 45)

        val (startSection, sectionCount) = parser.matchSectionByTime(startTime, endTime, classTimes)

        assertEquals("8:00开始应匹配第1节", 1, startSection)
        assertTrue("节数应至少为1", sectionCount >= 1)
    }

    @Test
    fun `matchSectionByTime - should return default when class times empty`() {
        val (startSection, sectionCount) = parser.matchSectionByTime(
            LocalTime.of(10, 0),
            LocalTime.of(10, 45),
            emptyList()
        )

        assertEquals("空时间表应默认第1节", 1, startSection)
        assertEquals("空时间表应默认2节课", 2, sectionCount)
    }

    @Test
    fun `formatWeekExpression - should format consecutive weeks as range`() {
        val weeks = listOf(1, 2, 3, 4, 5, 6, 7, 8)

        val expression = parser.formatWeekExpression(weeks)

        assertTrue("连续周次应格式化为范围", expression.contains("1-8"))
        assertTrue("应以'周'结尾", expression.endsWith("周"))
    }

    @Test
    fun `formatWeekExpression - should handle non-consecutive weeks`() {
        val weeks = listOf(1, 2, 3, 5, 6, 7, 9, 10)

        val expression = parser.formatWeekExpression(weeks)

        assertTrue("不连续周次应包含多个范围", expression.contains(",") || expression.contains("-"))
    }

    @Test
    fun `parseDayOfWeek - should parse Chinese day names`() {
        assertEquals(1, parser.parseDayOfWeek("周一"))
        assertEquals(2, parser.parseDayOfWeek("星期二"))
        assertEquals(3, parser.parseDayOfWeek("Wednesday"))
        assertEquals(5, parser.parseDayOfWeek("周五"))
        assertEquals(7, parser.parseDayOfWeek("周日"))
    }

    @Test
    fun `parseDayOfWeek - should fallback to numeric parsing`() {
        assertEquals(3, parser.parseDayOfWeek("3"))
        assertEquals(1, parser.parseDayOfWeek("invalid"))
    }
}
