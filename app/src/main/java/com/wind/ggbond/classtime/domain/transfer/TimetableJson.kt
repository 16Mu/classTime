package com.wind.ggbond.classtime.domain.transfer

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

internal object TimetableJson {
    const val MAX_TEXT = 2 * 1024 * 1024
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    val aiPrompt = """
        请从我附上的课表文件、图片或文字中提取课程。只输出一个 JSON 对象，不要输出解释或代码围栏：
        {"schedule":{"name":"本学期课表","startDate":"YYYY-MM-DD","totalWeeks":20},"courses":[{"name":"高等数学","weeks":[1,2,3],"slot":{"day":1,"startSection":1,"endSection":2},"details":{"teacher":"李老师","location":"教学楼 101","credit":3,"type":"必修"}}]}
        每条课程只要求 name、weeks、slot。day 为 1 至 7（周一至周日），startSection 和 endSection 为包含两端的正整数。weeks 写实际周次的整数数组，单双周请展开。相同课程有多种时间或教室，就分成多条。必须看得清课程名、周次、星期和节次才输出该条；不要猜测。
        如果能看到学期名、开学日期（YYYY-MM-DD）或总周数，填入 schedule；看不到可省略 schedule。老师、地点、学分和必修／选修可放入 details，看得清就填写；未知字段省略。课表明确给出了颜色可写 color（#RRGGBB）。有调课或考试可放在 extras：adjustments 的每项包含 fromWeek、toWeek、slot，可加 location、reason；exams 的每项包含 week，可加 slot、type、time、location、seat、note。所有这些扩展均可省略。
    """.trimIndent()

    private val compactGson = GsonBuilder().disableHtmlEscaping().create()

    fun encode(value: TimetableTransfer, compact: Boolean = false): String =
        (if (compact) compactGson else gson).toJson(value)
    fun encodeDates(value: List<DatedTimeSlots>): String? = value.takeIf { it.isNotEmpty() }?.let(gson::toJson)

    fun decode(text: String): TimetableTransfer {
        val body = text.trim().removePrefix("\uFEFF").trim().let {
            if (it.startsWith("```")) it.substringAfter('\n').substringBeforeLast("```").trim() else it
        }
        require(body.length <= MAX_TEXT) { "课表 JSON 超过 2 MB" }
        return try {
            val root = JsonParser.parseString(body)
            if (root.isJsonArray) return TimetableTransfer(courses = courses(root))
            val data = root.obj("课表")
            data.text("format")?.let { require(it in TimetableTransfer.SUPPORTED_FORMATS) { "不支持此课表格式：$it" } }
            TimetableTransfer(
                courses = courses(data.value("courses") ?: error("缺少 courses 课程列表")),
                schedule = data.child("schedule")?.let(::schedule)
                    ?: schedule(data).takeUnless { it == TransferSchedule() },
                classTimes = data.value("classTimes")?.let(::timeSlots).orEmpty(),
                datedTimeSlots = data.value("datedTimeSlots")?.let(::datedSlots).orEmpty()
            )
        } catch (error: com.google.gson.JsonParseException) {
            throw IllegalArgumentException("无法读取 JSON，请检查括号、引号和逗号", error)
        }
    }

    fun courses(value: JsonElement): List<TransferCourse> = value.array("课程列表").let { entries ->
        require(entries.size() in 1..4000) { "课程列表需包含 1 至 4000 条课程" }
        entries.mapIndexed { index, entry ->
            try { course(entry.obj("课程")) }
            catch (error: IllegalStateException) { throw IllegalArgumentException("第 ${index + 1} 条课程：${error.message}") }
            catch (error: IllegalArgumentException) { throw IllegalArgumentException("第 ${index + 1} 条课程：${error.message}") }
        }
    }

