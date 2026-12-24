package com.wind.ggbond.classtime.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * 版本号与生效时间工具。
 * 规则：
 * - 比较版本时统一忽略开头的 v/V（兼容 0.1.01、v0.1.01、v1.2.3-[GGBond]... 等格式）。
 * - 展示版本时统一只保留一个 v 前缀，绝不出现 vv0.1.01。
 * - 匹配/拼接 tag 时同时兼容带 v 和不带 v 的情况。
 */
object VersionUtils {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val dateTimeFormatters = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    )

    fun stripPrefix(version: String): String = version.trim().removePrefix("v").removePrefix("V")

    fun display(version: String): String {
        val stripped = stripPrefix(version)
        return if (stripped.isEmpty()) "" else "v$stripped"
    }

    private fun numericParts(version: String): List<Int> {
        val base = stripPrefix(version).split("-").firstOrNull().orEmpty()
        return base.split(".").map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun compare(a: String, b: String): Int {
        val partsA = numericParts(a)
        val partsB = numericParts(b)
        val size = maxOf(partsA.size, partsB.size)
        for (i in 0 until size) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va < vb) return -1
            if (va > vb) return 1
        }
        return 0
    }

    fun sameTag(tagA: String, tagB: String): Boolean = stripPrefix(tagA) == stripPrefix(tagB)

    fun parseStartMillis(text: String): Long? {
        val value = text.trim()
        if (value.isEmpty()) return null
        try {
            return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE)
                .atStartOfDay(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            // 继续尝试日期时间格式
        }
        for (formatter in dateTimeFormatters) {
            try {
                return LocalDateTime.parse(value, formatter).atZone(zone).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                // 尝试下一种格式
            }
        }
        return null
    }

    fun parseEndMillis(text: String): Long? {
        val value = text.trim()
        if (value.isEmpty()) return null
        try {
            return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE)
                .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        } catch (_: DateTimeParseException) {
            // 继续尝试日期时间格式
        }
        for (formatter in dateTimeFormatters) {
            try {
                return LocalDateTime.parse(value, formatter).atZone(zone).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                // 尝试下一种格式
            }
        }
        return null
    }

    /** 发布时间为空或已到发布时间、过期时间为空或未过期时返回 true；格式非法的时间不拦截，避免误杀线上消息。 */
    fun isWithinSchedule(publishTime: String, expireTime: String, nowMillis: Long): Boolean {
        val start = parseStartMillis(publishTime)
        if (start != null && nowMillis < start) return false
        val end = parseEndMillis(expireTime)
        if (end != null && nowMillis > end) return false
        return true
    }
}
