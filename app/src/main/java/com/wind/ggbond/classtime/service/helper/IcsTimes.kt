package com.wind.ggbond.classtime.service.helper

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** 先保留日历中的当地时间和时区，生成各次上课时间后再换算到课表时区。 */
internal object IcsTimes {
    private val dateTime = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
    private val weekdays = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private val supported = setOf("FREQ", "INTERVAL", "BYDAY", "WKST", "COUNT", "UNTIL")

    fun parse(line: String, defaultZone: ZoneId): ZonedDateTime {
        val header = line.substringBeforeLast(':', "").split(';')
        val value = line.substringAfterLast(':').trim().uppercase(Locale.ROOT)
        val label = header.first().ifEmpty { "日期时间" }
        val zones = header.filter { it.substringBefore('=').trim().equals("TZID", ignoreCase = true) }
        require(zones.size <= 1 && !(zones.isNotEmpty() && value.endsWith('Z'))) {
            "$label 的 TZID 与其他时区标记冲突"
        }
        val zone = when {
            value.endsWith('Z') -> ZoneOffset.UTC
            zones.isEmpty() -> defaultZone
            else -> {
                val id = zones.single().substringAfter('=', "").trim().removeSurrounding("\"")
                try {
                    ZoneId.of(id)
                } catch (_: DateTimeException) {
                    throw IllegalArgumentException("无法识别 $label 的 TZID ${id.take(80)}")
                }
            }
        }
        val local = try {
            LocalDateTime.parse(value.removeSuffix("Z"), dateTime)
        } catch (_: DateTimeException) {
            throw IllegalArgumentException("$label 需要有效的日期和时分秒，不支持全天事件")
        }
        return local.atZone(zone).checked(local)
    }

    private fun ZonedDateTime.checked(local: LocalDateTime): ZonedDateTime {
        require(toLocalDateTime() == local) { "$zone 在 $local 发生时区跳变，该上课时间不存在" }
        return this
    }

    private fun weekday(code: String): Int {
        val index = weekdays.indexOf(code)
        require(index >= 0) { "RRULE 中的星期无效或带有不支持的序号" }
        return index + 1
    }

    fun weekly(
        rule: String,
        start: ZonedDateTime,
        semesterStart: LocalDate,
        totalWeeks: Int,
        deviceZone: ZoneId,
        remaining: Int
    ): List<ZonedDateTime> {
        val fields = mutableMapOf<String, String>()
        for (part in rule.uppercase(Locale.ROOT).split(';', limit = supported.size + 1)) {
            val key = part.substringBefore('=').trim()
            val value = part.substringAfter('=', "").trim()
            require(key in supported) { "RRULE 不支持参数 ${key.take(40)}" }
            require(value.isNotEmpty() && key !in fields) { "RRULE 的 $key 为空或重复" }
            fields[key] = value
        }
        require(fields["FREQ"] == "WEEKLY") { "RRULE 仅支持每周重复（FREQ=WEEKLY）" }
        require(("COUNT" in fields) != ("UNTIL" in fields)) { "RRULE 必须指定 COUNT 或 UNTIL，且不能同时指定" }
        val interval = (fields["INTERVAL"] ?: "1").toIntOrNull()
        require(interval != null && interval > 0) { "RRULE 的 INTERVAL 必须是正整数" }
        val count = fields["COUNT"]?.let {
            it.toIntOrNull()?.takeIf { n -> n > 0 } ?: throw IllegalArgumentException("RRULE 的 COUNT 必须是正整数")
        }
        val until = fields["UNTIL"]?.let {
            if (it.length == 8) {
                val date = try {
                    LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE)
                } catch (_: DateTimeException) {
                    throw IllegalArgumentException("RRULE 的 UNTIL 日期无效")
                }
                date.atTime(LocalTime.MAX).atZone(start.zone).toInstant()
            } else {
                require(':' !in it) { "RRULE 的 UNTIL 格式无效" }
                parse("RRULE 的 UNTIL:$it", start.zone).toInstant()
            }
        }
        require(until == null || until >= start.toInstant()) { "RRULE 的 UNTIL 早于 DTSTART" }

        val weekStart = weekday(fields["WKST"] ?: "MO")
        val days = fields["BYDAY"]?.split(',', limit = 8)?.map(::weekday) ?: listOf(start.dayOfWeek.value)
        val offsets = days.map { (it - weekStart + 7) % 7 }.distinct().sorted()
        val startIndex = offsets.indexOf((start.dayOfWeek.value - weekStart + 7) % 7)
        require(startIndex >= 0) { "RRULE 的 BYDAY 未包含 DTSTART 的星期" }

        // 用设备时区的学期边界反推源时区的候选周，直接跳过学期前的周期。
        val monday = semesterStart.with(DayOfWeek.MONDAY)
        val from = monday.atStartOfDay(deviceZone).toInstant()
        val to = monday.plusWeeks(totalWeeks.toLong()).atStartOfDay(deviceZone).toInstant()
        val origin = start.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.of(weekStart)))
        val first = ChronoUnit.WEEKS.between(origin, from.atZone(start.zone).toLocalDate()).coerceAtLeast(0) / interval
        val last = ChronoUnit.WEEKS.between(origin, to.atZone(start.zone).toLocalDate()) / interval
        val times = mutableListOf<ZonedDateTime>()
        for (period in first..last) {
            val week = origin.plusWeeks(period * interval)
            for ((index, offset) in offsets.withIndex()) {
                // COUNT 包含 DTSTART。第一周在 DTSTART 之前的星期不占用次数。
                val ordinal = period * offsets.size + index - startIndex
                if (ordinal < 0) continue
                if (count != null && ordinal >= count) return times
                val local = week.plusDays(offset.toLong()).atTime(start.toLocalTime())
                val occurrence = local.atZone(start.zone)
                val instant = occurrence.toInstant()
                if (instant >= to || (until != null && instant > until)) return times
                if (instant >= from) {
                    require(times.size < remaining) { "RRULE 展开后的课次过多，请按学期拆分文件" }
                    times += occurrence.checked(local)
                }
            }
        }
        return times
    }
}
