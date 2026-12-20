package com.wind.ggbond.classtime.util

/**
 * 周次表达式解析器与智能压缩格式化器
 *
 * 解析支持格式：
 * - "1-16" / "1-16周" / "1–16周" / "1~16周" / "1至16周" -> [1..16]
 * - "1-16单周" / "1-16(单)" / "1-16（单）" / "1-16周单" / "单周1-16" -> [1,3,...,15]
 * - "2-10(双)" / "1-10（双）" / "2-10双周" -> [2,4,6,8,10]
 * - "1,3,5,7" / "1，3，5，7" / "1、3、5、7" / "1-4；6-8"
 * - "(1-2节)1-3周(单),4-6周(双),7-15周,19周"
 *
 * 格式化采用 O(n) 精确动态规划分段，优先合并连续周与连续单/双周（支持边界借位），
 * 例如 [16,17,18,20,22] -> "16-17,18-22(双)周"。
 */
object WeekParser {

    private const val TAG = "WeekParser"

    private val SEGMENT_SPLIT_REGEX = Regex("[,，、;；]")
    private val RANGE_DASH_REGEX = Regex("[–—~～至到]")
    private val SECTION_PREFIX_WITH_UNIT_REGEX = Regex("[(（]\\s*[0-9]+(?:-[0-9]+)?节\\s*[)）]")
    private val SECTION_PREFIX_RANGE_REGEX = Regex("[(（]\\s*[0-9]+-[0-9]+\\s*[)）]")
    private val NON_NUMBER_OR_DASH_REGEX = Regex("[^0-9-]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    private enum class SegmentKind {
        SINGLE,
        CONSECUTIVE,
        ODD,
        EVEN
    }

    private data class WeekSegment(
        val start: Int,
        val end: Int,
        val kind: SegmentKind
    ) {
        fun format(): String = when (kind) {
            SegmentKind.SINGLE -> "$start"
            SegmentKind.CONSECUTIVE -> "$start-$end"
            SegmentKind.ODD -> "$start-$end(单)"
            SegmentKind.EVEN -> "$start-$end(双)"
        }
    }

    private data class SegmentCost(
        val segments: Int,
        val paritySegments: Int,
        val ranges: Int,
        val parityElements: Int
    ) : Comparable<SegmentCost> {
        operator fun plus(other: SegmentCost) = SegmentCost(
            segments = segments + other.segments,
            paritySegments = paritySegments + other.paritySegments,
            ranges = ranges + other.ranges,
            parityElements = parityElements + other.parityElements
        )

        override fun compareTo(other: SegmentCost): Int {
            if (segments != other.segments) return segments.compareTo(other.segments)
            if (paritySegments != other.paritySegments) return paritySegments.compareTo(other.paritySegments)
            if (ranges != other.ranges) return ranges.compareTo(other.ranges)
            return parityElements.compareTo(other.parityElements)
        }

        companion object {
            val ZERO = SegmentCost(0, 0, 0, 0)
            val SINGLE = SegmentCost(1, 0, 0, 0)
            val CONSECUTIVE = SegmentCost(1, 0, 1, 0)
            fun parity(length: Int) = SegmentCost(1, 1, 1, length)
        }
    }

