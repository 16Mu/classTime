package com.wind.ggbond.classtime.domain.transfer

import com.google.gson.JsonParser
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import java.time.LocalDate
import java.time.LocalTime

internal object TimetableTimes {
    fun dated(schedule: Schedule): List<DatedTimeSlots> = schedule.datedTimeSlotsJson
        ?.let { TimetableJson.datedSlots(JsonParser.parseString(it)) }.orEmpty()

    fun forDate(base: List<ClassTime>, periods: List<DatedTimeSlots>, date: LocalDate): Map<Int, ClassTime> {
        val slots = base.associateBy { it.sectionNumber }.toMutableMap()
        periods.firstOrNull { it.includes(date) }?.timeSlots?.forEach { slot ->
            slots[slot.number] = ClassTime(sectionNumber = slot.number,
                startTime = LocalTime.parse(slot.startTime), endTime = LocalTime.parse(slot.endTime))
        }
        return slots
    }

    fun start(course: Course, slots: Map<Int, ClassTime>) = course.customStartTime ?: slots[course.startSection]?.startTime
    fun end(course: Course, slots: Map<Int, ClassTime>) = course.customEndTime ?: slots[course.startSection + course.sectionCount - 1]?.endTime
}