    private fun course(value: JsonObject): TransferCourse {
        val name = value.text("name", "courseName")?.takeIf { it.isNotBlank() } ?: error("缺少课程名称")
        require(name.length <= 200) { "课程名称过长" }
        val weeks = value.value("weeks")?.array("上课周次")?.map { it.integer("上课周次", 1..30) }
            ?.distinct()?.sorted()?.takeIf { it.isNotEmpty() } ?: error("缺少上课周次")
        val basicSlot = slot(value.child("slot") ?: value)
        val detail = value.child("details") ?: value
        val credit = detail.value("credit")?.let {
            require(it.isJsonPrimitive && (it.asJsonPrimitive.isNumber || it.asJsonPrimitive.isString)) { "学分须为数字" }
            it.asString.toFloatOrNull()?.takeIf { number -> number.isFinite() && number >= 0 }
                ?: error("学分须为非负数")
        }
        val type = detail.text("type", "courseType")?.let {
            when (it.lowercase(Locale.ROOT)) {
                "必修", "必修课", "required", "compulsory" -> "必修"
                "选修", "选修课", "elective", "optional" -> "选修"
                else -> it
            }
        }
        val details = TransferDetails(detail.text("teacher"), detail.text("location", "classroom", "position"), credit, type)
        val color = value.text("color")?.uppercase(Locale.ROOT)?.also {
            require(it.matches(Regex("#[0-9A-F]{6}"))) { "卡片颜色需为 #RRGGBB" }
        }
        val extra = value.child("extras") ?: value
        val adjustments = extra.list("adjustments").map {
            val change = it.obj("调课")
            // 原周次可能因课程周次被后续编辑而不再包含该周，调课仍然有效（相当于把课挪到目标周），
            // 因此这里只校验取值范围，不要求 fromWeek 必须落在 weeks 内。
            val from = change.number("fromWeek", range = 1..30) ?: error("缺少调课的原周次")
            TransferAdjustment(from, change.number("toWeek", range = 1..30) ?: error("缺少调课的目标周次"),
                slot(change.child("slot") ?: error("缺少调课节次"), sectionRequired = true), change.text("location"), change.text("reason"))
        }
        require(adjustments.distinctBy { it.fromWeek }.size == adjustments.size) { "同一次课程有多条调课记录" }
        val exams = extra.list("exams").map {
            val exam = it.obj("考试")
            TransferExam(exam.number("week", range = 1..30) ?: error("缺少考试周次"),
                exam.child("slot")?.let { s -> slot(s, sectionRequired = true) }, exam.text("type"), exam.text("time"),
                exam.text("location"), exam.text("seat"), exam.text("note"), exam.boolean("reminderEnabled"),
                exam.number("reminderDays", range = 0..30))
        }
        val extras = TransferExtras(extra.text("courseCode"), extra.text("note"), adjustments, exams)
        return TransferCourse(name, weeks, basicSlot, details.takeUnless { it == TransferDetails() }, color,
            extras.takeUnless { it == TransferExtras() })
    }

    private fun slot(value: JsonObject, sectionRequired: Boolean = false): TransferSlot {
        val day = value.number("day", "dayOfWeek", range = 1..7) ?: error("缺少星期（1 为周一，7 为周日）")
        val first = value.number("startSection", range = 1..24)
        val slots = value.number("sectionCount", range = 1..24)
        val parsedLast = value.number("endSection", range = 1..24) ?: first?.let { it + (slots ?: 1) - 1 }
        val start = value.text("startTime", "customStartTime")?.let(::clock)
        val end = value.text("endTime", "customEndTime")?.let(::clock)
        // 时间可以在目标作息中反推出完整节次；缺少 startSection 时，孤立 endSection
        // 不能用来定义跨度（例如时间映到第 3 节而 endSection=2）。按纯时间课次处理。
        val last = parsedLast.takeUnless { first == null && start != null }
        if (first != null && last != null) require(last in first..24) { "结束节次须不早于开始节次" }
        if (sectionRequired || start == null) require(first != null) { "缺少开始节次" }
        if (start != null || end != null) require(start != null && end != null && LocalTime.parse(start) < LocalTime.parse(end)) { "课程起止时间无效" }
        return TransferSlot(day, first, last, start, end)
    }

    fun schedule(value: JsonObject) = TransferSchedule(
        value.text("name"), value.text("schoolName"), value.text("startDate", "semesterStartDate")?.let(::date),
        value.number("totalWeeks", "semesterTotalWeeks", range = 1..30)
    )

