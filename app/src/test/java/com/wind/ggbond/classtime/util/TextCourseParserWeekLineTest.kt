package com.wind.ggbond.classtime.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCourseParserWeekLineTest {

    @Test
    fun `行首单周标记应应用到该行每个逗号段且不与上一行粘连`() {
        val text = """
            体育4★
            (1-2节)1-5周,7-9周,11-13周
            (单),14-16周,19周/校区:潼南
        """.trimIndent()

        val parsed = TextCourseParser().parse(text).single()

        assertEquals(
            listOf(1, 2, 3, 4, 5, 7, 8, 9, 11, 12, 13, 15, 19),
            parsed.weeks
        )
    }
}