    /**
     * 解析周次表达式为升序去重周次列表。
     */
    fun parseWeekExpression(expression: String): List<Int> {
        if (expression.isBlank()) return emptyList()

        val result = mutableSetOf<Int>()
        AppLogger.d(TAG, "原始表达式: $expression")

        val normalizedExpr = expression.replace(RANGE_DASH_REGEX, "-")
        val segments = normalizedExpr
            .split(SEGMENT_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        for (segment in segments) {
            val withoutSection = segment
                .replace(SECTION_PREFIX_WITH_UNIT_REGEX, "")
                .replace(SECTION_PREFIX_RANGE_REGEX, "")
                .trim()

            val compactParity = withoutSection
                .replace("单周", "单")
                .replace("双周", "双")
                .replace(WHITESPACE_REGEX, "")

            val hasOdd = compactParity.contains("单")
            val hasEven = compactParity.contains("双")
            val isOddWeek = hasOdd && !hasEven
            val isEvenWeek = hasEven && !hasOdd

            AppLogger.d(TAG, "  段落: $segment -> 去节次后: $withoutSection")

            val numberPart = compactParity
                .replace(NON_NUMBER_OR_DASH_REGEX, " ")
                .trim()
                .split(WHITESPACE_REGEX)
                .firstOrNull { it.isNotBlank() }

            AppLogger.d(TAG, "  数字部分: $numberPart, 单周: $isOddWeek, 双周: $isEvenWeek")

            if (numberPart.isNullOrBlank()) continue

            if (numberPart.contains("-")) {
                // 容忍误粘贴的前导 "-"（如 "-1-3"）
                val parts = numberPart.split("-").filter { it.isNotBlank() }
                if (parts.size == 2) {
                    try {
                        val start = parts[0].trim().toInt()
                        val end = parts[1].trim().toInt()
                        for (week in start..end) {
                            when {
                                isOddWeek && week % 2 != 0 -> result.add(week)
                                isEvenWeek && week % 2 == 0 -> result.add(week)
                                !isOddWeek && !isEvenWeek -> result.add(week)
                            }
                        }
                    } catch (e: NumberFormatException) {
                        AppLogger.w(TAG, "周次范围解析失败: $numberPart - ${e.message}")
                    }
                }
            } else {
                try {
                    result.add(numberPart.toInt())
                } catch (e: NumberFormatException) {
                    AppLogger.w(TAG, "周次数字解析失败: $numberPart - ${e.message}")
                }
            }
        }

        val sorted = result.sorted()
        AppLogger.d(TAG, "解析结果: $sorted (共${sorted.size}周)")
        return sorted
    }

    /**
     * 将周次列表智能压缩为带「周」后缀的紧凑表达式（用于展示与持久化）。
     * 示例：
     * - [2,4,6,8,10] -> "2-10(双)周"
     * - [3,5,7,9] -> "3-9(单)周"
     * - [1..9,11,13,15,16..18,20,22] -> "1-9,11-15(单),16-17,18-22(双)周"
     */
    fun formatWeekList(weeks: List<Int>): String {
        val body = formatWeeksForDisplay(weeks)
        return if (body.isEmpty()) "" else "${body}周"
    }

    /**
     * 将周次列表智能压缩为不含「周」后缀的紧凑表达式。
     */
    fun formatWeeksForDisplay(weeks: List<Int>): String {
        if (weeks.isEmpty()) return ""
        return partitionWeeks(weeks).joinToString(",") { it.format() }
    }

    private fun partitionWeeks(weeks: List<Int>): List<WeekSegment> {
        val sorted = weeks.distinct().sorted()
        val n = sorted.size
        if (n == 0) return emptyList()
        if (n == 1) return listOf(WeekSegment(sorted[0], sorted[0], SegmentKind.SINGLE))

        val consecEnd = IntArray(n)
        val step2End = IntArray(n)
        consecEnd[n - 1] = n - 1
        step2End[n - 1] = n - 1
        for (i in n - 2 downTo 0) {
            val diff = sorted[i + 1] - sorted[i]
            consecEnd[i] = if (diff == 1) consecEnd[i + 1] else i
            step2End[i] = if (diff == 2) step2End[i + 1] else i
        }

        val dp = Array(n + 1) { SegmentCost.ZERO }
        val choiceEnd = IntArray(n)
        val choiceKind = Array(n) { SegmentKind.SINGLE }

        for (i in n - 1 downTo 0) {
            var bestCost: SegmentCost? = null
            var bestEnd = i
            var bestKind = SegmentKind.SINGLE

            fun consider(end: Int, kind: SegmentKind, segCost: SegmentCost) {
                val total = segCost + dp[end + 1]
                if (bestCost == null || total < bestCost!!) {
                    bestCost = total
                    bestEnd = end
                    bestKind = kind
                }
            }

            // 按 end 降序评估候选：对称平局保留前导更长连续/单双段
            val e1 = consecEnd[i]
            if (e1 >= i + 1) {
                consider(e1, SegmentKind.CONSECUTIVE, SegmentCost.CONSECUTIVE)
                if (e1 - 1 >= i + 1) {
                    consider(e1 - 1, SegmentKind.CONSECUTIVE, SegmentCost.CONSECUTIVE)
                }
            }

            val e2 = step2End[i]
            if (e2 >= i + 2) {
                val parityKind = if (sorted[i] % 2 != 0) SegmentKind.ODD else SegmentKind.EVEN
                consider(e2, parityKind, SegmentCost.parity(e2 - i + 1))
                if (e2 - 1 >= i + 2) {
                    consider(e2 - 1, parityKind, SegmentCost.parity(e2 - i))
                }
            }

            consider(i, SegmentKind.SINGLE, SegmentCost.SINGLE)

            dp[i] = bestCost!!
            choiceEnd[i] = bestEnd
            choiceKind[i] = bestKind
        }

        val result = ArrayList<WeekSegment>()
        var idx = 0
        while (idx < n) {
            val end = choiceEnd[idx]
            result.add(WeekSegment(sorted[idx], sorted[end], choiceKind[idx]))
            idx = end + 1
        }
        return result
    }
}