    fun timeSlots(value: JsonElement, allowGaps: Boolean = false): List<TransferTimeSlot> {
        val slots = value.array("作息时间").map {
            val slot = it.obj("节次时间")
            val number = slot.number("number", "sectionNumber", range = 1..24) ?: error("作息缺少节次编号")
            val start = slot.text("startTime")?.let(::clock) ?: error("作息缺少开始时间")
            val end = slot.text("endTime")?.let(::clock) ?: error("作息缺少结束时间")
            require(LocalTime.parse(start) < LocalTime.parse(end)) { "第 $number 节的起止时间无效" }
            TransferTimeSlot(number, start, end)
        }.sortedBy { it.number }
        require(slots.size <= 24 && slots.distinctBy { it.number }.size == slots.size) { "作息中有重复节次" }
        if (!allowGaps) {
            require(slots.zipWithNext().none { (a, b) -> LocalTime.parse(a.endTime) > LocalTime.parse(b.startTime) }) { "作息中的节次时间重叠" }
        }
        return slots
    }

    fun datedSlots(value: JsonElement): List<DatedTimeSlots> = value.array("组合作息").map {
        val block = it.obj("作息方案")
        val start = block.text("startDate")?.let(::date) ?: error("缺少作息生效日期")
        val end = block.text("endDate")?.let(::date) ?: error("缺少作息结束日期")
        require(end >= start) { "作息结束日期须不早于生效日期" }
        val slots = block.value("timeSlots")?.let { s -> timeSlots(s, allowGaps = true) }.orEmpty()
        DatedTimeSlots(start, end, slots, block.text("name"))
    }.also { periods ->
        require(periods.sortedBy { it.startDate }.zipWithNext().none { (a, b) -> a.endDate >= b.startDate }) { "作息方案的日期重叠" }
    }

    private fun clock(raw: String): String = try { LocalTime.parse(raw).toString() }
    catch (_: java.time.DateTimeException) { throw IllegalArgumentException("时间应为 HH:mm：$raw") }
    private fun date(raw: String): String {
        val normalized = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""").matchEntire(raw.trim())?.let { match ->
            val y = match.groupValues[1]
            val m = match.groupValues[2].padStart(2, '0')
            val d = match.groupValues[3].padStart(2, '0')
            "$y-$m-$d"
        } ?: raw.trim()
        return try { LocalDate.parse(normalized).toString() }
        catch (_: java.time.DateTimeException) { throw IllegalArgumentException("日期应为 YYYY-MM-DD：$raw") }
    }

    private fun JsonElement.obj(label: String): JsonObject = asJsonObjectOrNull() ?: error("$label 必须是 JSON 对象")
    private fun JsonElement.asJsonObjectOrNull() = if (isJsonObject) asJsonObject else null
    private fun JsonElement.array(label: String): JsonArray = if (isJsonArray) asJsonArray else error("$label 必须是数组")
    private fun JsonObject.value(vararg keys: String): JsonElement? = keys.firstNotNullOfOrNull { get(it)?.takeUnless(JsonElement::isJsonNull) }
    private fun JsonObject.text(vararg keys: String): String? = value(*keys)?.let {
        require(it.isJsonPrimitive && it.asJsonPrimitive.isString) { "${keys.first()} 必须是文字" }
        it.asString.trim().takeIf(String::isNotEmpty)
    }
    private fun JsonObject.boolean(key: String): Boolean? = value(key)?.let {
        require(it.isJsonPrimitive && it.asJsonPrimitive.isBoolean) { "$key 必须为 true 或 false" }
        it.asBoolean
    }
    private fun JsonObject.child(key: String): JsonObject? = value(key)?.obj(key)
    private fun JsonObject.list(key: String): List<JsonElement> = value(key)?.array(key)?.toList().orEmpty()
    private fun JsonObject.number(vararg keys: String, range: IntRange): Int? = value(*keys)?.integer(keys.first(), range)
    private fun JsonElement.integer(label: String, range: IntRange): Int {
        val number = takeIf { it.isJsonPrimitive && (it.asJsonPrimitive.isNumber || it.asJsonPrimitive.isString) }
            ?.asString?.toIntOrNull()
        require(number != null && number in range) { "$label 必须为 ${range.first} 至 ${range.last} 的整数" }
        return number
    }
}
