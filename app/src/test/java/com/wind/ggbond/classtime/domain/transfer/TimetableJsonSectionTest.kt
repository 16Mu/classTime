package com.wind.ggbond.classtime.domain.transfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableJsonSectionTest {
    @Test
    fun `时间可推导节次时忽略没有起始节次的孤立结束节次`() {
        val transfer = TimetableJson.decode("""
            {"courses":[{"name":"晚课","weeks":[1],"slot":{"day":1,
              "startTime":"10:00","endTime":"10:45","endSection":2}}]}
        """.trimIndent())
        val slot = transfer.courses.single().slot

        assertNull(slot.startSection)
        assertNull(slot.endSection)
        val sections = slot.resolveSections(listOf(
            TransferTimeSlot(1, "08:00", "08:45"),
            TransferTimeSlot(2, "08:55", "09:40"),
            TransferTimeSlot(3, "10:00", "10:45"),
            TransferTimeSlot(4, "10:55", "11:40")
        ))
        assertEquals(3, sections.start)
        assertEquals(3, sections.end)
        assertEquals(1, sections.count)
    }

    @Test
    fun `保留合法单节成对节次和纯时间输入`() {
        val transfer = TimetableJson.decode("""
            {"courses":[
              {"name":"单节","weeks":[1],"slot":{"day":1,"startSection":3}},
              {"name":"成对","weeks":[1],"slot":{"day":2,"startSection":4,"endSection":5}},
              {"name":"纯时间","weeks":[1],"slot":{"day":3,"startTime":"10:00","endTime":"10:45"}}
            ]}
        """.trimIndent())

        assertEquals(3, transfer.courses[0].slot.endSection)
        assertEquals(4, transfer.courses[1].slot.startSection)
        assertEquals(5, transfer.courses[1].slot.endSection)
        assertNull(transfer.courses[2].slot.startSection)
        assertNull(transfer.courses[2].slot.endSection)
        assertEquals(1, transfer.courses[2].slot.resolveSections(emptyList()).count)
        assertTrue(runCatching {
            TimetableJson.decode("""{"courses":[{"name":"缺时间","weeks":[1],"slot":{"day":1,"endSection":2}}]}""")
        }.isFailure)
        assertTrue(runCatching {
            TimetableJson.decode("""{"courses":[{"name":"成对","weeks":[1],"slot":{"day":1,"startSection":3,"endSection":2}}]}""")
        }.isFailure)
    }

    @Test
    fun `导出的孤立原周调课仍可由本应用回读`() {
        val exported = TimetableTransfer(courses = listOf(
            TransferCourse("数据结构", listOf(2, 3), TransferSlot(1, 1, 1), extras = TransferExtras(
                adjustments = listOf(TransferAdjustment(1, 5, TransferSlot(3, 4, 4), "新教室", "补课"))
            ))
        ))

        assertEquals(exported, TimetableJson.decode(TimetableJson.encode(exported)))
    }
}
