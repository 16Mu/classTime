package com.wind.ggbond.classtime.util

import org.junit.Assert.assertEquals
import org.junit.Test

class WeekParserOddEvenTest {

    @Test
    fun `1-16周 半角单周标记应解析为奇数周`() {
        assertEquals((1..15 step 2).toList(), WeekParser.parseWeekExpression("1-16周(单周)"))
    }

    @Test
    fun `1-16周 半角双周标记应解析为偶数周`() {
        assertEquals((2..16 step 2).toList(), WeekParser.parseWeekExpression("1-16周(双周)"))
    }

    @Test
    fun `全角单双周标记应正确解析`() {
        assertEquals((1..15 step 2).toList(), WeekParser.parseWeekExpression("1-16周（单周）"))
        assertEquals((2..16 step 2).toList(), WeekParser.parseWeekExpression("1-16周（双周）"))
    }

    @Test
    fun `formatWeeksForDisplay 生成的单双周表达式应可回读`() {
        val oddWeeks = (1..15 step 2).toList()
        val evenWeeks = (2..16 step 2).toList()

        assertEquals(oddWeeks, WeekParser.parseWeekExpression(WeekParser.formatWeeksForDisplay(oddWeeks)))
        assertEquals(evenWeeks, WeekParser.parseWeekExpression(WeekParser.formatWeeksForDisplay(evenWeeks)))
    }

    @Test
    fun `多段单周和双周逐段标记且不补入间隔周`() {
        assertFormats(listOf(1, 3, 7, 9), "1-3单周,7-9单周", "1-3(单周),7-9(单周)")
        assertFormats(listOf(16, 10, 14, 8, 10), "8-10双周,14-16双周", "8-10(双周),14-16(双周)")
        assertFormats(listOf(3, 1, 7, 7), "1-3单周,7单周", "1-3(单周),7")
    }

    @Test
    fun `混合周次先去重排序且单双周只作用于各自分段`() {
        assertFormats(
            listOf(15, 7, 10, 5, 1, 12, 2, 3, 5, 12),
            "1-3,5,7,10,12,15周",
            "1-3,5-7(单周),10-12(双周),15"
        )
        assertEquals(listOf(1, 2, 3, 4, 7, 9), WeekParser.parseWeekExpression("1-4,7-9单周"))
    }

    @Test
    fun `两种展示函数保留空列表单周连续周和离散周的原有格式`() {
        assertFormats(emptyList(), "", "")
        assertFormats(listOf(5, 5), "5周", "5")
        assertFormats(listOf(5, 3, 4, 2, 1, 3), "1-5周", "1-5")
        assertFormats(listOf(9, 1, 7, 3, 5), "1-9单周", "1-9(单周)")
        assertFormats(listOf(2, 4, 6), "2-6双周", "2-6(双周)")
        assertFormats(listOf(9, 1, 5), "1,5,9单周", "1,5,9")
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
