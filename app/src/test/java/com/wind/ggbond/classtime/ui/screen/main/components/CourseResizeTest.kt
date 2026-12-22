package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.ui.geometry.Offset
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseResizeTest {
    private val rows = (0..12).map { it * 100f }

    @Test fun `第2至3节可依次延长到第4至7节`() {
        for (end in 4..7) {
            val result = resizeCourse(rows, 2, 2, CourseCardWidth.Full, 100f,
                CourseResizeCorner.BottomRight, Offset(0f, (end - 3) * 100f))
            assertEquals(2, result.startSection)
            assertEquals(end, result.endSection)
        }
    }

    @Test fun `半节位置向较大边界吸附`() {
        val result = resizeCourse(rows, 2, 2, CourseCardWidth.Full, 100f,
            CourseResizeCorner.BottomLeft, Offset(0f, 50f))
        assertEquals(4, result.endSection)
    }

    @Test fun `聚焦模式按真实不等高行边界计算`() {
        val compact = listOf(0f, 18f, 170f, 322f, 340f, 358f, 376f)
        val result = resizeCourse(compact, 2, 2, CourseCardWidth.Full, 100f,
            CourseResizeCorner.BottomRight, Offset(0f, 35f))
        assertEquals(5, result.endSection)
    }

    @Test fun `四角斜拖只调整上下课节`() {
        for (corner in CourseResizeCorner.values()) {
            val result = resizeCourse(rows, 3, 3, CourseCardWidth.Full, 100f,
                corner, Offset(if (corner.left) 20f else -20f, if (corner.top) -100f else 100f))
            assertEquals(if (corner.top) 2 else 3, result.startSection)
            assertEquals(if (corner.top) 5 else 6, result.endSection)
            assertEquals(1f, result.width.fraction, .001f)
            assertEquals(0f, result.width.start, .001f)
        }
    }

    @Test fun `越界时限制在课表内且至少保留一节`() {
        val top = resizeCourse(rows, 2, 2, CourseCardWidth.Full, 100f,
            CourseResizeCorner.TopLeft, Offset(10000f, 10000f))
        assertEquals(3, top.startSection)
        assertEquals(1, top.sectionCount)
        assertEquals(1f, top.width.fraction, .001f)
        val bottom = resizeCourse(rows, 2, 2, CourseCardWidth.Full, 100f,
            CourseResizeCorner.BottomRight, Offset(10000f, 10000f))
        assertEquals(12, bottom.endSection)
        assertEquals(CourseCardWidth.Full, bottom.width)
    }
}
