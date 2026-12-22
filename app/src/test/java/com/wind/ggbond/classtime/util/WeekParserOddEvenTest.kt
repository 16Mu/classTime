package com.wind.ggbond.classtime.util

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class WeekParserOddEvenTest {

    @Test
    fun `1-16周 半角与全角单双周及多种写法应正确解析`() {
        val odd16 = (1..15 step 2).toList()
        val even16 = (2..16 step 2).toList()

        assertEquals(odd16, WeekParser.parseWeekExpression("1-16周(单周)"))
        assertEquals(even16, WeekParser.parseWeekExpression("1-16周(双周)"))
        assertEquals(odd16, WeekParser.parseWeekExpression("1-16周（单周）"))
        assertEquals(even16, WeekParser.parseWeekExpression("1-16周（双周）"))
        assertEquals(odd16, WeekParser.parseWeekExpression("1-16周单"))
        assertEquals(odd16, WeekParser.parseWeekExpression("单周1-16"))
        assertEquals(even16, WeekParser.parseWeekExpression("1-16 ( 双 )"))
        assertEquals(listOf(2, 4, 6, 8, 10), WeekParser.parseWeekExpression("1-10（双）"))
        assertEquals(listOf(3, 5, 7, 9), WeekParser.parseWeekExpression("3-9（单）"))
    }

    @Test
    fun `支持多种连接符与分隔符及单节前缀剥离`() {
        assertEquals((1..16).toList(), WeekParser.parseWeekExpression("1–16周"))
        assertEquals((1..16).toList(), WeekParser.parseWeekExpression("1~16周"))
        assertEquals((1..16).toList(), WeekParser.parseWeekExpression("1至16周"))
        assertEquals(listOf(1, 3, 5), WeekParser.parseWeekExpression("1、3、5周"))
        assertEquals(listOf(1, 2, 3, 7, 8, 9), WeekParser.parseWeekExpression("1-3；7-9周"))
        assertEquals((1..16).toList(), WeekParser.parseWeekExpression("(1节)1-16周"))
        assertEquals((1..16).toList(), WeekParser.parseWeekExpression("1-16单双周"))
    }

    @Test
    fun `核心需求示例：单双周与复杂混合边界借位应输出最优分段`() {
        // 纯双周与纯单周（紧贴实际首尾）
        assertFormats(listOf(2, 4, 6, 8, 10), "2-10(双)周", "2-10(双)")
        assertFormats(listOf(3, 5, 7, 9), "3-9(单)周", "3-9(单)")

        // 用户完整长示例：不重叠且对 16,17,18,20,22 执行边界借位 -> 16-17,18-22(双)
        val complex = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 13, 15, 16, 17, 18, 20, 22)
        assertFormats(
            complex,
            "1-9,11-15(单),16-17,18-22(双)周",
            "1-9,11-15(单),16-17,18-22(双)"
        )

        // 右借位核心用例
        assertFormats(listOf(16, 17, 18, 20, 22), "16-17,18-22(双)周", "16-17,18-22(双)")
        // 尾部仅剩 2 个奇数时向左侧连续段借位
        assertFormats(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 13), "1-8,9-13(单)周", "1-8,9-13(单)")
    }

    @Test
    fun `对称与对抗边界用例应稳定输出最优分段`() {
        // 左借位镜像
        assertFormats(listOf(2, 4, 6, 7, 8), "2-6(双),7-8周", "2-6(双),7-8")
        // 双侧桥接
        assertFormats(listOf(1, 3, 5, 6, 7, 9, 11), "1-5(单),6,7-11(单)周", "1-5(单),6,7-11(单)")
        assertFormats(listOf(2, 4, 6, 7, 8, 9, 11, 13), "2-6(双),7-8,9-13(单)周", "2-6(双),7-8,9-13(单)")
        // 连续单周紧接连续双周
        assertFormats(listOf(1, 3, 5, 6, 8, 10), "1-5(单),6-10(双)周", "1-5(单),6-10(双)")
        // 小长度借位与单调稳定性
        assertFormats(listOf(1, 2, 4, 6), "1,2-6(双)周", "1,2-6(双)")
        assertFormats(listOf(1, 2, 4, 6, 8), "1,2-8(双)周", "1,2-8(双)")
        assertFormats(listOf(1, 2, 4, 6, 8, 9), "1,2-8(双),9周", "1,2-8(双),9")
        assertFormats(listOf(1, 2, 3, 5, 7), "1-2,3-7(单)周", "1-2,3-7(单)")
        assertFormats(listOf(1, 2, 3, 4, 6, 8), "1-3,4-8(双)周", "1-3,4-8(双)")
        // 不无故制造单双周（段数相同时优先连续）
        assertFormats(listOf(1, 2, 3, 5, 7, 8, 9), "1-3,5,7-9周", "1-3,5,7-9")
        assertFormats(listOf(1, 2, 4, 6, 7, 8), "1-2,4,6-8周", "1-2,4,6-8")
        // 段数相同时最大化纯连续覆盖元素
        assertFormats(listOf(1, 2, 3, 5, 7, 9), "1-3,5-9(单)周", "1-3,5-9(单)")
        assertFormats(listOf(2, 4, 6, 8, 9, 10), "2-6(双),8-10周", "2-6(双),8-10")
        assertFormats(listOf(1, 2, 3, 5, 7, 9, 10, 11), "1-3,5-9(单),10-11周", "1-3,5-9(单),10-11")
    }

    @Test
    fun `基础与2元素隔周边界不强行标单双`() {
        assertFormats(emptyList(), "", "")
        assertFormats(listOf(5, 5), "5周", "5")
        assertFormats(listOf(1, 2), "1-2周", "1-2")
        assertFormats(listOf(1, 3), "1,3周", "1,3")
        assertFormats(listOf(2, 4), "2,4周", "2,4")
        assertFormats(listOf(1, 3, 7, 9), "1,3,7,9周", "1,3,7,9")
        assertFormats(listOf(16, 10, 14, 8, 10), "8,10,14,16周", "8,10,14,16")
        assertFormats(listOf(9, 1, 5), "1,5,9周", "1,5,9")
        assertFormats(listOf(5, 3, 4, 2, 1, 3), "1-5周", "1-5")
        assertFormats(listOf(9, 1, 7, 3, 5), "1-9(单)周", "1-9(单)")
        assertFormats(listOf(2, 4, 6), "2-6(双)周", "2-6(双)")
        assertFormats(listOf(15, 7, 10, 5, 1, 12, 2, 3, 5, 12), "1-2,3-7(单),10,12,15周", "1-2,3-7(单),10,12,15")
    }

    @Test
    fun `随机属性测试：任意周次集合格式化后再解析必须完全无损往返`() {
        val random = Random(20261221)
        repeat(400) {
            val size = random.nextInt(0, 26)
            val raw = List(size) { random.nextInt(1, 26) }
            val expected = raw.distinct().sorted()
            val formatted = WeekParser.formatWeekList(raw)
            val display = WeekParser.formatWeeksForDisplay(raw)
            assertEquals("formatWeekList 往返失败: raw=$raw formatted=$formatted", expected, WeekParser.parseWeekExpression(formatted))
            assertEquals("formatWeeksForDisplay 往返失败: raw=$raw display=$display", expected, WeekParser.parseWeekExpression(display))
        }
    }

    private fun assertFormats(weeks: List<Int>, expectedList: String, expectedDisplay: String) {
        val compact = WeekParser.formatWeekList(weeks)
        val display = WeekParser.formatWeeksForDisplay(weeks)
        assertEquals(expectedList, compact)
        assertEquals(expectedDisplay, display)
        val expected = weeks.distinct().sorted()
        assertEquals(compact, expected, WeekParser.parseWeekExpression(compact))
        assertEquals(display, expected, WeekParser.parseWeekExpression(display))
    }
}
