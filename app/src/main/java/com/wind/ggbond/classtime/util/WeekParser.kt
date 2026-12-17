package com.wind.ggbond.classtime.util

/**
 * 周次表达式解析器
 * 支持格式：
 * - "1-16" 或 "1-16周" -> [1,2,3,...,16]
 * - "1-16单周" -> [1,3,5,...,15]
 * - "1-16双周" -> [2,4,6,...,16]
 * - "1,3,5,7" -> [1,3,5,7]
 * - "1-4,6,8-10" -> [1,2,3,4,6,8,9,10]
 */
object WeekParser {
    
    private const val TAG = "WeekParser"
    
    /**
     * 解析周次表达式为周次列表
     * 支持复杂格式：如 "1-3周(单),4-6周(双),7-15周,19周" 或 "(7-8节)1-3周(单),4-6周(双),7-15周,19周"
     */
    fun parseWeekExpression(expression: String): List<Int> {
        if (expression.isBlank()) return emptyList()
        
        val result = mutableSetOf<Int>()
        
        AppLogger.d(TAG, "原始表达式: $expression")
        
        // 第一步：先按逗号分割（保留单双周标记）
        val segments = expression
            .split(Regex("[,，]"))  // 只按逗号分割
            .map { it.trim() }
            .filter { it.isNotBlank() }
        
        for (segment in segments) {
            // 第二步：处理每个段
            // 去除节次信息（支持全角和半角括号）
            var withoutSection = segment
                .replace(Regex("\\([0-9]+-[0-9]+节\\)"), "")  // 半角括号 (1-2节)
                .replace(Regex("（[0-9]+-[0-9]+节）"), "")  // 全角括号 （1-2节）
                .replace(Regex("\\([0-9]+-[0-9]+\\)"), "")  // 半角括号无"节"字 (1-2)
                .replace(Regex("（[0-9]+-[0-9]+）"), "")   // 全角括号无"节"字 （1-2）
                .trim()
            
            // 检查是否有单双周标记
            // 先归一化完整写法，确保 formatWeeksForDisplay 生成的 "1-15(单周)" 等结果可以回读
            val normalized = withoutSection
                .replace("单周", "单")
                .replace("双周", "双")
            val isOddWeek = normalized.contains("(单)") || normalized.contains("（单）") ||
                           normalized.matches(Regex(".*[0-9]+单.*"))
            val isEvenWeek = normalized.contains("(双)") || normalized.contains("（双）") ||
                            normalized.matches(Regex(".*[0-9]+双.*"))

            // Debug日志
            AppLogger.d(TAG, "  段落: $segment -> 去节次后: $withoutSection")

            // 第三步：提取数字部分（去除所有非数字非连字符的字符）
            val numberPart = normalized
                .replace(Regex("[^0-9-]"), " ")  // 将非数字非连字符替换为空格
                .trim()
                .split(Regex("\\s+"))  // 按空格分割，获取所有数字段
                .firstOrNull { it.isNotBlank() }  // 取第一个非空的数字段
            
            AppLogger.d(TAG, "  数字部分: $numberPart, 单周: $isOddWeek, 双周: $isEvenWeek")
            
            if (numberPart.isNullOrBlank()) continue
            
            // 第四步：解析数字段
            if (numberPart.contains("-")) {
                // 范围表达式 例如 "1-3" 或 "7-15"；容忍误粘贴的前导 "-"（如 "-1-3"）。
                val parts = numberPart.split("-").filter { it.isNotBlank() }
                if (parts.size == 2) {
                    try {
                        val start = parts[0].trim().toInt()
                        val end = parts[1].trim().toInt()
                        
                        for (week in start..end) {
                            when {
                                isOddWeek && week % 2 == 1 -> result.add(week)
                                isEvenWeek && week % 2 == 0 -> result.add(week)
                                !isOddWeek && !isEvenWeek -> result.add(week)
                            }
                        }
                    } catch (e: NumberFormatException) {
                        AppLogger.w(TAG, "周次范围解析失败: $numberPart - ${e.message}")
                    }
                }
            } else {
                // 单个数字
                try {
                    val week = numberPart.toInt()
                    result.add(week)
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
     * 将周次列表转换为表达式字符串（用于显示）
     */
    fun formatWeekList(weeks: List<Int>): String {
        if (weeks.isEmpty()) return ""
        
        val sortedWeeks = weeks.distinct().sorted()
        
        val parity = when {
            sortedWeeks.size == 1 -> null
            sortedWeeks.all { it % 2 == 1 } -> "单周"
            sortedWeeks.all { it % 2 == 0 } -> "双周"
            else -> null
        }
        val step = if (parity == null) 1 else 2
        val parts = mutableListOf<String>()
        var start = sortedWeeks.first()
        for ((index, end) in sortedWeeks.withIndex()) {
            val last = index == sortedWeeks.lastIndex
            if (!last && sortedWeeks[index + 1] == end + step) continue

            // 逗号分段独立解析，每个隔周范围都要标明奇偶。末段沿用原有后缀。
            val range = if (start == end) "$start" else "$start-$end"
            val suffix = when {
                last -> parity ?: "周"
                start != end -> parity.orEmpty()
                else -> ""
            }
            parts.add(range + suffix)
            if (!last) start = sortedWeeks[index + 1]
        }
        return parts.joinToString(",")
    }

    fun formatWeeksForDisplay(weeks: List<Int>): String {
        if (weeks.isEmpty()) return ""
        val sorted = weeks.distinct().sorted()
        if (sorted.size == 1) return "${sorted[0]}"

        val segments = mutableListOf<String>()
        var i = 0
        while (i < sorted.size) {
            val start = sorted[i]

            var endStep1 = start
            var k = i + 1
            while (k < sorted.size && sorted[k] == endStep1 + 1) {
                endStep1 = sorted[k]
                k++
            }

            if (k > i + 1) {
                segments.add("$start-$endStep1")
                i = k
                continue
            }

            val isOdd = start % 2 == 1
            var endStep2 = start
            k = i + 1
            while (k < sorted.size && sorted[k] == endStep2 + 2 && sorted[k] % 2 == start % 2) {
                endStep2 = sorted[k]
                k++
            }

            if (k > i + 1) {
                val suffix = if (isOdd) "(单周)" else "(双周)"
                segments.add("$start-$endStep2$suffix")
                i = k
                continue
            }

            segments.add("$start")
            i++
        }
        return segments.joinToString(",")
    }
}



