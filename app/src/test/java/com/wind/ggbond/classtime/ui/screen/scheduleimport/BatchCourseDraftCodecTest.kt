package com.wind.ggbond.classtime.ui.screen.scheduleimport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class BatchCourseDraftCodecTest {

    @Test
    fun `encode and decode preserve courses, zero-slot course, and custom clock times`() {
        val courses = listOf(
            BatchCourseItem(
                id = 101L,
                courseName = "数据结构",
                teacher = "王老师",
                defaultClassroom = "教A201",
                credit = 3.5f,
                courseType = "必修",
                note = "带笔记本",
                isExpanded = true,
                timeSlots = listOf(
                    TimeSlot(
                        id = 201L,
                        dayOfWeek = 2,
                        startSection = 3,
                        sectionCount = 2,
                        classroom = "实验楼B302",
                        customWeeks = listOf(2, 4, 6, 8, 10),
                        customStartTime = LocalTime.of(10, 15),
                        customEndTime = LocalTime.of(11, 55)
                    ),
                    TimeSlot(
                        id = 202L,
                        dayOfWeek = 4,
                        startSection = 1,
                        sectionCount = 1,
                        classroom = "",
                        customWeeks = listOf(1, 2, 3, 4)
                    )
                )
            ),
            BatchCourseItem(
                id = 102L,
                courseName = "体育",
                teacher = "李教练",
                defaultClassroom = "操场",
                credit = null,
                courseType = "选修",
                note = "",
                isExpanded = false,
                timeSlots = emptyList()
            )
        )

        val json = BatchCourseDraftCodec.encode(scheduleId = 42L, courses = courses, updatedAt = 123456L)
        val decoded = BatchCourseDraftCodec.decode(json, expectedScheduleId = 42L)

        assertNotNull(decoded)
        assertEquals(2, decoded!!.size)

        val first = decoded[0]
        assertEquals("数据结构", first.courseName)
        assertEquals("王老师", first.teacher)
        assertEquals("教A201", first.defaultClassroom)
        assertEquals(3.5f, first.credit)
        assertEquals("必修", first.courseType)
        assertEquals("带笔记本", first.note)
        assertEquals(true, first.isExpanded)
        assertEquals(2, first.timeSlots.size)
        assertEquals(LocalTime.of(10, 15), first.timeSlots[0].customStartTime)
        assertEquals(LocalTime.of(11, 55), first.timeSlots[0].customEndTime)
        assertNull(first.timeSlots[1].customStartTime)
        assertNull(first.timeSlots[1].customEndTime)

        val second = decoded[1]
        assertEquals("体育", second.courseName)
        assertEquals(emptyList<TimeSlot>(), second.timeSlots)
        assertEquals(false, second.isExpanded)
    }

    @Test
    fun `decode returns null when scheduleId mismatches or json is corrupted`() {
        val sample = listOf(BatchCourseItem(id = 1L, courseName = "高数"))
        val json = BatchCourseDraftCodec.encode(scheduleId = 10L, courses = sample)

        assertNull(BatchCourseDraftCodec.decode(json, expectedScheduleId = 11L))
        assertNull(BatchCourseDraftCodec.decode("", expectedScheduleId = 10L))
        assertNull(BatchCourseDraftCodec.decode("{not-valid-json", expectedScheduleId = 10L))
        assertNull(BatchCourseDraftCodec.decode("""{"version":999,"scheduleId":10,"courses":[]}""", expectedScheduleId = 10L))
    }

    @Test
    fun `decode drops invalid custom clock where end is not after start`() {
        val invalidJson = """
            {
              "version": 1,
              "scheduleId": 7,
              "updatedAt": 100,
              "courses": [{
                "id": 10,
                "courseName": "线性代数",
                "timeSlots": [{
                  "id": 20,
                  "dayOfWeek": 1,
                  "startSection": 1,
                  "sectionCount": 2,
                  "classroom": "A101",
                  "customWeeks": [1, 2],
                  "customStartTime": "10:00",
                  "customEndTime": "09:00"
                }]
              }]
            }
        """.trimIndent()

        val decoded = BatchCourseDraftCodec.decode(invalidJson, expectedScheduleId = 7L)!!
        assertNull(decoded.single().timeSlots.single().customStartTime)
        assertNull(decoded.single().timeSlots.single().customEndTime)
    }
}
