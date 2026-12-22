package com.wind.ggbond.classtime.ui.screen.scheduleimport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 时间段展开的回归测试。
 *
 * 新增时间段由 [BatchCourseCreateViewModel.addTimeSlot] 插入列表头部，
 * 界面据此展开头部项。这里直接断言抽出的纯函数，避免像旧的
 * BugCondition 测试那样只模拟一份与产品代码脱节的逻辑。
 */
class TimeSlotExpansionTest {

    private fun slot(id: Long) = TimeSlot(id = id, dayOfWeek = 1, startSection = 1, sectionCount = 2)

    @Test
    fun `empty list has no slot to expand`() {
        assertNull(latestTimeSlotId(emptyList()))
    }

    @Test
    fun `single slot is expanded`() {
        assertEquals(1000L, latestTimeSlotId(listOf(slot(1000L))))
    }

    @Test
    fun `newest slot at head is expanded`() {
        // addTimeSlot 使用 listOf(TimeSlot()) + course.timeSlots，最新项在头部
        val slots = listOf(slot(3000L), slot(2000L), slot(1000L))
        assertEquals(3000L, latestTimeSlotId(slots))
    }

    @Test
    fun `after delete the head of remaining slots is expanded`() {
        val remaining = listOf(slot(3000L), slot(1000L))
        assertEquals(3000L, latestTimeSlotId(remaining))
    }

    @Test
    fun `property - head slot always wins for any size`() {
        for (count in 1..5) {
            val slots = (count downTo 1).map { slot(it * 1000L) }
            assertEquals((count * 1000L), latestTimeSlotId(slots))
        }
    }
}
