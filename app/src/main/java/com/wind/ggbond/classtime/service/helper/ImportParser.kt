package com.wind.ggbond.classtime.service.helper

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.CourseColorPalette
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportParser @Inject constructor() {

    companion object {
        private const val TAG = "ImportParser"
        private const val DEFAULT_TOTAL_WEEKS = 30
        private const val MAX_EXPANDED_OCCURRENCES = 10_000
        private val SERIES_EXCEPTIONS = setOf("EXDATE", "EXRULE", "RDATE", "RECURRENCE-ID")
        private val FOLD = Regex("(?:\\r\\n|\\r|\\n)[ \\t]")
        private val TEXT_ESCAPE = Regex("""\\([nN,;\\])""")
        // 教师名可能含空格（英文名），到换行或 ICS 未反转义的 "\\n" 为止。
        private val TEACHER_PATTERNS = listOf(
            Regex("教师[：:]\\s*(.+?)(?=\\\\n|[\\r\\n]|$)"), Regex("Teacher[：:]\\s*(.+?)(?=\\\\n|[\\r\\n]|$)"),
            Regex("任课教师[：:]\\s*(.+?)(?=\\\\n|[\\r\\n]|$)"), Regex("授课教师[：:]\\s*(.+?)(?=\\\\n|[\\r\\n]|$)")
        )
        private val SECTION_PATTERNS = listOf(
            Regex("第(\\d+)-(\\d+)[ \\t]*节"), Regex("(\\d+)-(\\d+)节"),
            Regex("节次[：:](\\d+)-(\\d+)"), Regex("Section[：:](\\d+)-(\\d+)")
        )
        private val WEEK_PATTERNS = listOf(
            Regex("(\\d+)-(\\d+)周(?:\\(([单双])\\))?"),
            Regex("周次[：:](\\d+)-(\\d+)"), Regex("Week[：:](\\d+)-(\\d+)")
        )
        private val DAY_MAP = mapOf(
            "周一" to 1, "星期一" to 1, "Monday" to 1, "1" to 1,
            "周二" to 2, "星期二" to 2, "Tuesday" to 2, "2" to 2,
            "周三" to 3, "星期三" to 3, "Wednesday" to 3, "3" to 3,
            "周四" to 4, "星期四" to 4, "Thursday" to 4, "4" to 4,
            "周五" to 5, "星期五" to 5, "Friday" to 5, "5" to 5,
            "周六" to 6, "星期六" to 6, "Saturday" to 6, "6" to 6,
            "周日" to 7, "星期日" to 7, "Sunday" to 7, "7" to 7,
        )
    }

    data class IcsEventData(val courseName: String, val teacher: String, val classroom: String,
        val startDateTime: LocalDateTime, val endDateTime: LocalDateTime?, val rrule: String,
        val sectionInfo: Pair<Int, Int>?, val weekInfo: List<Int>?)

    data class IcsParseResult(val courses: List<Course>, val warnings: List<String>)

    fun parseIcsContentFull(content: String, scheduleId: Long, semesterStartDate: LocalDate,
        classTimes: List<ClassTime>, existingColors: MutableList<String>,
        totalWeeks: Int = DEFAULT_TOTAL_WEEKS): List<Course> =
        parseIcsContentResult(content, scheduleId, semesterStartDate, classTimes, existingColors, totalWeeks).courses

    fun parseIcsContentResult(
        content: String,
        scheduleId: Long,
        semesterStartDate: LocalDate,
        classTimes: List<ClassTime>,
        existingColors: MutableList<String>,
        totalWeeks: Int = DEFAULT_TOTAL_WEEKS,
        deviceZone: ZoneId = ZoneId.systemDefault()
    ): IcsParseResult {
        val maxWeek = totalWeeks.coerceAtLeast(1)
        val events = mutableListOf<IcsEventData>()
        val warnings = mutableListOf<String>()
        val records = eventRecords(content)
        // 例外可能排在原系列之后，先标记整组 UID，避免恢复已取消或变更的课次。
        val exceptions = records.filter { record -> record.keys.any { it in SERIES_EXCEPTIONS } }
            .map { it.text("UID") }.filter { it.isNotEmpty() }.toSet()
        var remaining = MAX_EXPANDED_OCCURRENCES
        for (record in records) {
            val name = record.text("SUMMARY")
            try {
                val exception = record.keys.firstOrNull { it in SERIES_EXCEPTIONS }
                require(exception == null && record.text("UID") !in exceptions) {
                    "暂不支持系列例外规则 ${exception ?: "RECURRENCE-ID"}，请按课次导出"
                }
                require(!record.text("STATUS").equals("CANCELLED", true)) { "该事件已取消" }
                require(name.isNotEmpty()) { "缺少课程名称 SUMMARY" }
                val start = IcsTimes.parse(requireNotNull(record.singleLine("DTSTART")) { "缺少 DTSTART" }, deviceZone)
                val end = record.singleLine("DTEND")?.let { IcsTimes.parse(it, deviceZone) }
                require(end == null || end.isAfter(start)) { "DTEND 必须晚于 DTSTART" }
                val duration = end?.let { Duration.between(start, it) }
                val rule = record.singleLine("RRULE")?.substringAfter(':', "")
                val times = if (rule == null) listOf(start) else {
                    IcsTimes.weekly(rule, start, semesterStartDate, maxWeek, deviceZone, remaining)
                        .also { remaining -= it.size }
                }
                val description = record.text("DESCRIPTION")
                val teacher = extractTeacherFromDescription(description)
                val location = record.text("LOCATION")
                val section = extractSectionFromDescription(description)
                // 有 RRULE 时按实际发生日期计算，描述里的周次不能覆盖间隔或截止条件。
                val weeks = if (rule == null) extractWeekFromDescription(description, maxWeek) else null
                for (time in times) {
                    val local = time.withZoneSameInstant(deviceZone)
                    events += IcsEventData(name, teacher, location, local.toLocalDateTime(),
                        duration?.let { local.plus(it).toLocalDateTime() }, rule.orEmpty(), section, weeks)
                }
            } catch (e: IllegalArgumentException) {
                warnings += "已跳过“${name.take(100).ifEmpty { "未命名事件" }}”：${e.message}"
            }
        }
        val courses = buildCoursesFromEvents(events, scheduleId, semesterStartDate, classTimes, existingColors, maxWeek)
        if (warnings.isNotEmpty()) AppLogger.w(TAG, "ICS 跳过 ${warnings.size} 个事件，${warnings.first()}")
        AppLogger.d(TAG, "ICS解析完成: ${courses.size} 门课程")
        return IcsParseResult(courses, warnings)
    }

    private data class CourseSlot(
        val name: String, val teacher: String, val location: String, val day: Int, val sections: Pair<Int, Int>
    )

    private fun buildCoursesFromEvents(
        events: List<IcsEventData>,
        scheduleId: Long,
        semesterStartDate: LocalDate,
        classTimes: List<ClassTime>,
        existingColors: MutableList<String>,
        totalWeeks: Int
    ): List<Course> {
        val bySlot = events.groupBy { event ->
            val sections = event.sectionInfo ?: matchSectionByTime(
                event.startDateTime.toLocalTime(), event.endDateTime?.toLocalTime(), classTimes
            )
            CourseSlot(event.courseName, event.teacher, event.classroom, event.startDateTime.dayOfWeek.value, sections)
        }
        return bySlot.mapNotNull { (slot, entries) ->
            val dates = entries.filter { it.weekInfo == null }
            val weeks = (calculateWeeksFromEvents(dates, semesterStartDate, totalWeeks) +
                entries.flatMap { it.weekInfo.orEmpty() }).distinct().sorted()
            if (weeks.isEmpty()) return@mapNotNull null
            val color = CourseColorPalette.getColorForCourse(slot.name, existingColors).also { existingColors.add(it) }
            Course(courseName = slot.name, teacher = slot.teacher, classroom = slot.location,
                dayOfWeek = slot.day, startSection = slot.sections.first, sectionCount = slot.sections.second,
                weeks = weeks, weekExpression = formatWeekExpression(weeks), color = color, scheduleId = scheduleId)
        }
    }

    private fun eventRecords(content: String): List<Map<String, List<String>>> {
        val records = mutableListOf<Map<String, List<String>>>()
        var current: MutableMap<String, MutableList<String>>? = null
        var inAlarm = false
        for (raw in content.replace(FOLD, "").lineSequence()) {
            val line = raw.trim().removePrefix("\uFEFF")
            when {
                line.equals("BEGIN:VEVENT", true) -> {
                    current = mutableMapOf()
                    records.add(current)
                    inAlarm = false
                }
                line.equals("END:VEVENT", true) -> current = null
                line.equals("BEGIN:VALARM", true) -> inAlarm = true
                line.equals("END:VALARM", true) -> inAlarm = false
                current != null && !inAlarm -> current.getOrPut(fieldName(line)) { mutableListOf() }.add(line)
            }
        }
        return records
    }

    private fun fieldName(line: String): String = line.substringBefore(':').substringBefore(';').uppercase(Locale.ROOT)

    private fun Map<String, List<String>>.singleLine(key: String): String? {
        val lines = this[key] ?: return null
        require(lines.size == 1) { "存在多个 $key，无法确定上课时间" }
        return lines.single()
    }

    private fun Map<String, List<String>>.text(key: String): String = decodeText(this[key]?.firstOrNull())

    private fun decodeText(line: String?): String = line?.substringAfter(':', "").orEmpty().trim()
        .replace(TEXT_ESCAPE) { if (it.groupValues[1].equals("n", true)) "\n" else it.groupValues[1] }

    fun extractIcsField(event: String, fieldName: String): String = decodeText(
        event.replace(FOLD, "").lineSequence().firstOrNull { this.fieldName(it.trim()) == fieldName.uppercase(Locale.ROOT) }
    )

    fun parseIcsDateTime(dtString: String): LocalDateTime? = try {
        val deviceZone = ZoneId.systemDefault()
        IcsTimes.parse(dtString.trim(), deviceZone).withZoneSameInstant(deviceZone).toLocalDateTime()
    } catch (_: IllegalArgumentException) { null }

    fun extractTeacherFromDescription(description: String): String =
        TEACHER_PATTERNS.mapNotNull { it.find(description)?.groupValues?.get(1)?.trim() }.firstOrNull() ?: ""

    fun extractSectionFromDescription(description: String): Pair<Int, Int>? =
        SECTION_PATTERNS.mapNotNull { p -> p.find(description)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { s -> m.groupValues[2].toIntOrNull()?.let { e -> Pair(s, e - s + 1) } }
        }}.firstOrNull()

    fun extractWeekFromDescription(description: String): List<Int>? =
        extractWeekFromDescription(description, DEFAULT_TOTAL_WEEKS)

    private fun extractWeekFromDescription(description: String, maxWeek: Int): List<Int>? =
        WEEK_PATTERNS.mapNotNull { p -> p.find(description)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { s -> m.groupValues[2].toIntOrNull()?.let { e ->
                val odd = m.groupValues.getOrNull(3)
                (maxOf(1, s)..minOf(e, maxWeek)).filter { w -> when (odd) { "单" -> w % 2 == 1; "双" -> w % 2 == 0; else -> true } }
            }}
        }}.firstOrNull()

    fun matchSectionByTime(startTime: LocalTime, endTime: LocalTime?, classTimes: List<ClassTime>): Pair<Int, Int> {
        if (classTimes.isEmpty()) return Pair(1, 2)
        var startSec = 1; var minDiff = Long.MAX_VALUE
        classTimes.forEach { ct -> kotlin.math.abs(ChronoUnit.MINUTES.between(startTime, ct.startTime)).also { d -> if (d < minDiff) { minDiff = d; startSec = ct.sectionNumber } } }
        var count = 2; endTime?.let { et ->
            minDiff = Long.MAX_VALUE; var endSec = startSec
            classTimes.forEach { ct -> kotlin.math.abs(ChronoUnit.MINUTES.between(et, ct.endTime)).also { d -> if (d < minDiff) { minDiff = d; endSec = ct.sectionNumber } } }
            count = maxOf(1, endSec - startSec + 1)
        }
        return Pair(startSec, count)
    }

    fun calculateWeeksFromEvents(events: List<IcsEventData>, semesterStartDate: LocalDate,
        totalWeeks: Int = DEFAULT_TOTAL_WEEKS): List<Int> {
        val weeks = mutableSetOf<Int>(); val monday = semesterStartDate.with(DayOfWeek.MONDAY)
        val maxWeek = totalWeeks.coerceAtLeast(1)
        events.forEach { e -> ChronoUnit.WEEKS.between(monday, e.startDateTime.toLocalDate().with(DayOfWeek.MONDAY)).toInt().let { w -> if (w + 1 in 1..maxWeek) weeks.add(w + 1) } }
        return weeks.sorted()
    }

    fun formatWeekExpression(weeks: List<Int>): String {
        if (weeks.isEmpty()) return ""
        val sorted = weeks.sorted(); val ranges = mutableListOf<String>(); var rs = sorted[0]; var re = sorted[0]
        for (i in 1 until sorted.size) { if (sorted[i] == re + 1) re = sorted[i] else { ranges.add(if (rs == re) "$rs" else "$rs-$re"); rs = sorted[i]; re = sorted[i] }}
        ranges.add(if (rs == re) "$rs" else "$rs-$re"); return ranges.joinToString(",") + "周"
    }

    fun parseDayOfWeek(dayStr: String): Int = DAY_MAP[dayStr.trim()] ?: dayStr.trim().toIntOrNull() ?: 1
    fun parseSection(sectionStr: String): Int = Regex("\\d+").find(sectionStr)?.value?.toIntOrNull() ?: 1

    fun parseWeeks(expr: String): List<Int> = try {
        when {
            expr.contains("-") && expr.contains("周") -> expr.replace("周", "").split("-").let { p ->
                if (p.size == 2) (IntRange(p[0].toIntOrNull() ?: 1, p[1].toIntOrNull() ?: 16)).toList() else emptyList()
            }
            expr.matches(Regex("\\d+")) -> listOf(expr.toInt())
            else -> emptyList()
        }
    } catch (_: Exception) { emptyList() }
}
