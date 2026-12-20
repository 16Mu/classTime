package com.wind.ggbond.classtime.util

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 课程相关字段的跨页面统一格式化工具。
 */
object CourseDisplayFormatter {

    private val CLOCK_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    /**
     * 格式化节次区间：单节输出 "第1节"，多节输出 "第1–2节"（可指定连字符）。
     */
    fun formatSectionRange(startSection: Int, sectionCount: Int, dash: String = "–"): String {
        val safeCount = sectionCount.coerceAtLeast(1)
        val endSection = startSection + safeCount - 1
        return formatSectionSpan(startSection, endSection, dash)
    }

    /**
     * 按起止节次格式化节次区间。
     */
    fun formatSectionSpan(startSection: Int, endSection: Int, dash: String = "–"): String {
        val safeEnd = maxOf(startSection, endSection)
        return if (startSection == safeEnd) {
            "第${startSection}节"
        } else {
            "第${startSection}${dash}${safeEnd}节"
        }
    }

    /**
     * 统一格式化课程周次：优先从 weeks 实时智能压缩计算，避免展示旧库原始逗号串或过期 weekExpression；
     * 仅在 weeks 为空时回退到 fallbackExpression。
     */
    fun formatCourseWeeks(weeks: List<Int>, fallbackExpression: String = ""): String {
        if (weeks.isNotEmpty()) {
            return WeekParser.formatWeekList(weeks)
        }
        return fallbackExpression.trim()
    }

    /**
     * 格式化具体起止时刻，如 "08:00–09:40"。任一端缺失时返回 null。
     */
    fun formatClockRange(start: LocalTime?, end: LocalTime?, dash: String = "–"): String? {
        if (start == null || end == null) return null
        return "${start.format(CLOCK_FORMATTER)}${dash}${end.format(CLOCK_FORMATTER)}"
    }

    /**
     * 格式化单个时刻，如 "08:00"。
     */
    fun formatClock(time: LocalTime): String = time.format(CLOCK_FORMATTER)

    /**
     * 格式化课程学分：去除整数尾部 ".0"，<= 0 返回空串。
     */
    fun formatCredit(credit: Float, withUnit: Boolean = true): String {
        if (credit <= 0f) return ""
        val number = if (credit % 1f == 0f) {
            credit.toInt().toString()
        } else {
            credit.toBigDecimal().stripTrailingZeros().toPlainString()
        }
        return if (withUnit) "${number}学分" else number
    }
}
